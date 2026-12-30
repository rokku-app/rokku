package eu.kanade.tachiyomi.ui.base.presenter

import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class BaseCoroutinePresenterTest {

    private class Presenter : BaseCoroutinePresenter<Any>() {
        fun subscribe(onJob: (Job) -> Unit) = resubscribe { onJob(launch { awaitCancellation() }) }
    }

    @Test
    fun `resubscribing cancels the previous collectors`() {
        val presenter = Presenter()
        val jobs = java.util.concurrent.LinkedBlockingQueue<Job>()

        presenter.subscribe(jobs::put)
        val first = jobs.take()
        presenter.subscribe(jobs::put)
        val second = jobs.take()

        assertTrue(first.isCancelled)
        assertFalse(second.isCancelled)
        presenter.onDestroy()
    }
}
