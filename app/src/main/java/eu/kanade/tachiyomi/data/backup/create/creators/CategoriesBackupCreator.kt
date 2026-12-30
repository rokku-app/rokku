package eu.kanade.tachiyomi.data.backup.create.creators

import eu.kanade.tachiyomi.data.backup.create.BackupOptions
import eu.kanade.tachiyomi.data.backup.models.BackupCategory
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import yokai.domain.category.interactor.GetCategories

class CategoriesBackupCreator(
    private val getCategories: GetCategories = Injekt.get(),
) {
    /**
     * Backup the categories of library
     *
     * @return list of [BackupCategory] to be backed up
     */
    suspend operator fun invoke(): List<BackupCategory> {
        // Entries refer to their categories by order, which two of them can share after a restore
        return getCategories.await()
            .mapIndexed { index, category -> BackupCategory.copyFrom(category).also { it.order = index } }
    }
}
