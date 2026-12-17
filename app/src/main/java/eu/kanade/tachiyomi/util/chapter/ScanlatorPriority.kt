package eu.kanade.tachiyomi.util.chapter

import eu.kanade.tachiyomi.data.database.models.Chapter
import eu.kanade.tachiyomi.data.download.DownloadManager
import eu.kanade.tachiyomi.domain.manga.models.Manga
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import yokai.domain.chapter.interactor.GetChapter
import yokai.domain.manga.interactor.GetScanlatorPriority

/**
 * How a chapter without a scanlator is stored, the same as in Mihon, so the excluded and preferred
 * groups can match it like any other group.
 */
const val NO_SCANLATOR = ""

fun String?.scanlatorKey(): String = if (isNullOrBlank()) NO_SCANLATOR else this

/**
 * Position of [scanlator] in [priority]; groups not on the list share the last place. A chapter
 * credited to several groups takes the best place among them.
 */
fun scanlatorRank(scanlator: String?, priority: List<String>): Int {
    val key = scanlator.scanlatorKey()
    val exact = priority.indexOf(key)
    if (exact >= 0) return exact
    if (key.isBlank()) return priority.size
    return key.split(ChapterUtil.scanlatorSeparator)
        .map { priority.indexOf(it.trim()) }
        .filter { it >= 0 }
        .minOrNull()
        ?: priority.size
}

/**
 * Keeps one version of each chapter number among [candidates], the one from the best ranked group.
 *
 * A number is dropped when [others] already holds a read version of it, or a version that is kept
 * on the device ([isKept]) from a group ranked at least as well. A chapter that only came out from
 * groups outside the list is still kept, so a chapter is never lost to the list. Chapters without
 * a recognized number can't be matched and are always kept. Order of [candidates] is preserved.
 */
fun <T : Chapter> pickPreferredVersions(
    candidates: List<T>,
    others: List<Chapter>,
    priority: List<String>,
    isKept: (Chapter) -> Boolean,
): List<T> {
    if (priority.isEmpty()) return candidates
    val candidateIds = candidates.mapNotNull { it.id }.toSet()
    val othersByNumber = others
        .filter { it.isRecognizedNumber && (it.id == null || it.id !in candidateIds) }
        .groupBy { it.chapter_number }
    val chosen = candidates
        .filter { it.isRecognizedNumber }
        .groupBy { it.chapter_number }
        .mapNotNull { (number, versions) ->
            val existing = othersByNumber[number].orEmpty()
            if (existing.any { it.read }) return@mapNotNull null
            val best = versions.minBy { scanlatorRank(it.scanlator, priority) }
            val bestKeptRank = existing.filter(isKept).minOfOrNull { scanlatorRank(it.scanlator, priority) }
            if (bestKeptRank != null && bestKeptRank <= scanlatorRank(best.scanlator, priority)) {
                null
            } else {
                number to best
            }
        }
        .toMap()
    return candidates.filter { !it.isRecognizedNumber || chosen[it.chapter_number] === it }
}

/**
 * Applies [visibleOrder], the order the user set for the groups shown to them, to [savedPriority].
 * Saved groups that weren't shown (excluded, or gone from the chapter list) keep their slot, so
 * filtering a group out for a while doesn't lose its place. Shown groups that weren't saved yet go
 * at the end, in their [visibleOrder].
 */
fun mergeScanlatorPriority(savedPriority: List<String>, visibleOrder: List<String>): List<String> {
    val visible = visibleOrder.toSet()
    val queue = ArrayDeque(visibleOrder)
    val merged = savedPriority.map { if (it in visible) queue.removeFirstOrNull() ?: it else it }
    return merged + queue
}

/** [pickPreferredVersions] for chapters about to be downloaded automatically for [manga]. */
suspend fun <T : Chapter> filterAutoDownloadsByScanlatorPriority(
    manga: Manga,
    candidates: List<T>,
    getScanlatorPriority: GetScanlatorPriority = Injekt.get(),
    getChapter: GetChapter = Injekt.get(),
    downloadManager: DownloadManager = Injekt.get(),
): List<T> {
    val mangaId = manga.id ?: return candidates
    if (candidates.isEmpty()) return candidates
    val priority = getScanlatorPriority.await(mangaId)
    if (priority.isEmpty()) return candidates
    return pickPreferredVersions(candidates, getChapter.awaitAll(mangaId, true), priority) {
        downloadManager.isChapterDownloaded(it, manga) || downloadManager.getChapterDownloadOrNull(it) != null
    }
}
