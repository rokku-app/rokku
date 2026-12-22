package eu.kanade.tachiyomi.data.backup.models

import eu.kanade.tachiyomi.data.database.models.ChapterImpl
import eu.kanade.tachiyomi.data.database.models.MangaImpl
import eu.kanade.tachiyomi.data.database.models.TrackImpl
import eu.kanade.tachiyomi.data.database.models.readingModeType
import eu.kanade.tachiyomi.data.library.CustomMangaManager
import eu.kanade.tachiyomi.domain.manga.models.Manga
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.source.model.UpdateStrategy
import eu.kanade.tachiyomi.source.model.safeMemo
import kotlinx.serialization.Serializable
import kotlinx.serialization.protobuf.ProtoNumber
import yokai.data.key
import yokai.data.memoAdapter
import yokai.data.trackersFromKeys
import yokai.domain.library.custom.model.CustomMangaInfo
import yokai.domain.manga.models.MangaDetails

@Suppress("DEPRECATION")
@Serializable
data class BackupManga(
    // in 1.x some of these values have different names
    @ProtoNumber(1) var source: Long,
    // url is called key in 1.x
    @ProtoNumber(2) var url: String,
    @ProtoNumber(3) var title: String = "",
    @ProtoNumber(4) var artist: String? = null,
    @ProtoNumber(5) var author: String? = null,
    @ProtoNumber(6) var description: String? = null,
    @ProtoNumber(7) var genre: List<String> = emptyList(),
    @ProtoNumber(8) var status: Int = 0,
    // thumbnailUrl is called cover in 1.x
    @ProtoNumber(9) var thumbnailUrl: String? = null,
    // @ProtoNumber(10) val customCover: String = "", 1.x value, not used in 0.x
    // @ProtoNumber(11) val lastUpdate: Long = 0, 1.x value, not used in 0.x
    // @ProtoNumber(12) val lastInit: Long = 0, 1.x value, not used in 0.x
    @ProtoNumber(13) var dateAdded: Long = 0,
    @ProtoNumber(14) var viewer: Int = 0, // Replaced by viewer_flags
    // @ProtoNumber(15) val flags: Int = 0, 1.x value, not used in 0.x
    @ProtoNumber(16) var chapters: List<BackupChapter> = emptyList(),
    @ProtoNumber(17) var categories: List<Int> = emptyList(),
    @ProtoNumber(18) var tracking: List<BackupTracking> = emptyList(),
    // Bump by 100 for values that are not saved/implemented in 1.x but are used in 0.x
    @ProtoNumber(100) var favorite: Boolean = true,
    @ProtoNumber(101) var chapterFlags: Int = 0,
    @ProtoNumber(102) var brokenHistory: List<BrokenBackupHistory> = emptyList(),
    @ProtoNumber(103) var viewer_flags: Int? = null,
    @ProtoNumber(104) var history: List<BackupHistory> = emptyList(),
    @ProtoNumber(105) var updateStrategy: UpdateStrategy = UpdateStrategy.ALWAYS_UPDATE,
    @ProtoNumber(108) var excludedScanlators: List<String> = emptyList(),

    // SY specific values
    @ProtoNumber(602) var customStatus: Int = 0,

    // J2K specific values
    @ProtoNumber(800) var customTitle: String? = null,
    @ProtoNumber(801) var customArtist: String? = null,
    @ProtoNumber(802) var customAuthor: String? = null,
    // skipping 803 due to using duplicate value in previous builds
    @ProtoNumber(804) var customDescription: String? = null,
    @ProtoNumber(805) var customGenre: List<String>? = null,

    // Same field number as Mihon's `memo` so backups are interchangeable
    @ProtoNumber(112) var memo: String? = null,

    // Same field number as Mihon's `nextUpdate` (epoch millis, 0 when unknown)
    @ProtoNumber(113) var nextUpdate: Long = 0,

    // Same field numbers and values as Mihon's, for what sources give from tachiyomix 1.7 on
    @ProtoNumber(114) var altTitles: List<String> = emptyList(),
    @ProtoNumber(116) var language: String? = null,
    @ProtoNumber(117) var contentRating: Int? = null,
    @ProtoNumber(118) var score: Int? = null,
    @ProtoNumber(119) var readingMode: Int? = null,
    @ProtoNumber(120) var votes: Int? = null,
    @ProtoNumber(121) var originalLanguage: String? = null,
    @ProtoNumber(122) var externalLinks: List<BackupExternalLink> = emptyList(),
    @ProtoNumber(123) var trackers: Map<String, String> = emptyMap(),
    @ProtoNumber(124) var views: Long? = null,
    @ProtoNumber(125) var likes: Long? = null,
    @ProtoNumber(126) var followers: Long? = null,
    @ProtoNumber(127) var extraInfo: List<BackupExtraInfo> = emptyList(),

    // Rokku specific values, numbered far above the other forks' ranges
    @ProtoNumber(1000) var scanlatorPriority: List<String> = emptyList(),
) {
    fun getMangaImpl(): MangaImpl {
        return MangaImpl(
            source = this.source,
            url = this.url,
        ).apply {
            title = this@BackupManga.title
            artist = this@BackupManga.artist
            author = this@BackupManga.author
            description = this@BackupManga.description
            genre = this@BackupManga.genre.joinToString()
            status = this@BackupManga.status
            thumbnail_url = this@BackupManga.thumbnailUrl
            favorite = this@BackupManga.favorite
            date_added = this@BackupManga.dateAdded
            viewer_flags = (
                this@BackupManga.viewer_flags
                    ?: this@BackupManga.viewer
                ).takeIf { it != 0 }
                ?: -1
            chapter_flags = this@BackupManga.chapterFlags
            update_strategy = this@BackupManga.updateStrategy
            memo = memoAdapter.decode(this@BackupManga.memo ?: "")
            next_update = this@BackupManga.nextUpdate
            details = getDetails()
        }
    }

    fun setDetails(details: MangaDetails) {
        altTitles = details.altTitles
        language = details.language
        contentRating = details.contentRating?.ordinal
        score = details.rating?.score
        readingMode = details.readingMode?.ordinal
        votes = details.rating?.votes
        originalLanguage = details.originalLanguage
        externalLinks = details.externalLinks.map { BackupExternalLink(it.label, it.url, it.language) }
        trackers = details.trackers.mapKeys { it.key.key }
        views = details.stats.views
        likes = details.stats.likes
        followers = details.stats.followers
        extraInfo = details.extraInfo.map { BackupExtraInfo(it.label, it.value) }
    }

    private fun getDetails() = MangaDetails(
        altTitles = altTitles,
        language = language,
        originalLanguage = originalLanguage,
        contentRating = contentRating?.let(SManga.ContentRating.entries::getOrNull),
        rating = score?.let { SManga.Rating(it, votes) },
        readingMode = readingMode?.let(SManga.ReadingMode.entries::getOrNull),
        externalLinks = externalLinks.map { SManga.ExternalLink(it.label, it.url, it.language) },
        extraInfo = extraInfo.map { SManga.ExtraInfo(it.label, it.value) },
        trackers = trackersFromKeys(trackers),
        stats = SManga.Stats(views, likes, followers),
    ).sanitized()

    fun getChaptersImpl(): List<ChapterImpl> {
        return chapters.map {
            it.toChapterImpl()
        }
    }

    fun getCustomMangaInfo(): CustomMangaInfo? {
        if (customTitle != null ||
            customArtist != null ||
            customAuthor != null ||
            customDescription != null ||
            customGenre != null ||
            customStatus != 0
        ) {
            return CustomMangaInfo(
                mangaId = 0L,
                title = customTitle,
                author = customAuthor,
                artist = customArtist,
                description = customDescription,
                genre = customGenre?.joinToString(),
                status = customStatus,
            )
        }
        return null
    }

    fun getTrackingImpl(): List<TrackImpl> {
        return tracking.map {
            it.getTrackingImpl()
        }
    }

    companion object {
        fun copyFrom(manga: Manga, customMangaManager: CustomMangaManager?): BackupManga {
            return BackupManga(
                url = manga.url,
                title = manga.originalTitle,
                artist = manga.originalArtist,
                author = manga.originalAuthor,
                description = manga.originalDescription,
                genre = manga.getOriginalGenres() ?: emptyList(),
                status = manga.originalStatus,
                thumbnailUrl = manga.thumbnail_url,
                favorite = manga.favorite,
                source = manga.source,
                dateAdded = manga.date_added,
                viewer = manga.readingModeType,
                viewer_flags = manga.viewer_flags.takeIf { it != -1 } ?: 0,
                chapterFlags = manga.chapter_flags,
                updateStrategy = manga.update_strategy,
                excludedScanlators = emptyList(),
                memo = manga.safeMemo().takeIf { it.isNotEmpty() }?.let(memoAdapter::encode),
                nextUpdate = manga.next_update,
            ).also { backupManga ->
                customMangaManager?.getManga(manga)?.let {
                    backupManga.customTitle = it.title
                    backupManga.customArtist = it.artist
                    backupManga.customAuthor = it.author
                    backupManga.customDescription = it.description
                    backupManga.customGenre = it.genres.ifEmpty { null }
                    backupManga.customStatus = it.status
                }
            }
        }
    }
}
