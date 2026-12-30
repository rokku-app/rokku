package eu.kanade.tachiyomi.data.download

import android.content.Context
import co.touchlab.kermit.Logger
import com.hippo.unifile.UniFile
import eu.kanade.tachiyomi.data.database.models.Chapter
import eu.kanade.tachiyomi.domain.manga.models.Manga
import eu.kanade.tachiyomi.source.LocalSource
import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.source.SourceManager
import eu.kanade.tachiyomi.source.online.HttpSource
import eu.kanade.tachiyomi.util.storage.DiskUtil
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import uy.kohesive.injekt.injectLazy
import yokai.domain.storage.StorageManager
import yokai.i18n.MR
import yokai.util.lang.getString
import java.io.IOException

/**
 * This class is used to provide the directories where the downloads should be saved.
 * It uses the following path scheme: /<root downloads dir>/<source name>/<manga>/<chapter>
 *
 * @param context the application context.
 */
class DownloadProvider(private val context: Context) {

    private val storageManager: StorageManager by injectLazy()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * The root directory for downloads.
     */
    private var downloadsDir = storageManager.getDownloadsDirectory()

    init {
        storageManager.changes.onEach {
            downloadsDir = storageManager.getDownloadsDirectory()
        }.launchIn(scope)
    }

    /**
     * Returns the download directory for a manga. For internal use only.
     *
     * @param manga the manga to query.
     * @param source the source of the manga.
     */
    internal fun getMangaDir(manga: Manga, source: Source): UniFile {
        try {
            return downloadsDir?.createDirectory(getSourceDirName(source))!!
                .createDirectory(getMangaDirName(manga))!!
        } catch (e: NullPointerException) {
            throw InvalidDownloadLocationException(context.getString(MR.strings.invalid_download_location))
        }
    }

    /**
     * Returns the download directory for a source if it exists.
     *
     * @param source the source to query.
     */
    fun findSourceDir(source: Source): UniFile? {
        return downloadsDir?.findFile(getSourceDirName(source))
    }

    /**
     * Returns the download directory for a manga if it exists.
     *
     * @param manga the manga to query.
     * @param source the source of the manga.
     */
    fun findMangaDir(manga: Manga, source: Source): UniFile? {
        val sourceDir = findSourceDir(source)
        return sourceDir?.findFile(getMangaDirName(manga))
    }

    /**
     * Returns the download directory for a chapter if it exists.
     *
     * @param chapter the chapter to query.
     * @param manga the manga of the chapter.
     * @param source the source of the chapter.
     */
    fun findChapterDir(chapter: Chapter, manga: Manga, source: Source): UniFile? {
        val mangaDir = findMangaDir(manga, source)
        return getValidChapterDirNames(chapter).asSequence()
            .mapNotNull { mangaDir?.findFile(it) ?: mangaDir?.findFile("$it.cbz") }
            .firstOrNull()
    }

    /**
     * Returns a list of downloaded directories for the chapters that exist.
     *
     * @param chapters the chapters to query.
     * @param manga the manga of the chapter.
     * @param source the source of the chapter.
     */
    fun findChapterDirs(chapters: List<Chapter>, manga: Manga, source: Source): List<UniFile> {
        val mangaDir = findMangaDir(manga, source) ?: return emptyList()
        return chapters.mapNotNull { chapter ->
            getValidChapterDirNames(chapter).map { listOf(it, "$it.cbz") }.flatten().asSequence()
                .mapNotNull { mangaDir.findFile(it) }
                .firstOrNull()
        }
    }

    /**
     * Renames the chapter folders with id's and removes it + null scanlators
     *
     * @param chapters the chapters to query.
     * @param manga the manga of the chapter.
     * @param source the source of the chapter.
     */
    /*
    fun renameChapters() {
        val sourceManager by injectLazy<SourceManager>()
        val mangas = db.getFavoriteMangas().executeAsBlocking()
        mangas.forEach sfor@{ manga ->
            val sourceId = manga.source
            val source = sourceManager.get(sourceId) ?: return@sfor
            val mangaDir = findMangaDir(manga, source) ?: return@sfor
            mangaDir.listFiles()?.forEach {
                val nameSplit = it.name?.split("_")?.toMutableList() ?: return@sfor
                if (nameSplit.size > 2 && nameSplit.first().first().isDigit()) {
                    nameSplit.removeAt(0)
                    val newName = nameSplit.joinToString("_").removePrefix("null_")
                    it.renameTo(newName)
                }
            }
        }
    }
     */

    fun renameMangaFolder(from: String, to: String, sourceId: Long): Boolean {
        val sourceManager by injectLazy<SourceManager>()
        val source = sourceManager.get(sourceId) ?: return false
        val sourceDir = findSourceDir(source) ?: return false
        val oldName = DiskUtil.buildValidFilename(from)
        val newName = DiskUtil.buildValidFilename(to)
        if (oldName == newName) return false

        val oldDir = sourceDir.findFile(oldName) ?: return false
        val newDir = if (oldName.equals(newName, ignoreCase = true)) null else sourceDir.findFile(newName)
        return if (newDir == null) oldDir.renameTo(newName) else oldDir.moveChaptersTo(newDir)
    }

    /**
     * Returns a list of all files in manga directory
     *
     * @param chapters the chapters to query.
     * @param manga the manga of the chapter.
     * @param source the source of the chapter.
     */
    fun findUnmatchedChapterDirs(
        chapters: List<Chapter>,
        manga: Manga,
        source: Source,
    ): List<UniFile> {
        val mangaDir = findMangaDir(manga, source) ?: return emptyList()
        val chapterNameHashSet = chapters.map { it.name }.toHashSet()
        // Match both the ID-suffixed and plain names, regardless of the current
        // "Download with ID" setting - otherwise toggling it would make existing
        // downloads look unmatched and get deleted by the cleanup this backs.
        val scanlatorNameHashSet = chapters.flatMap {
            listOf(getChapterDirName(it), getChapterDirName(it, includeId = true))
        }.toHashSet()
        val scanlatorCbzNameHashSet = chapters.flatMap {
            listOf("${getChapterDirName(it)}.cbz", "${getChapterDirName(it, includeId = true)}.cbz")
        }.toHashSet()

        return mangaDir.listFiles().orEmpty().asList().filter { file ->
            file.name?.let { fileName ->
                if (fileName.endsWith(Downloader.TMP_DIR_SUFFIX)) {
                    return@filter true
                }
                // check this first because this is the normal name format
                if (scanlatorNameHashSet.contains(fileName)) {
                    return@filter false
                }
                if (scanlatorCbzNameHashSet.contains(fileName)) {
                    return@filter false
                }

                val afterScanlatorCheck = fileName.substringAfter("_")
                // check both these don't exist because who knows how a chapter name is and it might not trim scanlator correctly
                return@filter !chapterNameHashSet.contains(fileName) &&
                    !chapterNameHashSet.contains(afterScanlatorCheck)
            }
            // everything else is considered true
            return@filter true
        }
    }

    /**
     * Returns a list of downloaded directories for the chapters that exist.
     *
     * @param chapters the chapters to query.
     * @param manga the manga of the chapter.
     * @param source the source of the chapter.
     */
    fun findTempChapterDirs(chapters: List<Chapter>, manga: Manga, source: Source): List<UniFile> {
        val mangaDir = findMangaDir(manga, source) ?: return emptyList()
        return chapters.flatMap {
            listOfNotNull(
                mangaDir.findFile("${getChapterDirName(it)}_tmp"),
                mangaDir.findFile("${getChapterDirName(it, includeId = true)}_tmp"),
            )
        }
    }

    /**
     * Returns the download directory name for a source.
     *
     * @param source the source to query.
     */
    fun getSourceDirName(source: Source): String {
        // A source implementing Source directly keeps Any.toString, which changes on every launch
        return if (source is HttpSource || source is LocalSource || source is SourceManager.StubSource) {
            source.toString()
        } else {
            "${source.name} (${source.lang.uppercase()})"
        }
    }

    /**
     * Returns the download directory name for a manga.
     *
     * @param manga the manga to query.
     */
    fun getMangaDirName(manga: Manga): String {
        return DiskUtil.buildValidFilename(manga.originalTitle)
    }

    /**
     * Returns the chapter directory name for a chapter.
     *
     * @param chapter the chapter to query.
     */
    fun getChapterDirName(chapter: Chapter, includeBlank: Boolean = false, includeId: Boolean = false): String {
        return DiskUtil.buildValidFilename(
            if (!chapter.scanlator.isNullOrBlank()) {
                "${chapter.scanlator}_${chapter.name}"
            } else {
                (if (includeBlank) "_" else "") + chapter.name
            } + (if (includeId) "_${chapter.id}" else ""),
        )
    }

    /**
     * Returns valid downloaded chapter directory names.
     *
     * @param chapter the chapter to query.
     */
    fun getValidChapterDirNames(chapter: Chapter): List<String> {
        return buildList {
            add(getChapterDirName(chapter))
            add(getChapterDirName(chapter, includeBlank = true))

            add(getChapterDirName(chapter, includeBlank = false, includeId = true))
            add(getChapterDirName(chapter, includeBlank = true, includeId = true))

            // Legacy chapter directory name used in v0.8.4 and before
            add(DiskUtil.buildValidFilename(chapter.name))
        }.distinct()
    }
}

class InvalidDownloadLocationException(message: String) : Exception(message)

/** The chapter directory name behind a finished or unfinished download */
internal val UniFile.chapterDirName: String?
    get() = name?.removeSuffix(Downloader.TMP_DIR_SUFFIX)?.removeSuffix(".cbz")

/**
 * Deletes the downloads in this directory that are in [names], unless also in [keep].
 *
 * @return the chapter directory names of what was deleted.
 */
internal fun UniFile.deleteChapterDirs(names: Set<String>, keep: Set<String>): List<String> =
    listFiles().orEmpty().mapNotNull { file ->
        val name = file.chapterDirName ?: return@mapNotNull null
        name.takeIf { it in names && it !in keep && file.delete() }
    }

internal fun UniFile.deleteIfEmpty() {
    if (listFiles()?.isEmpty() == true) delete()
}

/**
 * Moves the chapters of this directory to [target], leaving behind the ones it already has. A chapter is only deleted
 * here after all of it was copied.
 *
 * @return whether any chapter was moved.
 */
internal fun UniFile.moveChaptersTo(target: UniFile): Boolean {
    var moved = false
    try {
        listFiles().orEmpty().forEach { chapter ->
            val name = chapter.name ?: return@forEach
            if (target.findFile(name) != null) return@forEach
            val tmpName = name + Downloader.TMP_DIR_SUFFIX
            target.findFile(tmpName)?.delete()
            if (chapter.copyTo(target, tmpName) && target.findFile(tmpName)?.renameTo(name) == true) {
                chapter.delete()
                moved = true
            } else {
                target.findFile(tmpName)?.delete()
            }
        }
        if (moved && listFiles()?.isEmpty() == true) delete()
    } catch (e: IOException) {
        Logger.e(e) { "Failed to move the downloaded chapters" }
    }
    return moved
}

private fun UniFile.copyTo(dir: UniFile, name: String): Boolean {
    if (isDirectory) {
        // Unreadable directories are also listed as empty
        val files = listFiles()?.takeIf { it.isNotEmpty() } ?: return false
        val copy = dir.createDirectory(name) ?: return false
        return files.all { file -> file.name?.let { file.copyTo(copy, it) } == true }
    }
    val copy = dir.createFile(name) ?: return false
    openInputStream().use { input -> copy.openOutputStream().use { input.copyTo(it) } }
    return copy.length() == length()
}
