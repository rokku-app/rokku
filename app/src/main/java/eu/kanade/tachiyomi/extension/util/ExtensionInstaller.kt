package eu.kanade.tachiyomi.extension.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.net.toUri
import co.touchlab.kermit.Logger
import eu.kanade.tachiyomi.extension.ExtensionInstallerJob
import eu.kanade.tachiyomi.extension.ExtensionManager
import eu.kanade.tachiyomi.extension.installer.ShizukuInstaller
import eu.kanade.tachiyomi.extension.model.InstallStep
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.awaitSuccess
import eu.kanade.tachiyomi.ui.extension.ExtensionIntallInfo
import eu.kanade.tachiyomi.util.storage.getUriCompat
import eu.kanade.tachiyomi.util.system.e
import eu.kanade.tachiyomi.util.system.isOnline
import eu.kanade.tachiyomi.util.system.isPackageInstalled
import eu.kanade.tachiyomi.util.system.launchUI
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onSubscription
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.flow.transformWhile
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import okhttp3.CacheControl
import okhttp3.OkHttpClient
import okhttp3.Request
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import uy.kohesive.injekt.injectLazy
import yokai.domain.base.BasePreferences
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.cancellation.CancellationException

/**
 * The installer which installs, updates and uninstalls the extensions.
 *
 * @param context The application context.
 */
internal class ExtensionInstaller(private val context: Context) {

    private val httpClient: OkHttpClient by lazy { Injekt.get<NetworkHelper>().client }

    /**
     * The currently requested downloads, with the package name (unique id) as key, and the id
     * the installers report their results with.
     */
    val activeDownloads = ConcurrentHashMap<String, Long>()
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val downloadedFiles = ConcurrentHashMap<String, File>()
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var installer: ShizukuInstaller? = null

    private val shizukuInstaller: ShizukuInstaller?
        get() = installer ?: run {
            try {
                installer = ShizukuInstaller(context) {
                    it.onDestroy()
                    ioScope.launch {
                        delay(500)
                        _downloadsSharedFlow.emit("Finished" to (InstallStep.Installed to null))
                    }
                    installer = null
                }
            } catch (e: Exception) {
                ioScope.launchUI {
                    context.toast(e.message)
                }
            }
            installer
        }

    /**
     * StateFlow used to notify the installation step of every download.
     *
     * Buffered so [emitToFlow] can emit synchronously (see below) instead of spawning a new
     * coroutine per call, which on the multi-threaded [ioScope] dispatcher could let a package's
     * own state transitions (e.g. Installing -> Installed) race and be delivered out of order,
     * especially when several extensions are being installed/updated at once.
     */
    private val _downloadsSharedFlow = MutableSharedFlow<Pair<String, ExtensionIntallInfo>>(
        extraBufferCapacity = 64,
    )
    val downloadSharedFlow = _downloadsSharedFlow.asSharedFlow()

    /** Map of download id to installer session id */
    val downloadInstallerMap = ConcurrentHashMap<String, Int>()
    fun emitToFlow(name: String, extensionInfo: ExtensionIntallInfo) {
        _downloadsSharedFlow.tryEmit(name to extensionInfo)
    }

    /**
     * Adds the given extension to the downloads queue and returns a flow containing its
     * step in the installation process.
     *
     * @param url The url of the apk.
     * @param extension The extension to install.
     */
    suspend fun downloadAndInstall(
        url: String,
        extension: ExtensionManager.ExtensionInfo,
        scope: CoroutineScope,
    ): Flow<ExtensionIntallInfo> {
        val pkgName = extension.pkgName

        if (!context.isOnline()) {
            return flowOf(ExtensionIntallInfo(InstallStep.Error, null))
        }

        activeJobs.remove(pkgName)?.cancel()
        if (activeDownloads.containsKey(pkgName)) {
            deleteDownload(pkgName)
        }
        val oldInstall = downloadInstallerMap[pkgName]
        if (oldInstall != null) {
            try {
                context.packageManager.packageInstaller.abandonSession(oldInstall)
            } catch (_: Exception) {
            }
            downloadInstallerMap.remove(pkgName)
        }

        val downloadId = pkgName.hashCode().toLong()
        activeDownloads[pkgName] = downloadId

        // Lazy so that no step is emitted before the returned flow is subscribed to
        val job = scope.launch(Dispatchers.IO, CoroutineStart.LAZY) {
            try {
                emitToFlow(pkgName, ExtensionIntallInfo(InstallStep.Downloading, null))
                val file = File.createTempFile("extension_", ".apk", context.cacheDir)
                downloadedFiles[pkgName] = file
                httpClient.downloadApk(url, file)
                ensureActive()
                emitToFlow(pkgName, ExtensionIntallInfo(InstallStep.Loading, null))
                // Shizuku's installer is created on demand and isn't safe to create from several threads
                withContext(Dispatchers.Main) { installApk(downloadId, file) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.e(e) { "Extension installation failed" }
                emitToFlow(pkgName, ExtensionIntallInfo(InstallStep.Error, null))
                return@launch
            }

            pollInstallStatus(pkgName).collect { _downloadsSharedFlow.emit(pkgName to it) }
        }
        activeJobs[pkgName] = job

        return _downloadsSharedFlow
            .onSubscription { job.start() }
            .filter { it.first == pkgName }
            .map { it.second }
            .flowOn(Dispatchers.IO)
            .transformWhile {
                emit(it)
                !it.first.isCompleted()
            }
            .onCompletion {
                // A newer request for this package owns the download now
                if (activeJobs.remove(pkgName, job)) {
                    job.cancel()
                    deleteDownload(pkgName)
                }
            }
    }

    /**
     * Returns a flow that polls the given installer session for its status every half second, as the
     * manager doesn't have any notification system. This will only stop once
     *
     * @param pkgName The pkgName of the download mapped to the session to poll.
     */
    private fun pollInstallStatus(pkgName: String): Flow<ExtensionIntallInfo> {
        return flow {
            while (true) {
                val sessionId = downloadInstallerMap[pkgName]
                if (sessionId != null) {
                    val session =
                        context.packageManager.packageInstaller.getSessionInfo(sessionId)
                    emit(InstallStep.Installing to session)
                }
                delay(500)
            }
        }
            .takeWhile { info ->
                val sessionId = downloadInstallerMap[pkgName]
                if (sessionId != null) {
                    info.second != null || installer?.isInQueue(pkgName) == true
                } else {
                    true
                }
            }
            .catch {
                Logger.e(it)
            }
            .onCompletion {
                emit(InstallStep.Done to null)
            }
    }

    /**
     * Starts an intent to install the downloaded extension.
     *
     * @param file The apk to install.
     */
    private fun installApk(downloadId: Long, file: File) {
        val uri = file.getUriCompat(context)
        val pkgName = activeDownloads.entries.find { it.value == downloadId }?.key
        // Always drive the install through ExtensionInstallActivity so the system's confirmation
        // dialog is shown directly. The background-broadcast path (ExtensionInstallBroadcast) used
        // to be preferred for updates on Android 12+ to dodge background-activity-launch
        // restrictions, but it falls back to a tap-to-confirm notification whose PackageInstaller
        // session can get stuck pending forever if that notification is missed or the tap doesn't
        // resume it.
        val useActivity = true
        val basePreferences: BasePreferences by injectLazy()
        when (basePreferences.extensionInstaller().get()) {
            BasePreferences.ExtensionInstaller.SHIZUKU -> {
                pkgName ?: return
                setInstalling(pkgName, uri.hashCode())
                shizukuInstaller?.addToQueue(downloadId, pkgName, uri)
            }

            BasePreferences.ExtensionInstaller.PRIVATE -> installPrivately(pkgName, file)

            else -> {
                val extensionManager = Injekt.get<ExtensionManager>()
                if (extensionManager.installedExtensionsFlow.value.find { it.pkgName == pkgName }?.isShared == false) {
                    installPrivately(pkgName, file)
                    return
                }
                val intent =
                    if (useActivity) {
                        Intent(context, ExtensionInstallActivity::class.java)
                    } else {
                        Intent(context, ExtensionInstallBroadcast::class.java)
                    }
                        .setDataAndType(uri, APK_MIME)
                        .putExtra(EXTRA_DOWNLOAD_ID, downloadId)
                        .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (useActivity) {
                    context.startActivity(intent)
                } else {
                    context.sendBroadcast(intent)
                }
            }
        }
    }

    private fun installPrivately(pkgName: String?, file: File) {
        pkgName ?: return
        setInstallationResult(pkgName, ExtensionLoader.installPrivateExtensionFile(context, file))
    }

    /**
     * Starts an intent to uninstall the extension by the given package name.
     *
     * @param pkgName The package name of the extension to uninstall
     */
    fun uninstallApk(pkgName: String) {
        if (context.isPackageInstalled(pkgName)) {
            @Suppress("DEPRECATION")
            val intent = Intent(Intent.ACTION_UNINSTALL_PACKAGE, "package:$pkgName".toUri())
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        } else {
            ExtensionLoader.uninstallPrivateExtension(context, pkgName)
            ExtensionInstallReceiver.notifyRemoved(context, pkgName)
        }
    }

    /**
     * Sets the result of the installation of an extension.
     *
     * @param pkgName the name of the package being installed
     * @param sessionId The id of the package manager's session or other installer.
     */
    fun setInstalling(pkgName: String, sessionId: Int) {
        emitToFlow(pkgName, ExtensionIntallInfo(InstallStep.Installing, null))
        downloadInstallerMap[pkgName] = sessionId
    }

    suspend fun setPending(pkgName: String) {
        _downloadsSharedFlow.emit(pkgName to ExtensionIntallInfo(InstallStep.Pending, null))
    }

    fun cancelInstallation(sessionId: Int) {
        val downloadId = downloadInstallerMap.entries.find { it.value == sessionId }?.key ?: return
        setInstallationResult(downloadId, false)
        try {
            context.packageManager.packageInstaller.abandonSession(sessionId)
        } catch (_: Exception) { }
    }

    fun cleanUpInstallation(pkgName: String) {
        val sessionId = downloadInstallerMap[pkgName] ?: return
        downloadInstallerMap.remove(pkgName)
        try {
            context.packageManager.packageInstaller.abandonSession(sessionId)
        } catch (_: Exception) { }
    }

    /**
     * Sets the result of the installation of an extension.
     *
     * @param downloadId The id of the download.
     * @param result Whether the extension was installed or not.
     */
    fun setInstallationResult(pkgName: String, result: Boolean) {
        if (result) {
            deleteDownload(pkgName)
        }
        val step = if (result) InstallStep.Installed else InstallStep.Error
        downloadInstallerMap.remove(pkgName)
        emitToFlow(pkgName, ExtensionIntallInfo(step, null))
    }

    /**
     * Deletes the download for the given package name.
     *
     * @param pkgName The package name of the download to delete.
     */
    private fun deleteDownload(pkgName: String) {
        activeDownloads.remove(pkgName)
        downloadedFiles.remove(pkgName)?.delete()
        ExtensionInstallerJob.removeActiveInstall(pkgName)
    }

    companion object {
        const val APK_MIME = "application/vnd.android.package-archive"
        const val EXTRA_DOWNLOAD_ID = "ExtensionInstaller.extra.DOWNLOAD_ID"
    }
}

internal suspend fun OkHttpClient.downloadApk(url: String, file: File) {
    val request = Request.Builder().url(url).cacheControl(CacheControl.FORCE_NETWORK).build()
    newCall(request).awaitSuccess().use { response ->
        runInterruptible(Dispatchers.IO) {
            file.outputStream().use { response.body.byteStream().copyTo(it) }
        }
    }
}
