package eu.kanade.tachiyomi.data.library

import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkQuery
import androidx.work.WorkerParameters
import co.touchlab.kermit.Logger
import coil3.imageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import eu.kanade.tachiyomi.data.cache.CoverCache
import eu.kanade.tachiyomi.data.database.models.Category
import eu.kanade.tachiyomi.data.database.models.Chapter
import eu.kanade.tachiyomi.data.database.models.LibraryManga
import eu.kanade.tachiyomi.data.database.models.prepareCoverUpdate
import eu.kanade.tachiyomi.data.download.DownloadJob
import eu.kanade.tachiyomi.data.download.DownloadManager
import eu.kanade.tachiyomi.data.notification.Notifications
import eu.kanade.tachiyomi.data.preference.CANCELLED_STATUSES
import eu.kanade.tachiyomi.data.preference.DEVICE_BATTERY_NOT_LOW
import eu.kanade.tachiyomi.data.preference.DEVICE_CHARGING
import eu.kanade.tachiyomi.data.preference.DEVICE_ONLY_ON_WIFI
import eu.kanade.tachiyomi.data.preference.LIBRARY_UPDATE_INTERVAL_CUSTOM
import eu.kanade.tachiyomi.data.preference.MANGA_CANCELLED
import eu.kanade.tachiyomi.data.preference.MANGA_HAS_UNREAD
import eu.kanade.tachiyomi.data.preference.MANGA_NON_COMPLETED
import eu.kanade.tachiyomi.data.preference.MANGA_NON_READ
import eu.kanade.tachiyomi.data.preference.MANGA_OUTSIDE_RELEASE_PERIOD
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.data.track.TrackManager
import eu.kanade.tachiyomi.domain.manga.models.Manga
import eu.kanade.tachiyomi.extension.ExtensionUpdateJob
import eu.kanade.tachiyomi.network.HttpException
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.SourceManager
import eu.kanade.tachiyomi.source.UnmeteredSource
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.source.model.UpdateStrategy
import eu.kanade.tachiyomi.source.model.safeMemo
import eu.kanade.tachiyomi.source.online.HttpSource
import eu.kanade.tachiyomi.util.chapter.filterAutoDownloadsByScanlatorPriority
import eu.kanade.tachiyomi.util.chapter.syncChaptersWithSource
import eu.kanade.tachiyomi.util.chapter.syncChaptersWithTrackServiceTwoWay
import eu.kanade.tachiyomi.util.isLocal
import eu.kanade.tachiyomi.util.manga.MangaShortcutManager
import eu.kanade.tachiyomi.util.shouldDownloadNewChapters
import eu.kanade.tachiyomi.util.storage.getUriCompat
import eu.kanade.tachiyomi.util.system.createFileInCacheDir
import eu.kanade.tachiyomi.util.system.e
import eu.kanade.tachiyomi.util.system.isConnectedToWifi
import eu.kanade.tachiyomi.util.system.localeContext
import eu.kanade.tachiyomi.util.system.logBackgroundJob
import eu.kanade.tachiyomi.util.system.tryToSetForeground
import eu.kanade.tachiyomi.util.system.withIOContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import uy.kohesive.injekt.injectLazy
import yokai.domain.category.interactor.GetCategories
import yokai.domain.chapter.interactor.GetChapter
import yokai.domain.libraryUpdateError.LibraryUpdateErrorRepository
import yokai.domain.manga.interactor.GetLibraryManga
import yokai.domain.manga.interactor.GetManga
import yokai.domain.manga.interactor.InvalidateRelatedMangaCache
import yokai.domain.manga.interactor.UpdateManga
import yokai.domain.manga.models.MangaUpdate
import yokai.domain.manga.models.cover
import yokai.domain.manga.services.FetchInterval
import yokai.domain.track.interactor.GetTrack
import yokai.domain.track.interactor.InsertTrack
import yokai.i18n.MR
import yokai.util.lang.getString
import java.io.File
import java.lang.ref.WeakReference
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.Calendar
import java.util.Collections
import java.util.Date
import java.util.concurrent.CancellationException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.time.Clock

class LibraryUpdateJob(private val context: Context, workerParams: WorkerParameters) :
    CoroutineWorker(context, workerParams) {

    private val getCategories: GetCategories = Injekt.get()
    private val getChapter: GetChapter = Injekt.get()

    private val coverCache: CoverCache = Injekt.get()
    private val sourceManager: SourceManager = Injekt.get()
    private val preferences: PreferencesHelper = Injekt.get()
    private val downloadManager: DownloadManager = Injekt.get()
    private val trackManager: TrackManager = Injekt.get()
    private val mangaShortcutManager: MangaShortcutManager = Injekt.get()
    private val libraryUpdateErrorRepository: LibraryUpdateErrorRepository = Injekt.get()
    private val getLibraryManga: GetLibraryManga = Injekt.get()
    private val getManga: GetManga = Injekt.get()
    private val updateManga: UpdateManga = Injekt.get()
    private val invalidateRelatedMangaCache: InvalidateRelatedMangaCache = Injekt.get()
    private val getTrack: GetTrack = Injekt.get()
    private val insertTrack: InsertTrack by injectLazy()

    private val extraDeferredJobs = Collections.synchronizedList(mutableListOf<Deferred<Any>>())

    private val extraScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val emitScope = MainScope()

    // Guards mangaToUpdate and mangaToUpdateMap, since categories can be added while sources are being updated
    private val queueLock = Any()

    private val mangaToUpdate = mutableListOf<LibraryManga>()

    private val mangaToUpdateMap = mutableMapOf<Long, List<LibraryManga>>()

    private val categoryIds = Collections.synchronizedSet(mutableSetOf<Int>())

    private val newUpdates = Collections.synchronizedMap(mutableMapOf<LibraryManga, Array<Chapter>>())

    private val failedUpdates = Collections.synchronizedMap(mutableMapOf<Manga, String?>())

    private val skippedUpdates = Collections.synchronizedMap(mutableMapOf<Manga, String?>())

    val count = AtomicInteger(0)

    private val downloadNew: Boolean = preferences.downloadNewChapters().get()

    private var hasDownloads = false

    private val requestSemaphore = Semaphore(5)

    private val deleteRemoved by lazy { preferences.deleteRemovedChapters().get() != 1 }

    private val notifier = LibraryUpdateNotifier(context.localeContext)

    override suspend fun doWork(): Result {
        try {
            return logBackgroundJob("Library update", "auto=${tags.contains(WORK_NAME_AUTO)}") { performWork() }
        } finally {
            // A custom time-of-day schedule is a self-rescheduling chain of OneTimeWorkRequests
            // (see setupTask()), not a WorkManager PeriodicWorkRequest - unlike the periodic case,
            // nothing else re-arms the next run. This must fire on every exit path (success,
            // failure, retry, or an exception) or the chain silently stops.
            if (tags.contains(WORK_NAME_AUTO) && preferences.libraryUpdateInterval().get() == LIBRARY_UPDATE_INTERVAL_CUSTOM) {
                setupTask(context)
            }
        }
    }

    private suspend fun performWork(): Result {
        if (tags.contains(WORK_NAME_AUTO)) {
            val preferences = Injekt.get<PreferencesHelper>()
            val restrictions = preferences.libraryUpdateDeviceRestriction().get()
            if ((DEVICE_ONLY_ON_WIFI in restrictions) && !context.isConnectedToWifi()) {
                return Result.failure()
            }

            // Find a running manual worker. If exists, try again later
            if (instance?.get() != null) {
                return Result.retry()
            }
        }

        tryToSetForeground()

        return withIOContext {
            try {
                instance = WeakReference(this@LibraryUpdateJob)

                val target = inputData.getString(KEY_TARGET)?.let { Target.valueOf(it) } ?: Target.CHAPTERS

                // If this is a chapter update, set the last update time to now
                if (target == Target.CHAPTERS) {
                    preferences.libraryUpdateLastTimestamp().set(Date().time)
                }

                val savedMangasList = inputData.getLongArray(KEY_MANGAS)?.asList()?.plus(extraManga)
                extraManga = emptyList()

                val mangaList = (
                    if (savedMangasList != null) {
                        val mangas =
                            getLibraryManga.await()
                                .filter { it.manga.id in savedMangasList }
                                .distinctBy { it.manga.id }
                        val categoryId = inputData.getInt(KEY_CATEGORY, -1)
                        if (categoryId > -1) categoryIds.add(categoryId)
                        mangas
                    } else {
                        getMangaToUpdate()
                    }
                    ).sortedBy { it.manga.title }
                Logger.i { "Library update target=$target entries=${mangaList.size}" }

                launchTarget(target, mangaList)
                Result.success()
            } catch (e: Exception) {
                if (e is CancellationException) {
                    // Assume success although cancelled
                    finishUpdates(true)
                    Result.success()
                } else {
                    Logger.e(e) { "Failed to update library" }
                    Result.failure()
                }
            } finally {
                instance = null
                sendUpdate(null)
                notifier.cancelProgressNotification()
            }
        }
    }

    private suspend fun launchTarget(target: Target, mangaToAdd: List<LibraryManga>) {
        if (target == Target.CHAPTERS) {
            sendUpdate(STARTING_UPDATE_SOURCE)
        }
        when (target) {
            Target.CHAPTERS -> updateChaptersJob(filterMangaToUpdate(mangaToAdd))
            Target.DETAILS -> updateDetails(mangaToAdd)
            else -> updateTrackings(mangaToAdd)
        }
    }

    private suspend fun sendUpdate(mangaId: Long?) {
        if (isStopped) {
            updateMutableFlow.tryEmit(mangaId)
        } else {
            emitScope.launch { updateMutableFlow.emit(mangaId) }
        }
    }

    private suspend fun updateChaptersJob(mangaToAdd: List<LibraryManga>) {
        val sources = synchronized(queueLock) {
            mangaToUpdate.addAll(mangaToAdd)
            mangaToUpdateMap.putAll(mangaToAdd.groupBy { it.manga.source })
            checkIfMassiveUpdate()
            mangaToUpdateMap.keys.toList()
        }
        coroutineScope {
            val list = sources.map { source ->
                async {
                    try {
                        requestSemaphore.withPermit { updateMangaInSource(source) }
                    } catch (e: Exception) {
                        Logger.e(e) { "Unable to update manga" }
                        false
                    }
                }
            }
            val results = list.awaitAll()
            if (!hasDownloads) {
                hasDownloads = results.any { it }
            }
            finishUpdates()
        }
    }

    /**
     * Method that updates the details of the given list of manga. It's called in a background
     * thread, so it's safe to do heavy operations or network calls here.
     *
     * @param mangaToUpdate the list to update
     */
    private suspend fun updateDetails(mangaToUpdate: List<LibraryManga>) = coroutineScope {
        val count = AtomicInteger(0)
        val asyncList = mangaToUpdate.groupBy { it.manga.source }.values.map { list ->
            async {
                requestSemaphore.withPermit {
                    list.forEach { manga ->
                        ensureActive()
                        val source = sourceManager.get(manga.manga.source) as? CatalogueSource ?: return@async
                        notifier.showProgressNotification(
                            manga.manga,
                            count.andIncrement,
                            mangaToUpdate.size,
                        )
                        ensureActive()
                        val networkManga = try {
                            getManga.loadDetails(manga.manga)
                            source.getMangaUpdate(
                                manga = manga.manga.copy(),
                                chapters = emptyList(),
                                fetchDetails = true,
                                fetchChapters = false,
                            ).manga()
                        } catch (e: java.lang.Exception) {
                            Logger.e(e)
                            null
                        }
                        if (networkManga != null) {
                            applyMangaDetailsUpdate(manga, networkManga)
                        }
                    }
                }
            }
        }
        asyncList.awaitAll()
        notifier.cancelProgressNotification()
    }

    private suspend fun saveMemo(manga: LibraryManga, networkManga: SManga) {
        val memo = networkManga.safeMemo()
        if (memo == manga.manga.memo) return
        manga.manga.memo = memo
        updateManga.await(MangaUpdate(manga.manga.id!!, memo = memo))
    }

    /**
     * Applies manga details returned by a source (cover, metadata, etc.) to the local copy and
     * persists it. Shared between the standalone details refresh and the chapter update flow,
     * since a source can return updated manga details alongside chapters in the same response.
     */
    private suspend fun applyMangaDetailsUpdate(manga: LibraryManga, networkManga: SManga) {
        manga.manga.prepareCoverUpdate(coverCache, networkManga, false)
        val thumbnailUrl = manga.manga.thumbnail_url
        manga.manga.copyFrom(networkManga)
        manga.manga.initialized = true
        val request: ImageRequest =
            if (thumbnailUrl != manga.manga.thumbnail_url) {
                // load new covers in background
                ImageRequest.Builder(context).data(manga.manga.cover())
                    .memoryCachePolicy(CachePolicy.DISABLED).build()
            } else {
                ImageRequest.Builder(context).data(manga.manga.cover())
                    .memoryCachePolicy(CachePolicy.DISABLED)
                    .diskCachePolicy(CachePolicy.WRITE_ONLY)
                    .build()
            }
        context.imageLoader.execute(request)
        updateManga.await(manga.manga.toMangaUpdate())
        manga.manga.id?.let { invalidateRelatedMangaCache.await(it) }
    }

    /**
     * Method that updates the metadata of the connected tracking services. It's called in a
     * background thread, so it's safe to do heavy operations or network calls here.
     */
    private suspend fun updateTrackings(mangaToUpdate: List<LibraryManga>) {
        var count = 0

        val loggedServices = trackManager.services.filter { it.isLogged }

        mangaToUpdate.forEach { manga ->
            notifier.showProgressNotification(manga.manga, count++, mangaToUpdate.size)

            val tracks = getTrack.awaitAllByMangaId(manga.manga.id!!)

            tracks.forEach { track ->
                val service = trackManager.getService(track.sync_id)
                if (service != null && service in loggedServices) {
                    try {
                        val newTrack = service.refresh(track)
                        insertTrack.await(newTrack)

                        syncChaptersWithTrackServiceTwoWay(getChapter.awaitAll(manga.manga.id!!, false), track, service)
                    } catch (e: Exception) {
                        Logger.e(e)
                    }
                }
            }
        }
        notifier.cancelProgressNotification()
    }

    private suspend fun finishUpdates(wasStopped: Boolean = false) {
        if (!wasStopped && !isStopped) {
            extraDeferredJobs.awaitAll()
        }
        if (newUpdates.isNotEmpty()) {
            notifier.showResultNotification(newUpdates)
            // Manga details (when refreshCoversToo is on) are now fetched inline in
            // updateMangaChapters(), in the same request as the chapter list, so no separate
            // details pass is needed here anymore.
            if (downloadNew && hasDownloads) {
                DownloadJob.start(context, runExtensionUpdatesAfter)
                runExtensionUpdatesAfter = false
            }
        }
        newUpdates.clear()
        if (skippedUpdates.isNotEmpty() &&
            Notifications.isNotificationChannelEnabled(context, Notifications.CHANNEL_LIBRARY_SKIPPED)
        ) {
            val skippedFile = writeErrorFile(
                skippedUpdates,
                "skipped",
                context.getString(MR.strings.learn_why) + " - " + LibraryUpdateNotifier.HELP_SKIPPED_URL,
            ).getUriCompat(context)
            notifier.showUpdateSkippedNotification(skippedUpdates.map { it.key.title }, skippedFile)
        }
        if (failedUpdates.isNotEmpty()) {
            libraryUpdateErrorRepository.insertErrors(failedUpdates)
            if (Notifications.isNotificationChannelEnabled(context, Notifications.CHANNEL_LIBRARY_ERROR)) {
                val errorFile = writeErrorFile(failedUpdates).getUriCompat(context)
                notifier.showUpdateErrorNotification(failedUpdates.map { it.key.title }, errorFile)
            }
        }
        mangaShortcutManager.updateShortcuts(context)
        failedUpdates.clear()
        notifier.cancelProgressNotification()
        if (runExtensionUpdatesAfter && !DownloadJob.isRunning(context)) {
            ExtensionUpdateJob.runJobAgain(context, NetworkType.CONNECTED)
            runExtensionUpdatesAfter = false
        }
    }

    private fun checkIfMassiveUpdate() {
        val largestSourceSize = mangaToUpdate
            .groupBy { it.manga.source }
            .filterKeys { sourceManager.get(it) !is UnmeteredSource }
            .maxOfOrNull { it.value.size } ?: 0
        if (largestSourceSize > MANGA_PER_SOURCE_QUEUE_WARNING_THRESHOLD) {
            notifier.showQueueSizeWarningNotification()
        }
    }

    private suspend fun updateMangaInSource(source: Long): Boolean {
        var count = 0
        var hasDownloads = false
        val sourceObj = sourceManager.get(source) as? CatalogueSource ?: return false
        var unreachableInARow = 0
        while (true) {
            val manga = nextMangaInSource(source, count) ?: break
            count++
            if (unreachableInARow >= SOURCE_UNREACHABLE_THRESHOLD) {
                notifier.showProgressNotification(manga.manga, this.count.andIncrement, mangaToUpdate.size)
                failedUpdates[manga.manga] = context.getString(MR.strings.source_unreachable_skipped)
                continue
            }
            val shouldDownload = manga.manga.shouldDownloadNewChapters(preferences)
            val result = updateMangaChapters(manga, this.count.andIncrement, sourceObj, shouldDownload)
            if (result == MangaUpdateResult.UPDATED_WITH_DOWNLOADS) hasDownloads = true
            unreachableInARow = if (result == MangaUpdateResult.SOURCE_UNREACHABLE) unreachableInARow + 1 else 0
        }
        return hasDownloads
    }

    /**
     * Returns the entry at [index] of the queue of [source], or null after emptying the queue once there are no more.
     * Both happen under the lock, so an entry added meanwhile either is returned or starts the source again.
     */
    private fun nextMangaInSource(source: Long, index: Int): LibraryManga? = synchronized(queueLock) {
        val next = mangaToUpdateMap[source]?.getOrNull(index)
        if (next == null) mangaToUpdateMap[source] = emptyList()
        next
    }

    private suspend fun updateMangaChapters(
        manga: LibraryManga,
        progress: Int,
        source: CatalogueSource,
        shouldDownload: Boolean,
    ): MangaUpdateResult = coroutineScope {
        try {
            var hasDownloads = false
            ensureActive()
            notifier.showProgressNotification(manga.manga, progress, mangaToUpdate.size)
            val saveDetails = preferences.refreshCoversToo().get()
            val savedChapters = getChapter.awaitAll(manga.manga.id!!, false).sortedBy { it.source_order }
            // Details are always requested because extensions keep their own state in the manga's memo, which
            // has to be saved even when the user keeps the metadata as it is
            getManga.loadDetails(manga.manga)
            val mangaUpdate = try {
                source.getMangaUpdate(manga.manga.copy(), savedChapters, fetchDetails = true, fetchChapters = true)
            } catch (e: Exception) {
                // Without the setting the details used not to be requested at all, so a failing details
                // request mustn't cost those users their chapter update
                if (saveDetails || e is CancellationException || e.isSourceUnreachable()) throw e
                Logger.w(e) { "Failed fetching details for ${manga.manga.title}, updating chapters only" }
                source.getMangaUpdate(manga.manga.copy(), savedChapters, fetchDetails = false, fetchChapters = true)
            }
            val (networkManga, fetchedChapters) = coroutineScope {
                val chapters = async { mangaUpdate.chapters() }
                val details = try {
                    mangaUpdate.manga()
                } catch (e: Exception) {
                    if (saveDetails || e is CancellationException || e.isSourceUnreachable()) throw e
                    Logger.w(e) { "Failed fetching details for ${manga.manga.title}, updating chapters only" }
                    null
                }
                details to chapters.await()
            }
            // Applied before chapters are synced, matching Mihon's UpdateMangaFromRemote
            // (awaitUpdateFromSource runs before syncChaptersWithSource).
            if (networkManga != null) {
                if (saveDetails) {
                    applyMangaDetailsUpdate(manga, networkManga)
                } else {
                    saveMemo(manga, networkManga)
                }
            }

            if (fetchedChapters.isNotEmpty()) {
                val newChapters = syncChaptersWithSource(fetchedChapters, manga.manga, source, refreshCounts = false)
                // A chapter the source re-released under a new url comes back already read when
                // "mark duplicate read chapters as read" is on. Downloading it again and listing
                // it as an update would undo the point of that setting.
                val unreadNewChapters = newChapters.first.filterNot { it.read }
                if (unreadNewChapters.isNotEmpty()) {
                    if (shouldDownload) {
                        val toDownload = filterAutoDownloadsByScanlatorPriority(
                            manga.manga,
                            unreadNewChapters.sortedBy { it.chapter_number },
                        )
                        if (toDownload.isNotEmpty()) {
                            downloadChapters(manga.manga, toDownload)
                            hasDownloads = true
                        }
                    }
                    newUpdates[manga] =
                        unreadNewChapters.sortedBy { it.chapter_number }.toTypedArray()
                }
                if (deleteRemoved && newChapters.second.isNotEmpty()) {
                    val removedChapters = newChapters.second.filter {
                        downloadManager.isChapterDownloaded(it, manga.manga) &&
                            newChapters.first.none { newChapter ->
                                newChapter.chapter_number == it.chapter_number && it.scanlator.isNullOrBlank()
                            }
                    }
                    if (removedChapters.isNotEmpty()) {
                        downloadManager.deleteChapters(removedChapters, manga.manga, source)
                    }
                }
                if (newChapters.first.size + newChapters.second.size > 0) {
                    sendUpdate(manga.manga.id)
                }
            }

            return@coroutineScope if (hasDownloads) {
                MangaUpdateResult.UPDATED_WITH_DOWNLOADS
            } else {
                MangaUpdateResult.UPDATED
            }
        } catch (e: OutOfMemoryError) {
            throw e
        } catch (e: Throwable) {
            if (e is CancellationException) return@coroutineScope MangaUpdateResult.FAILED
            failedUpdates[manga.manga] = e.message ?: e::class.simpleName
            Logger.e { "Failed updating: ${manga.manga.title}: $e" }
            return@coroutineScope if (e.isSourceUnreachable()) {
                MangaUpdateResult.SOURCE_UNREACHABLE
            } else {
                MangaUpdateResult.FAILED
            }
        }
    }

    private enum class MangaUpdateResult { UPDATED, UPDATED_WITH_DOWNLOADS, FAILED, SOURCE_UNREACHABLE }

    private fun downloadChapters(manga: Manga, chapters: List<Chapter>) {
        // We don't want to start downloading while the library is updating, because websites
        // may don't like it and they could ban the user.
        downloadManager.downloadChapters(manga, chapters, false)
    }

    private fun filterMangaToUpdate(mangaToAdd: List<LibraryManga>): List<LibraryManga> {
        val restrictions = preferences.libraryUpdateMangaRestriction().get()
        // Manual updates always check, since the prediction only exists to spare background checks
        val skipOutsideReleasePeriod = MANGA_OUTSIDE_RELEASE_PERIOD in restrictions && tags.contains(WORK_NAME_AUTO)
        val timeZone = TimeZone.currentSystemDefault()
        val releaseWindowEnd = FetchInterval.getWindow(
            Clock.System.now().toLocalDateTime(timeZone).date,
            timeZone,
        ).endInclusive.toEpochMilliseconds()
        return mangaToAdd.filter { manga ->

            if (tags.contains(WORK_NAME_AUTO) && manga.manga.isLocal()) {
                // This prevents data loss if files are temporarily moved when a background job runs.
                return@filter false
            }

            if (!tags.contains(WORK_NAME_AUTO) && manga.manga.isLocal()) {
                return@filter true
            }

            when {
                MANGA_NON_COMPLETED in restrictions && manga.manga.status == SManga.COMPLETED -> {
                    skippedUpdates[manga.manga] = context.getString(MR.strings.skipped_reason_completed)
                }

                MANGA_CANCELLED in restrictions && manga.manga.status in CANCELLED_STATUSES -> {
                    skippedUpdates[manga.manga] = context.getString(MR.strings.skipped_reason_cancelled)
                }

                MANGA_HAS_UNREAD in restrictions && manga.unread != 0 -> {
                    skippedUpdates[manga.manga] = context.getString(MR.strings.skipped_reason_not_caught_up)
                }

                MANGA_NON_READ in restrictions && manga.totalChapters > 0 && !manga.hasRead -> {
                    skippedUpdates[manga.manga] = context.getString(MR.strings.skipped_reason_not_started)
                }

                manga.manga.update_strategy != UpdateStrategy.ALWAYS_UPDATE -> {
                    skippedUpdates[manga.manga] = context.getString(MR.strings.skipped_reason_not_always_update)
                }

                skipOutsideReleasePeriod && manga.manga.next_update > releaseWindowEnd -> {
                    skippedUpdates[manga.manga] = context.getString(MR.strings.skipped_reason_not_in_release_period)
                }

                else -> {
                    return@filter true
                }
            }
            return@filter false
        }
    }

    private suspend fun getMangaToUpdate(): List<LibraryManga> {
        val categoryId = inputData.getInt(KEY_CATEGORY, -1)
        return getMangaToUpdate(categoryId)
    }

    /**
     * Returns the list of manga to be updated.
     *
     * @param categoryId the category to update
     * @return a list of manga to update
     */
    private suspend fun getMangaToUpdate(categoryId: Int): List<LibraryManga> {
        val libraryManga = getLibraryManga.await()

        if (categoryId != -1) {
            categoryIds.add(categoryId)
            return libraryManga.filter { it.category == categoryId }
        }

        val categoriesToUpdate = preferences.libraryUpdateCategories().get().map(String::toInt)
        categoryIds.addAll(categoriesToUpdate.ifEmpty { getCategories.await().mapNotNull { it.id } + 0 })

        return libraryManga.inCategories(
            included = categoriesToUpdate.toSet(),
            excluded = preferences.libraryUpdateCategoriesExclude().get().map(String::toInt).toSet(),
        )
    }

    override suspend fun getForegroundInfo(): ForegroundInfo {
        val notification = notifier.progressNotificationBuilder.build()
        val id = Notifications.ID_LIBRARY_PROGRESS
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(id, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(id, notification)
        }
    }

    /**
     * Writes basic file of update errors to cache dir.
     */
    private fun writeErrorFile(
        errors: Map<Manga, String?>,
        fileName: String = "errors",
        additionalInfo: String? = null,
    ): File {
        try {
            if (errors.isNotEmpty()) {
                val file = context.createFileInCacheDir("tachiyomi_update_$fileName.txt")
                file.bufferedWriter().use { out ->
                    additionalInfo?.let { out.write("$it\n\n") }
                    // Error file format:
                    // ! Error
                    //   # Source
                    //     - Manga
                    errors.toList().groupBy({ it.second }, { it.first }).forEach { (error, mangas) ->
                        out.write("! ${error}\n")
                        mangas.groupBy { it.source }.forEach { (srcId, mangas) ->
                            val source = sourceManager.getOrStub(srcId)
                            out.write("  # $source\n")
                            mangas.forEach {
                                out.write("    - ${it.title}\n")
                            }
                        }
                    }
                }
                return file
            }
        } catch (e: Exception) {
            // Empty
        }
        return File("")
    }

    private fun addMangaToQueue(categoryId: Int, manga: List<LibraryManga>) {
        val mangas = filterMangaToUpdate(manga).sortedBy { it.manga.title }
        categoryIds.add(categoryId)
        addManga(mangas)
    }

    private fun addCategory(categoryId: Int) {
        // getMangaToUpdate() calls getLibraryManga.await(), which fetches the whole library
        // from the database. This used to run via runBlocking{} directly on the calling
        // thread - since addCategory() is invoked from startNow(), which itself runs on the
        // UI thread from a button tap, that blocked the UI for as long as the query took.
        // That DB query competes with the already-running job's own heavy DB/network
        // activity, which is what caused the multi-second freeze when adding a second
        // category to an already in-progress update.
        extraScope.launch {
            val mangas = filterMangaToUpdate(getMangaToUpdate(categoryId)).sortedBy { it.manga.title }
            categoryIds.add(categoryId)
            addManga(mangas)
        }
    }

    private fun addManga(mangaToAdd: List<LibraryManga>) = synchronized(queueLock) {
        val distinctManga = mangaToAdd.filter { it !in mangaToUpdate }
        mangaToUpdate.addAll(distinctManga)
        checkIfMassiveUpdate()
        distinctManga.groupBy { it.manga.source }.forEach { (source, mangas) ->
            // if added queue items is a new source not in the async list or an async list has
            // finished running
            if (mangaToUpdateMap[source].isNullOrEmpty()) {
                mangaToUpdateMap[source] = mangas
                extraDeferredJobs += extraScope.async {
                    val hasDLs = try {
                        requestSemaphore.withPermit { updateMangaInSource(source) }
                    } catch (e: Exception) {
                        false
                    }
                    if (!hasDownloads) {
                        hasDownloads = hasDLs
                    }
                }
            } else {
                mangaToUpdateMap[source] = mangaToUpdateMap[source].orEmpty() + mangas
            }
        }
    }

    enum class Target {

        CHAPTERS, // Manga chapters

        DETAILS, // Manga metadata

        TRACKING, // Tracking metadata
    }

    companion object {
        private const val TAG = "LibraryUpdate"
        private const val WORK_NAME_AUTO = "LibraryUpdate-auto"
        private const val WORK_NAME_MANUAL = "LibraryUpdate-manual"

        private const val ERROR_LOG_HELP_URL = "https://rokku-app.github.io/docs/guides/troubleshooting/"

        private const val MANGA_PER_SOURCE_QUEUE_WARNING_THRESHOLD = 60

        /**
         * After this many entries in a row fail because their source can't be reached, the rest of that source is
         * skipped for this update instead of each waiting for its own network timeout.
         */
        private const val SOURCE_UNREACHABLE_THRESHOLD = 3

        /**
         * Key for category to update.
         */
        private const val KEY_CATEGORY = "category"
        const val STARTING_UPDATE_SOURCE = -5L

        /**
         * Key that defines what should be updated.
         */
        private const val KEY_TARGET = "target"

        private const val KEY_MANGAS = "mangas"

        /**
         * WorkManager rejects input data over 10 KB. The rest of a longer list is only kept in memory, so it's lost if
         * the app is closed before the update starts.
         */
        private const val MAX_SAVED_MANGAS = 1000

        private var instance: WeakReference<LibraryUpdateJob>? = null

        private var extraManga = emptyList<Long>()

        val updateMutableFlow = MutableSharedFlow<Long?>(
            extraBufferCapacity = 10,
            onBufferOverflow = BufferOverflow.DROP_OLDEST,
        )
        val updateFlow = updateMutableFlow.asSharedFlow()

        private var runExtensionUpdatesAfter = false

        fun runExtensionUpdatesAfterJob() {
            runExtensionUpdatesAfter = true
        }

        fun setupTask(context: Context, prefInterval: Int? = null) {
            val preferences = Injekt.get<PreferencesHelper>()
            val interval = prefInterval ?: preferences.libraryUpdateInterval().get()
            if (interval == LIBRARY_UPDATE_INTERVAL_CUSTOM) {
                val restrictions = preferences.libraryUpdateDeviceRestriction().get()

                val constraints = Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .setRequiresCharging(DEVICE_CHARGING in restrictions)
                    .setRequiresBatteryNotLow(DEVICE_BATTERY_NOT_LOW in restrictions)
                    .build()

                val delayMillis = millisUntilNextTimeOfDay(preferences.libraryUpdateCustomTimeOfDay().get())
                val request = OneTimeWorkRequestBuilder<LibraryUpdateJob>()
                    .addTag(TAG)
                    .addTag(WORK_NAME_AUTO)
                    .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
                    .setConstraints(constraints)
                    .build()

                // REPLACE (not KEEP) so that changing the custom time in settings, or the
                // self-reschedule in doWork()'s finally block, always takes effect immediately
                // instead of waiting behind a stale pending run.
                WorkManager.getInstance(context).enqueueUniqueWork(
                    WORK_NAME_AUTO,
                    ExistingWorkPolicy.REPLACE,
                    request,
                )
            } else if (interval > 0) {
                val restrictions = preferences.libraryUpdateDeviceRestriction().get()

                val constraints = Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .setRequiresCharging(DEVICE_CHARGING in restrictions)
                    .setRequiresBatteryNotLow(DEVICE_BATTERY_NOT_LOW in restrictions)
                    .build()

                val request = PeriodicWorkRequestBuilder<LibraryUpdateJob>(
                    interval.toLong(),
                    TimeUnit.HOURS,
                    10,
                    TimeUnit.MINUTES,
                )
                    .addTag(TAG)
                    .addTag(WORK_NAME_AUTO)
                    .setConstraints(constraints)
                    .build()

                WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                    WORK_NAME_AUTO,
                    ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE,
                    request,
                )
            } else {
                WorkManager.getInstance(context).cancelAllWorkByTag(WORK_NAME_AUTO)
            }
        }

        /**
         * Milliseconds from now until the next occurrence of [minutesOfDay] (minutes since
         * midnight, local time), rolling over to tomorrow if that time has already passed today.
         */
        private fun millisUntilNextTimeOfDay(minutesOfDay: Int): Long {
            val now = Calendar.getInstance()
            val target = (now.clone() as Calendar).apply {
                set(Calendar.HOUR_OF_DAY, minutesOfDay / 60)
                set(Calendar.MINUTE, minutesOfDay % 60)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            if (target.timeInMillis <= now.timeInMillis) {
                target.add(Calendar.DAY_OF_YEAR, 1)
            }
            return target.timeInMillis - now.timeInMillis
        }

        fun cancelAllWorks(context: Context) {
            WorkManager.getInstance(context).cancelAllWorkByTag(TAG)
        }

        fun isRunningFlow(context: Context): Flow<Boolean> {
            return WorkManager.getInstance(context).getWorkInfosByTagFlow(TAG).map { list ->
                list.any { it.state == WorkInfo.State.RUNNING }
            }
        }

        fun isRunning(context: Context): Boolean {
            // instance is set the moment doWork() actually starts and cleared to null the moment
            // it finishes (see doWork()'s finally block), so it has the exact same lifetime as
            // "is a job currently running." Checking it first avoids a blocking
            // WorkManager.getWorkInfosByTag(TAG).get() call on the calling thread whenever a job
            // is already running in this process - a cheap in-memory check instead of a WorkManager
            // round-trip. Falls through to the WorkManager query only when nothing is running
            // locally (e.g. checking from a fresh process), where it's a fast query anyway since
            // there's nothing active to look up.
            if (instance?.get() != null) return true
            val list = WorkManager.getInstance(context).getWorkInfosByTag(TAG).get()
            return list.any { it.state == WorkInfo.State.RUNNING }
        }

        fun categoryInQueue(id: Int?) = instance?.get()?.categoryIds?.contains(id) ?: false

        fun startNow(
            context: Context,
            category: Category? = null,
            target: Target = Target.CHAPTERS,
            mangaToUse: List<LibraryManga>? = null,
        ): Boolean {
            if (isRunning(context)) {
                if (target == Target.CHAPTERS) {
                    category?.id?.let {
                        if (mangaToUse != null) {
                            instance?.get()?.addMangaToQueue(it, mangaToUse)
                        } else {
                            instance?.get()?.addCategory(it)
                        }
                    }
                }
                // Already running either as a scheduled or manual job
                return false
            }

            val builder = Data.Builder()
            builder.putString(KEY_TARGET, target.name)
            category?.id?.let { id ->
                builder.putInt(KEY_CATEGORY, id)
                if (mangaToUse != null) {
                    val mangaIds = mangaToUse.mapNotNull { it.manga.id }
                    builder.putLongArray(KEY_MANGAS, mangaIds.take(MAX_SAVED_MANGAS).toLongArray())
                    extraManga = mangaIds.drop(MAX_SAVED_MANGAS)
                }
            }
            val inputData = builder.build()
            val request = OneTimeWorkRequestBuilder<LibraryUpdateJob>()
                .addTag(TAG)
                .addTag(WORK_NAME_MANUAL)
                .setInputData(inputData)
                .build()
            WorkManager.getInstance(context)
                .enqueueUniqueWork(WORK_NAME_MANUAL, ExistingWorkPolicy.KEEP, request)

            return true
        }

        fun stop(context: Context) {
            val wm = WorkManager.getInstance(context)
            val workQuery = WorkQuery.Builder.fromTags(listOf(TAG))
                .addStates(listOf(WorkInfo.State.RUNNING))
                .build()
            wm.getWorkInfos(workQuery).get()
                // Should only return one work but just in case
                .forEach {
                    wm.cancelWorkById(it.id)

                    // Re-enqueue cancelled scheduled work
                    if (it.tags.contains(WORK_NAME_AUTO)) {
                        setupTask(context)
                    }
                }
        }
    }
}

/**
 * The entries to update, each one once. The library has one row per category an entry is in, so being in an
 * [excluded] category counts even when another row is in an [included] one.
 *
 * @param included the categories to update, or empty for all of them.
 */
internal fun List<LibraryManga>.inCategories(included: Set<Int>, excluded: Set<Int>): List<LibraryManga> {
    val excludedIds = filter { it.category in excluded }.mapTo(HashSet()) { it.manga.id }
    return filter { (included.isEmpty() || it.category in included) && it.manga.id !in excludedIds }
        .distinctBy { it.manga.id }
}

/**
 * Whether this failure means the source itself is down or refusing requests, rather than something wrong with one
 * entry: no connection, a timeout, rate limiting or a server error.
 */
internal fun Throwable.isSourceUnreachable(): Boolean = generateSequence(this) { it.cause }.any {
    when (it) {
        is HttpException -> it.code == 429 || it.code in 500..599
        is UnknownHostException, is ConnectException, is NoRouteToHostException, is SocketTimeoutException -> true
        else -> false
    }
}
