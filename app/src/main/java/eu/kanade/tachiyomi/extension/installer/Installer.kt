package eu.kanade.tachiyomi.extension.installer

import android.content.Context
import android.net.Uri
import androidx.annotation.CallSuper
import eu.kanade.tachiyomi.extension.ExtensionManager
import uy.kohesive.injekt.injectLazy
import java.util.Collections
import java.util.concurrent.atomic.AtomicReference

abstract class Installer(
    internal val context: Context,
    // TODO: Remove finishedQueue
    internal val finishedQueue: (Installer) -> Unit,
) {

    private val extensionManager: ExtensionManager by injectLazy()

    private var waitingInstall = AtomicReference<Entry>(null)

    // Iterate it only while holding its lock: install results arrive on the main thread, failures on an IO thread
    private val queue = Collections.synchronizedList(mutableListOf<Entry>())

    abstract var ready: Boolean

    fun isInQueue(pkgName: String) = synchronized(queue) { queue.any { it.pkgName == pkgName } }

    /**
     * Add an item to install queue.
     *
     * @param downloadId Download ID as known by [ExtensionManager]
     * @param uri Uri of APK to install
     */
    fun addToQueue(downloadId: Long, pkgName: String, uri: Uri) {
        queue.add(Entry(downloadId, pkgName, uri))
        checkQueue()
    }

    @CallSuper
    open fun processEntry(entry: Entry) {
        extensionManager.setInstalling(entry.downloadId, entry.uri.hashCode())
    }

    /**
     * Tells the queue to continue processing the next entry and updates the install step
     * of the completed entry ([waitingInstall]) to [ExtensionManager].
     *
     * @param resultStep new install step for the processed entry.
     * @see waitingInstall
     */
    fun continueQueue(succeeded: Boolean) {
        val completedEntry = waitingInstall.getAndSet(null)
        if (completedEntry != null) {
            extensionManager.setInstallationResult(completedEntry.downloadId, succeeded)
            checkQueue()
        }
    }

    fun checkQueue() {
        if (!ready) {
            return
        }
        val nextEntry = synchronized(queue) {
            if (queue.isEmpty()) {
                null
            } else {
                if (!waitingInstall.compareAndSet(null, queue.first())) return
                queue.removeAt(0)
            }
        }
        if (nextEntry == null) {
            finishedQueue(this)
        } else {
            processEntry(nextEntry)
        }
    }

    @CallSuper
    open fun onDestroy() {
        val remaining = synchronized(queue) { queue.toList().also { queue.clear() } }
        remaining.forEach { extensionManager.setInstallationResult(it.pkgName, false) }
        waitingInstall.set(null)
    }

    data class Entry(
        val downloadId: Long,
        val pkgName: String,
        val uri: Uri,
    )
}
