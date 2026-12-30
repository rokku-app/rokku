package eu.kanade.tachiyomi.ui.base.presenter

import androidx.annotation.CallSuper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.lang.ref.WeakReference

open class BaseCoroutinePresenter<T> {
    var presenterScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var weakView: WeakReference<T>? = null
    private var subscriptions: Job? = null
    protected val view: T?
        get() = weakView?.get()

    /**
     * Attaches a view to the presenter.
     *
     * @param view a view to attach.
     */
    open fun attachView(view: T?) {
        weakView = WeakReference(view)
    }

    open fun onCreate() {
    }

    // Controllers call onCreate again when their view is recreated, so the previous collectors must stop.
    protected fun resubscribe(block: CoroutineScope.() -> Unit) {
        subscriptions?.cancel()
        subscriptions = presenterScope.launch { block() }
    }

    @CallSuper
    open fun onDestroy() {
        presenterScope.cancel()
        weakView = null
    }
}
