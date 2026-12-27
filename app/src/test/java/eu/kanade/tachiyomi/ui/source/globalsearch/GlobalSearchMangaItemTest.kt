package eu.kanade.tachiyomi.ui.source.globalsearch

import androidx.recyclerview.widget.RecyclerView
import eu.davidea.flexibleadapter.FlexibleAdapter
import eu.davidea.flexibleadapter.items.IFlexible
import eu.kanade.tachiyomi.domain.manga.models.Manga
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class GlobalSearchMangaItemTest {
    private fun holder(): GlobalSearchMangaHolder {
        var updateJob: Job? = null
        val holder = mockk<GlobalSearchMangaHolder>(relaxed = true)
        every { holder.updateJob } answers { updateJob }
        every { holder.updateJob = any() } answers { updateJob = firstArg() }
        return holder
    }

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `rebound holder displays its manga before flow emits and survives old holder unbind`() = runTest {
        val initial = mockk<Manga> { every { id } returns 1L }
        val updated = mockk<Manga>()
        val changes = MutableSharedFlow<Manga?>()
        val item = GlobalSearchMangaItem(initial, changes)
        val adapter = mockk<FlexibleAdapter<IFlexible<RecyclerView.ViewHolder>>>(relaxed = true)
        val oldHolder = holder()
        val newHolder = holder()

        item.bindViewHolder(adapter, oldHolder, 0, null)
        runCurrent()
        item.bindViewHolder(adapter, newHolder, 0, null)
        verify(exactly = 1) { newHolder.bind(initial, false) }

        item.unbindViewHolder(adapter, oldHolder, 0)
        runCurrent()
        changes.emit(updated)
        runCurrent()
        verify(exactly = 1) { newHolder.bind(updated, false) }
        verify(exactly = 0) { oldHolder.bind(updated, false) }
        item.unbindViewHolder(adapter, newHolder, 0)
    }

    @Test
    fun `reused holder ignores updates from its previous manga`() = runTest {
        val old = mockk<Manga> { every { id } returns 1L }
        val stale = mockk<Manga>()
        val new = mockk<Manga> { every { id } returns 2L }
        val updated = mockk<Manga>()
        val oldChanges = MutableSharedFlow<Manga?>()
        val newChanges = MutableSharedFlow<Manga?>()
        val oldItem = GlobalSearchMangaItem(old, oldChanges)
        val newItem = GlobalSearchMangaItem(new, newChanges)
        val adapter = mockk<FlexibleAdapter<IFlexible<RecyclerView.ViewHolder>>>(relaxed = true)
        val reused = holder()

        oldItem.bindViewHolder(adapter, reused, 0, null)
        runCurrent()
        newItem.bindViewHolder(adapter, reused, 0, null)
        verify(exactly = 1) { reused.bind(new, false) }

        oldChanges.emit(stale)
        runCurrent()
        verify(exactly = 0) { reused.bind(stale, false) }
        newChanges.emit(updated)
        runCurrent()
        verify(exactly = 1) { reused.bind(updated, false) }
        newItem.unbindViewHolder(adapter, reused, 0)
    }
}
