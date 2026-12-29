package yokai.presentation.category.components

import eu.kanade.tachiyomi.core.preference.CheckboxState
import eu.kanade.tachiyomi.data.database.models.Category
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import yokai.i18n.MR

class SetCategoriesSheetTest {

    private val reading = Category.create("Reading")
    private val finished = Category.create("Finished")

    private fun checked(category: Category) = CheckboxState.State.Checked(category)
    private fun unchecked(category: Category) = CheckboxState.State.None(category)

    private fun action(
        initial: List<CheckboxState<Category>>,
        selection: List<CheckboxState<Category>>,
        addingToLibrary: Boolean = false,
    ) = getCategoriesAction(initial, selection, addingToLibrary).let { (action, categories) ->
        action to categories.toList()
    }

    @Test
    fun `an entry being added is always added to the checked categories`() {
        action(
            initial = listOf(unchecked(reading), unchecked(finished)),
            selection = listOf(checked(reading), unchecked(finished)),
            addingToLibrary = true,
        ) shouldBe (MR.strings.add_to_ to listOf(reading))
    }

    @Test
    fun `an unchanged selection is kept`() {
        val selection = listOf(checked(reading), unchecked(finished))
        action(selection, selection) shouldBe (MR.strings.keep_in_ to listOf(reading))
    }

    @Test
    fun `an extra category is added and a missing one is removed`() {
        val one = listOf(checked(reading), unchecked(finished))
        val both = listOf(checked(reading), checked(finished))
        action(one, both) shouldBe (MR.strings.add_to_ to listOf(finished))
        action(both, one) shouldBe (MR.strings.remove_from_ to listOf(finished))
    }

    @Test
    fun `swapping categories moves the entry`() {
        action(
            initial = listOf(checked(reading), unchecked(finished)),
            selection = listOf(unchecked(reading), checked(finished)),
        ) shouldBe (MR.strings.move_to_ to listOf(finished))
    }

    @Test
    fun `a category only some entries have can be added to all or removed`() {
        val mixed = listOf(CheckboxState.TriState.Exclude(reading), checked(finished))
        action(
            initial = mixed,
            selection = listOf(CheckboxState.TriState.Include(reading), checked(finished)),
        ) shouldBe (MR.strings.add_to_ to listOf(reading))
        action(
            initial = mixed,
            selection = listOf(CheckboxState.TriState.None(reading), checked(finished)),
        ) shouldBe (MR.strings.remove_from_ to listOf(reading))
    }
}
