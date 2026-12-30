package eu.kanade.tachiyomi.data.backup.models

import eu.kanade.tachiyomi.data.database.models.Category
import eu.kanade.tachiyomi.data.database.models.CategoryImpl
import kotlinx.serialization.Serializable
import kotlinx.serialization.protobuf.ProtoNumber

@Serializable
class BackupCategory(
    @ProtoNumber(1) var name: String,
    @ProtoNumber(2) var order: Int = 0,
    // Same field number as Mihon's `id`, for the settings that refer to a category
    @ProtoNumber(3) var id: Long = 0,
    // Bump by 100 to specify this is a 0.x value
    @ProtoNumber(100) var flags: Int = 0,

    // J2K Specific values
    @ProtoNumber(800) var mangaSort: Char? = null,
) {
    fun getCategoryImpl(): CategoryImpl {
        return CategoryImpl().apply {
            name = this@BackupCategory.name
            flags = this@BackupCategory.flags
            order = this@BackupCategory.order
            mangaSort = this@BackupCategory.mangaSort
        }
    }

    companion object {
        fun copyFrom(category: Category): BackupCategory {
            return BackupCategory(
                id = category.id?.toLong() ?: 0L,
                name = category.name,
                order = category.order,
                flags = category.flags,
                mangaSort = category.mangaSort,
            )
        }
    }
}
