package eu.kanade.tachiyomi.data.connections.discord

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.compose.ui.util.fastAny
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.lifecycleScope
import eu.kanade.tachiyomi.data.cache.CoverCache
import eu.kanade.tachiyomi.util.chapter.ChapterUtil
import eu.kanade.tachiyomi.util.system.launchIO
import eu.kanade.tachiyomi.util.system.withIOContext
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import uy.kohesive.injekt.injectLazy
import yokai.domain.category.interactor.GetCategories
import yokai.domain.category.models.Category.Companion.UNCATEGORIZED_ID
import yokai.domain.connections.service.ConnectionsPreferences
import yokai.domain.connections.service.DiscordButton
import yokai.domain.connections.service.DiscordProgressMode
import yokai.i18n.MR
import yokai.util.lang.getString

object DiscordRPCService {

    private val connectionsPreferences: ConnectionsPreferences by injectLazy()
    private val handler = Handler(Looper.getMainLooper())

    private const val ACTIVITY_UPDATE_DELAY_MS = 5_000L
    private var pendingActivityUpdate: Job? = null
    private var connectionJob: Job? = null
    private var since = 0L
    private var activeReaderData: ReaderData? = null
    internal var currentScreen = DiscordScreen.APP

    private const val TAG = "DiscordRPCService"

    internal var lastUsedScreen = DiscordScreen.APP
        set(value) {
            field = if (value == DiscordScreen.MANGA) field else value
        }

    fun start(context: Context) {
        handler.removeCallbacksAndMessages(null)
        if (!connectionsPreferences.enableDiscordRPC().get() || connectionJob != null) return
        if (!DiscordRpcManager.engineActivitySet) {
            Log.w(TAG, "No engine activity in this process, not connecting")
            return
        }
        if (since == 0L) {
            since = System.currentTimeMillis()
        }
        val appContext = context.applicationContext
        connectionJob = ProcessLifecycleOwner.get().lifecycleScope.launch { connect(appContext) }
    }

    fun stop(context: Context, delay: Long = 30000L) {
        handler.removeCallbacksAndMessages(null)
        if (delay <= 0L) {
            disconnect()
        } else {
            handler.postDelayed(::disconnect, delay)
        }
    }

    private suspend fun connect(context: Context) {
        if (!DiscordRpcManager.isInitialized()) {
            DiscordRpcManager.init(context)
        }

        val effectiveToken = DiscordTokenStore.retrieve()
        val effectiveRefreshToken = DiscordTokenStore.retrieveRefreshToken()
        if (effectiveToken.isNullOrBlank() && effectiveRefreshToken.isNullOrBlank()) {
            connectionsPreferences.enableDiscordRPC().set(false)
            return
        }

        if (!DiscordRpcManager.isAuthorized()) {
            DiscordRpcManager.reconnectWithToken(effectiveToken ?: "")
        }

        withIOContext {
            DiscordRpcManager.connectionStatus.collect { status ->
                if (status == DiscordRpcManager.Status.Connected) {
                    try {
                        DiscordRpcManager.setOnlineStatus(
                            when (connectionsPreferences.discordRPCStatus().get()) {
                                -1 -> DiscordRpcManager.StatusType.Dnd
                                0 -> DiscordRpcManager.StatusType.Idle
                                else -> DiscordRpcManager.StatusType.Online
                            },
                        )
                        val data = activeReaderData ?: ReaderData()
                        setScreen(context, currentScreen, data)
                    } catch (e: Exception) {
                        Log.e(TAG, "Error updating presence on connection ready: ${e.message}", e)
                    }
                }
            }
        }
    }

    private fun disconnect() {
        connectionJob?.cancel()
        connectionJob = null
        DiscordRpcManager.destroy()
        since = 0L
    }

    private var lastRefreshAttempt = 0L

    internal suspend fun ensureTokenValid() {
        if (!DiscordRpcManager.isReady()) return
        if (DiscordTokenStore.isExpired() && !DiscordTokenStore.retrieveRefreshToken().isNullOrBlank()) {
            val now = System.currentTimeMillis()
            if (now - lastRefreshAttempt > 60_000L) {
                lastRefreshAttempt = now
                Log.i(TAG, "Token is expired or close to expiry, attempting refresh in background...")
                withIOContext {
                    if (DiscordRpcManager.refreshAccessTokenSync()) {
                        val newToken = DiscordRpcManager.getAccessToken()
                        if (newToken != null) {
                            DiscordRpcManager.reconnectWithToken(newToken)
                        }
                    }
                }
            }
        }
    }

    internal suspend fun setScreen(
        context: Context,
        discordScreen: DiscordScreen,
        readerData: ReaderData = ReaderData(),
    ) {
        if (!connectionsPreferences.enableDiscordRPC().get()) return
        ensureTokenValid()
        currentScreen = discordScreen
        if (discordScreen != DiscordScreen.MANGA) {
            lastUsedScreen = discordScreen
            activeReaderData = null
        }
        if (!DiscordRpcManager.isReady()) return
        updateDiscordRPC(context, readerData, discordScreen)
    }

    private suspend fun updateDiscordRPC(
        context: Context,
        readerData: ReaderData,
        discordScreen: DiscordScreen,
    ) {
        val appName = context.getString(MR.strings.app_name)
        val customMessage = connectionsPreferences.discordCustomMessage().get()
        val showAppIcon = connectionsPreferences.discordShowAppIcon().get()
        val progressMode = connectionsPreferences.discordProgressMode().get()
        val buttons = connectionsPreferences.discordButtons().get()
        val showMangaButton = DiscordButton.MANGA in buttons
        val showDownloadButton = DiscordButton.DOWNLOAD in buttons

        val details = sanitizeField(
            when {
                readerData.browsingOnly -> context.getString(MR.strings.browsing)
                readerData.mangaTitle != null -> readerData.mangaTitle
                else -> context.getString(discordScreen.details)
            },
        )

        val state = sanitizeField(
            when {
                readerData.browsingOnly -> readerData.mangaTitle ?: context.getString(discordScreen.state)
                else -> context.getString(discordScreen.state)
            },
        )

        val imageUrl = resolveDisplayImage(context, readerData, discordScreen.imageUrl)

        val button1Label = if (showMangaButton && readerData.sourceUrl != null) {
            if (discordScreen == DiscordScreen.MANGA && !readerData.browsingOnly) {
                context.getString(READ_CHAPTER_BUTTON_LABEL)
            } else {
                readerData.seriesType?.let {
                    context.getString(MR.strings.view_series, it)
                }
            }
        } else {
            null
        }

        val button1Url = if (showMangaButton && readerData.sourceUrl != null) {
            readerData.sourceUrl
        } else {
            null
        }

        val button2Label = if (showDownloadButton) {
            context.getString(DOWNLOAD_BUTTON_LABEL)
        } else {
            null
        }

        val button2Url = if (showDownloadButton) {
            DOWNLOAD_BUTTON_URL
        } else {
            null
        }

        val isReading = discordScreen == DiscordScreen.MANGA && !readerData.browsingOnly && !readerData.incognitoMode

        val readingDetails = sanitizeField(getChapterLabel(context, readerData))
            ?: sanitizeField(
                context.getString(
                    MR.strings.chapter_,
                    ChapterUtil.formatChapterNumber(readerData.chapterNumber.toDouble()),
                ),
            )

        val readingState = sanitizeField(getProgressText(context, readerData, progressMode))
            ?: sanitizeField(context.getString(discordScreen.state))

        val customTitle = sanitizeField(customMessage)
        val title = customTitle
            ?: if (isReading) readerData.mangaTitle ?: appName else appName

        DiscordRpcManager.setActivity(
            DiscordNativeActivity(
                activityType = DiscordNativeActivity.TYPE_WATCHING,
                name = title,
                details = if (isReading) readingDetails else details,
                state = if (isReading) readingState else state,
                startTimestamp = since / 1000L,
                largeImage = imageUrl,
                largeText = appName,
                smallImage = if (showAppIcon) DiscordScreen.APP.imageUrl else null,
                smallText = if (showAppIcon) context.getString(DiscordScreen.APP.text) else null,
                button1Label = button1Label,
                button1Url = button1Url,
                button2Label = button2Label,
                button2Url = button2Url,
            ),
        )
    }

    @OptIn(DelicateCoroutinesApi::class)
    fun updateReaderActivity(context: Context, readerData: ReaderData = ReaderData()) {
        pendingActivityUpdate?.cancel()
        pendingActivityUpdate = launchIO {
            delay(ACTIVITY_UPDATE_DELAY_MS)
            setReaderActivity(context, readerData)
        }
    }

    @Suppress("SwallowedException", "TooGenericExceptionCaught")
    internal suspend fun setReaderActivity(context: Context, readerData: ReaderData = ReaderData()) {
        if (!connectionsPreferences.enableDiscordRPC().get()) return
        if (readerData.mangaId == null) return
        try {
            val categories = Injekt.get<GetCategories>()
                .awaitByMangaId(readerData.mangaId)
                .map { it.id.toString() }
                .run { ifEmpty { plus(UNCATEGORIZED_ID.toString()) } }

            val discordIncognito = isIncognito(categories, readerData.incognitoMode)
            val mangaTitle = readerData.mangaTitle.takeUnless { discordIncognito }
            val mangaThumbnail = if (discordIncognito) null else readerData.thumbnailUrl.takeUnless { it.isNullOrBlank() }

            val sourceUrl = readerData.sourceUrl.takeUnless { discordIncognito }
            val data = ReaderData(
                incognitoMode = discordIncognito,
                mangaId = readerData.mangaId.takeUnless { discordIncognito },
                mangaTitle = mangaTitle,
                chapterNumber = readerData.chapterNumber,
                chapterProgress = readerData.chapterProgress,
                chapterIndex = readerData.chapterIndex,
                totalChapters = readerData.totalChapters,
                chapterTitle = readerData.chapterTitle,
                thumbnailUrl = mangaThumbnail,
                sourceUrl = sourceUrl,
                browsingOnly = readerData.browsingOnly,
                seriesType = readerData.seriesType.takeUnless { discordIncognito },
            )

            currentScreen = DiscordScreen.MANGA
            activeReaderData = data

            if (!DiscordRpcManager.isReady()) return
            withIOContext { setScreen(context, DiscordScreen.MANGA, data) }
        } catch (e: Exception) {
            Log.e(TAG, "Error setting reader activity: ${e.message}", e)
        }
    }

    private suspend fun resolveDisplayImage(context: Context, readerData: ReaderData, fallback: String): String {
        if (connectionsPreferences.discordUploadLocalCovers().get() && readerData.mangaId != null) {
            val customCover = Injekt.get<CoverCache>().getCustomCoverFile(readerData.mangaId)
            if (customCover.exists()) {
                DiscordImageUploader.resolveImageUrl(context, customCover)?.let { return it }
            }
        }

        val thumbnailUrl = readerData.thumbnailUrl
        if (thumbnailUrl.isNullOrBlank()) return fallback
        if (thumbnailUrl.startsWith("http://") || thumbnailUrl.startsWith("https://")) return thumbnailUrl
        if (!connectionsPreferences.discordUploadLocalCovers().get()) return fallback
        return DiscordImageUploader.resolveImageUrl(context, thumbnailUrl) ?: fallback
    }

    private fun getChapterLabel(context: Context, readerData: ReaderData): String? =
        if (connectionsPreferences.useChapterTitles().get()) {
            readerData.chapterTitle
        } else {
            context.getString(
                MR.strings.chapter_,
                ChapterUtil.formatChapterNumber(readerData.chapterNumber.toDouble()),
            )
        }

    private fun getProgressText(context: Context, readerData: ReaderData, progressMode: Int): String? =
        when (progressMode) {
            DiscordProgressMode.PAGES -> {
                val (currentPage, totalPages) = readerData.chapterProgress
                context.getString(MR.strings.page_count, currentPage.toString(), totalPages.toString())
            }

            DiscordProgressMode.CHAPTERS -> if (readerData.totalChapters > 0) {
                context.getString(
                    MR.strings.chapter_progress,
                    readerData.chapterIndex.toString(),
                    readerData.totalChapters.toString(),
                )
            } else {
                null
            }

            else -> null
        }

    private fun sanitizeField(value: String?): String? {
        if (value == null) return null
        val trimmed = value.trim()
        if (trimmed.isEmpty()) return null
        if (trimmed.length < 2) return "$trimmed "
        if (trimmed.length > 128) return trimmed.take(128)
        return trimmed
    }

    private fun isIncognito(categories: List<String>, incognitoMode: Boolean): Boolean {
        val discordIncognitoMode = connectionsPreferences.discordRPCIncognito().get()
        val incognitoCategories = connectionsPreferences.discordRPCIncognitoCategories().get()
        val incognitoCategory = categories.fastAny { it in incognitoCategories }
        return discordIncognitoMode || incognitoMode || incognitoCategory
    }
}
