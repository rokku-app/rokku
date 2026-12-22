package eu.kanade.tachiyomi.source.model

import kotlinx.serialization.json.JsonObject
import kotlin.jvm.Transient

class SChapterImpl : SChapter {

    override lateinit var url: String

    override lateinit var name: String

    override var chapter_number: Float = -1f

    override var scanlator: String? = null

    override var date_upload: Long = 0

    override var thumbnail: SChapter.Thumbnail? = null

    override var volume: String? = null

    override var language: String? = null

    override var contentAccess: SChapter.ContentAccess = SChapter.ContentAccess.Open

    override var note: String? = null

    override var stats: SChapter.Stats = SChapter.Stats()

    @Transient
    override var memo: JsonObject = JsonObject(emptyMap())
}
