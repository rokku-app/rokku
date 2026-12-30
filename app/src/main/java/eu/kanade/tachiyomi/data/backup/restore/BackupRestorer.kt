package eu.kanade.tachiyomi.data.backup.restore

import android.content.Context
import android.net.Uri
import eu.kanade.tachiyomi.data.backup.BackupDecoder
import eu.kanade.tachiyomi.data.backup.BackupNotifier
import eu.kanade.tachiyomi.data.backup.models.BackupCategory
import eu.kanade.tachiyomi.data.backup.models.BackupManga
import eu.kanade.tachiyomi.data.backup.restore.restorers.CategoriesBackupRestorer
import eu.kanade.tachiyomi.data.backup.restore.restorers.ExtensionReposBackupRestorer
import eu.kanade.tachiyomi.data.backup.restore.restorers.MangaBackupRestorer
import eu.kanade.tachiyomi.data.backup.restore.restorers.PreferenceBackupRestorer
import eu.kanade.tachiyomi.data.backup.restore.restorers.SavedSearchBackupRestorer
import eu.kanade.tachiyomi.util.system.createFileInCacheDir
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import yokai.data.DatabaseHandler
import yokai.i18n.MR
import yokai.util.lang.getString
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

class BackupRestorer(
    val context: Context,
    val notifier: BackupNotifier,
    private val handler: DatabaseHandler = Injekt.get(),
    private val categoriesBackupRestorer: CategoriesBackupRestorer = CategoriesBackupRestorer(),
    private val mangaBackupRestorer: MangaBackupRestorer = MangaBackupRestorer(),
    private val preferenceBackupRestorer: PreferenceBackupRestorer = PreferenceBackupRestorer(context),
    private val extensionReposBackupRestorer: ExtensionReposBackupRestorer = ExtensionReposBackupRestorer(),
    private val backupDecoder: BackupDecoder = BackupDecoder(context),
    private val savedSearchBackupRestorer: SavedSearchBackupRestorer = SavedSearchBackupRestorer(),
) {
    companion object {
        private const val RESTORE_CHUNK_SIZE = 100
    }
    private var restoreAmount = 0
    private var restoreProgress = 0

    /**
     * Mapping of source ID to source name from backup data
     */
    private var sourceMapping: Map<Long, String> = emptyMap()

    private val errors = mutableListOf<Pair<Date, String>>()

    suspend fun restore(uri: Uri, options: RestoreOptions = RestoreOptions()) {
        val startTime = System.currentTimeMillis()
        restoreProgress = 0
        errors.clear()

        performRestore(uri, options)

        val endTime = System.currentTimeMillis()
        val time = endTime - startTime

        val logFile = writeErrorLog()

        notifier.showRestoreComplete(time, errors.size, logFile.parent, logFile.name)
    }

    private suspend fun performRestore(uri: Uri, options: RestoreOptions) {
        val (entryCount, backup) = backupDecoder.decodeMetadata(uri)

        restoreAmount = (if (options.libraryEntries) entryCount else 0) +
            listOf(options.categories, options.appPrefs, options.sourcePrefs, options.extensionRepos).count { it }

        sourceMapping = backup.backupSources.associate { it.sourceId to it.name }

        coroutineScope {
            // Restore categories
            if (options.categories && backup.backupCategories.isNotEmpty()) {
                ensureActive()
                categoriesBackupRestorer.restoreCategories(backup.backupCategories) {
                    restoreProgress += 1
                    showRestoreProgress(restoreProgress, restoreAmount, context.getString(MR.strings.categories))
                }
            }

            if (options.appPrefs) {
                ensureActive()
                val categoryIds = categoriesBackupRestorer.idsByBackupId(backup.backupCategories)
                preferenceBackupRestorer.restoreAppPreferences(backup.backupPreferences, categoryIds) {
                    restoreProgress += 1
                    showRestoreProgress(restoreProgress, restoreAmount, context.getString(MR.strings.app_settings))
                }
            }
            if (options.sourcePrefs) {
                ensureActive()
                preferenceBackupRestorer.restoreSourcePreferences(backup.backupSourcePreferences) {
                    restoreProgress += 1
                    showRestoreProgress(restoreProgress, restoreAmount, context.getString(MR.strings.source_settings))
                }
                savedSearchBackupRestorer.restoreSavedSearches(backup.backupSavedSearches)
            }
            if (options.extensionRepos) {
                ensureActive()
                extensionReposBackupRestorer.restoreExtensionRepos(backup.backupExtensionRepo)
                restoreProgress += 1
                showRestoreProgress(restoreProgress, restoreAmount, context.getString(MR.strings.source_repos))
            }

            // Restore individual manga
            if (options.libraryEntries) {
                val chunk = mutableListOf<BackupManga>()
                backupDecoder.decodeEntries(uri).collect { manga ->
                    chunk += manga
                    if (chunk.size == RESTORE_CHUNK_SIZE) {
                        restoreMangaChunk(chunk, backup.backupCategories)
                        chunk.clear()
                    }
                }
                if (chunk.isNotEmpty()) restoreMangaChunk(chunk, backup.backupCategories)
            }
        }
        // TODO: optionally trigger online library + tracker update
    }

    private suspend fun restoreMangaChunk(
        chunk: List<BackupManga>,
        backupCategories: List<BackupCategory>,
    ) {
        var lastTitle = ""
        handler.await(inTransaction = true) {
            chunk.forEach {
                currentCoroutineContext().ensureActive()
                mangaBackupRestorer.restoreManga(
                    it,
                    backupCategories,
                    onComplete = { manga ->
                        restoreProgress += 1
                        lastTitle = manga.title
                    },
                    onError = { manga, e ->
                        val sourceName = sourceMapping[manga.source] ?: manga.source.toString()
                        errors.add(Date() to "${manga.title} [$sourceName]: ${e.message}")
                    },
                )
            }
        }
        // Only post one notification update per chunk instead of per manga: repeatedly
        // hitting NotificationManager (a Binder IPC, rate-limited by the OS) dominates
        // restore time once the manga themselves are restored in batched transactions.
        showRestoreProgress(restoreProgress, restoreAmount, lastTitle)
    }

    /**
     * Called to update dialog in [BackupConst]
     *
     * @param progress restore progress
     * @param amount total restoreAmount of manga
     * @param title title of restored manga
     */
    private fun showRestoreProgress(
        progress: Int,
        amount: Int,
        title: String,
    ) {
        notifier.showRestoreProgress(title, progress, amount)
    }

    internal fun writeErrorLog(): File {
        try {
            if (errors.isNotEmpty()) {
                val file = context.createFileInCacheDir("yokai_restore.txt")
                val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.getDefault())

                file.bufferedWriter().use { out ->
                    errors.forEach { (date, message) ->
                        out.write("[${sdf.format(date)}] $message\n")
                    }
                }
                return file
            }
        } catch (e: Exception) {
            // Empty
        }
        return File("")
    }
}
