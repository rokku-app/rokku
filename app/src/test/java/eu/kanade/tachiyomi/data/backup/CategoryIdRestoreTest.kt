package eu.kanade.tachiyomi.data.backup

import eu.kanade.tachiyomi.data.backup.models.BackupCategory
import eu.kanade.tachiyomi.data.backup.restore.restorers.CategoriesBackupRestorer
import eu.kanade.tachiyomi.data.backup.restore.restorers.localCategoryId
import eu.kanade.tachiyomi.data.backup.restore.restorers.localCategoryIds
import eu.kanade.tachiyomi.data.database.models.CategoryImpl
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import yokai.domain.category.interactor.GetCategories

class CategoryIdRestoreTest {

    @Test
    fun `Backup ids are translated by category name, and backups without ids map nothing`() = runTest {
        val getCategories = mockk<GetCategories> {
            coEvery { await() } returns listOf(category(7, "Reading"), category(9, "Done"))
        }
        val restorer = CategoriesBackupRestorer(getCategories, mockk())

        restorer.idsByBackupId(
            listOf(BackupCategory("Done", id = 1), BackupCategory("Reading", id = 2), BackupCategory("Gone", id = 3)),
        ) shouldBe mapOf(1 to 9, 2 to 7)
        restorer.idsByBackupId(listOf(BackupCategory("Done"))) shouldBe emptyMap()
    }

    @Test
    fun `Settings keep fixed choices and drop unknown categories`() {
        val ids = mapOf(1 to 9)

        ids.localCategoryId(1) shouldBe 9
        ids.localCategoryId(-2) shouldBe -2
        ids.localCategoryId(5) shouldBe null
        ids.localCategoryIds(setOf("0", "1", "5")) shouldBe setOf("0", "9")
        ids.localCategoryIds(setOf("5")) shouldBe null
        ids.localCategoryIds(emptySet()) shouldBe emptySet()
    }

    private fun category(id: Int, name: String) = CategoryImpl().also {
        it.id = id
        it.name = name
    }
}
