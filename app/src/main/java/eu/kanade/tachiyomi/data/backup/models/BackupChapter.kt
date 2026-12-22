package eu.kanade.tachiyomi.data.backup.models

import eu.kanade.tachiyomi.data.database.models.ChapterImpl
import kotlinx.serialization.Serializable
import kotlinx.serialization.protobuf.ProtoNumber
import yokai.data.memoAdapter
import yokai.domain.chapter.models.ChapterDetails

@Serializable
data class BackupChapter(
    // in 1.x some of these values have different names
    // url is called key in 1.x
    @ProtoNumber(1) var url: String,
    @ProtoNumber(2) var name: String,
    @ProtoNumber(3) var scanlator: String? = null,
    @ProtoNumber(4) var read: Boolean = false,
    @ProtoNumber(5) var bookmark: Boolean = false,
    // lastPageRead is called progress in 1.x
    @ProtoNumber(6) var lastPageRead: Int = 0,
    @ProtoNumber(7) var dateFetch: Long = 0,
    @ProtoNumber(8) var dateUpload: Long = 0,
    // chapterNumber is called number is 1.x
    @ProtoNumber(9) var chapterNumber: Float = 0F,
    @ProtoNumber(10) var sourceOrder: Int = 0,

    // Same field number as Mihon's chapter `memo` so backups are interchangeable
    @ProtoNumber(13) var memo: String? = null,

    // Same field numbers and values as Mihon's, for what sources give from tachiyomix 1.7 on
    @ProtoNumber(14) var volume: String? = null,
    @ProtoNumber(17) var language: String? = null,
    @ProtoNumber(18) var contentAccess: Int = 0,
    @ProtoNumber(19) var note: String? = null,
    @ProtoNumber(20) var unlockAt: Long? = null,
    @ProtoNumber(21) var thumbnailUrl: String? = null,
    @ProtoNumber(22) var thumbnailRatio: Double = 1.0,
    @ProtoNumber(23) var views: Long? = null,
    @ProtoNumber(24) var likes: Long? = null,

    // J2K specific values
    @ProtoNumber(800) var pagesLeft: Int = 0,
) {
    fun toChapterImpl(): ChapterImpl {
        return ChapterImpl().apply {
            url = this@BackupChapter.url
            name = this@BackupChapter.name
            chapter_number = this@BackupChapter.chapterNumber
            scanlator = this@BackupChapter.scanlator
            read = this@BackupChapter.read
            bookmark = this@BackupChapter.bookmark
            last_page_read = this@BackupChapter.lastPageRead
            date_fetch = this@BackupChapter.dateFetch
            date_upload = this@BackupChapter.dateUpload
            source_order = this@BackupChapter.sourceOrder
            pages_left = this@BackupChapter.pagesLeft
            memo = memoAdapter.decode(this@BackupChapter.memo ?: "")
            setDetails(
                ChapterDetails.of(
                    volume = this@BackupChapter.volume,
                    language = this@BackupChapter.language,
                    contentAccess = this@BackupChapter.contentAccess.toLong(),
                    unlockAt = this@BackupChapter.unlockAt,
                    note = this@BackupChapter.note,
                    thumbnailUrl = this@BackupChapter.thumbnailUrl,
                    thumbnailRatio = this@BackupChapter.thumbnailRatio,
                    views = this@BackupChapter.views,
                    likes = this@BackupChapter.likes,
                ),
            )
        }
    }

    companion object {
        fun mapper(
            id: Long,
            mangaId: Long,
            url: String,
            name: String,
            scanlator: String?,
            read: Boolean,
            bookmark: Boolean,
            lastPageRead: Long,
            pagesLeft: Long,
            chapterNumber: Double,
            sourceOrder: Long,
            dateFetch: Long,
            dateUpload: Long,
            memo: String,
            volume: String?,
            language: String?,
            contentAccess: Long,
            unlockAt: Long?,
            note: String?,
            thumbnailUrl: String?,
            thumbnailRatio: Double?,
            views: Long?,
            likes: Long?,
        ) = BackupChapter(
            url = url,
            name = name,
            // Older Rokku versions and other forks store a missing scanlator as null
            scanlator = scanlator?.ifBlank { null },
            read = read,
            bookmark = bookmark,
            lastPageRead = lastPageRead.toInt(),
            pagesLeft = pagesLeft.toInt(),
            chapterNumber = chapterNumber.toFloat(),
            sourceOrder = sourceOrder.toInt(),
            dateFetch = dateFetch,
            dateUpload = dateUpload,
            memo = memoAdapter.decode(memo).takeIf { it.isNotEmpty() }?.let(memoAdapter::encode),
            volume = volume,
            language = language,
            contentAccess = contentAccess.toInt(),
            unlockAt = unlockAt,
            note = note,
            thumbnailUrl = thumbnailUrl,
            thumbnailRatio = thumbnailRatio ?: 1.0,
            views = views,
            likes = likes,
        )
    }
}
