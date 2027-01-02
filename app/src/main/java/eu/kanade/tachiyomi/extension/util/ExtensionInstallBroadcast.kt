package eu.kanade.tachiyomi.extension.util

import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageInstaller.SessionParams
import android.content.pm.PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import com.hippo.unifile.UniFile
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.notification.Notifications
import eu.kanade.tachiyomi.extension.ExtensionManager
import eu.kanade.tachiyomi.extension.util.ExtensionInstallBroadcast.Companion.EXTRA_SESSION_ID
import eu.kanade.tachiyomi.extension.util.ExtensionInstallBroadcast.Companion.PACKAGE_INSTALLED_ACTION
import eu.kanade.tachiyomi.extension.util.ExtensionInstallBroadcast.Companion.packageInstallStep
import eu.kanade.tachiyomi.util.system.DeviceUtil
import eu.kanade.tachiyomi.util.system.getParcelableCompat
import eu.kanade.tachiyomi.util.system.notificationBuilder
import eu.kanade.tachiyomi.util.system.notificationManager
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import uy.kohesive.injekt.injectLazy
import yokai.i18n.MR
import yokai.util.lang.getString
import java.util.concurrent.ConcurrentHashMap
import android.R as AR

/**
 * Broadcast used to install extensions, that receives callbacks from package installer.
 */
class ExtensionInstallBroadcast : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        try {
            if (PACKAGE_INSTALLED_ACTION == intent.action) {
                packageInstallStep(context, intent)
                return
            }

            val downloadId = intent.extras!!.getLong(ExtensionInstaller.EXTRA_DOWNLOAD_ID)
            val packageInstaller = context.packageManager.packageInstaller
            val data = UniFile.fromUri(context, intent.data)!!.openInputStream()

            val params = SessionParams(
                SessionParams.MODE_FULL_INSTALL,
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                params.setRequireUserAction(USER_ACTION_NOT_REQUIRED)
            }
            val sessionId = packageInstaller.createSession(params)
            val session = packageInstaller.openSession(sessionId)
            session.openWrite("package", 0, -1).use { packageInSession ->
                data.copyTo(packageInSession)
            }

            val newIntent = Intent(context, ExtensionInstallBroadcast::class.java)
                .setAction(PACKAGE_INSTALLED_ACTION)
                .putExtra(ExtensionInstaller.EXTRA_DOWNLOAD_ID, downloadId)
                .putExtra(EXTRA_SESSION_ID, sessionId)

            val mutableFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.FLAG_MUTABLE
            } else {
                0
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                downloadId.hashCode(),
                newIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or mutableFlag,
            )
            val statusReceiver = pendingIntent.intentSender
            session.commit(statusReceiver)
            val extensionManager: ExtensionManager by injectLazy()
            extensionManager.setInstalling(downloadId, sessionId)
            data.close()
        } catch (error: Exception) {
            // Either install package can't be found (probably bots) or there's a security exception.
            // Nothing we can workaround.
            context.toast(error.message)
        }
    }

    companion object {
        const val INSTALL_REQUEST_CODE = 500
        const val EXTRA_SESSION_ID = "ExtensionInstaller.extra.SESSION_ID"
        const val PACKAGE_INSTALLED_ACTION =
            "eu.kanade.tachiyomi.SESSION_API_PACKAGE_INSTALLED"

        // Tracks downloadIds waiting on the tap-to-confirm notification below. If the user
        // never taps it (or never sees it), nothing else ever resolves the install, leaving
        // the extension stuck showing "Installing" indefinitely until it's uninstalled and
        // reinstalled. awaitConfirmationOrFail() clears this after a timeout as a safety net,
        // mirroring AppDownloadInstallJob's own confirm-dialog timeout fallback.
        private val awaitingConfirmation = ConcurrentHashMap.newKeySet<Long>()

        fun packageInstallStep(context: Context, intent: Intent) {
            val extras = intent.extras ?: return
            if (PACKAGE_INSTALLED_ACTION == intent.action) {
                val downloadId = extras.getLong(ExtensionInstaller.EXTRA_DOWNLOAD_ID)
                val extensionManager: ExtensionManager by injectLazy()
                when (val status = extras.getInt(PackageInstaller.EXTRA_STATUS)) {
                    PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                        val confirmIntent = extras.getParcelableCompat(Intent.EXTRA_INTENT, Intent::class.java)
                        if (context is Activity) {
                            context.startActivity(confirmIntent)
                        } else {
                            // Starting an activity from a background broadcast receiver can be
                            // silently blocked by the OS (Background Activity Launch
                            // restrictions), leaving the extension stuck "Installing" forever
                            // with the confirm dialog never shown. Show a notification the user
                            // can tap instead, which always runs in a foreground/user-initiated
                            // context.
                            showInstallConfirmNotification(context, confirmIntent, downloadId)
                            awaitConfirmationOrFail(context, downloadId)
                        }
                    }

                    PackageInstaller.STATUS_SUCCESS -> {
                        awaitingConfirmation -= downloadId
                        extensionManager.setInstallationResult(downloadId, true)
                    }

                    PackageInstaller.STATUS_FAILURE,
                    PackageInstaller.STATUS_FAILURE_ABORTED,
                    PackageInstaller.STATUS_FAILURE_BLOCKED,
                    PackageInstaller.STATUS_FAILURE_CONFLICT,
                    PackageInstaller.STATUS_FAILURE_INCOMPATIBLE,
                    PackageInstaller.STATUS_FAILURE_INVALID,
                    PackageInstaller.STATUS_FAILURE_STORAGE,
                    -> {
                        awaitingConfirmation -= downloadId
                        extensionManager.setInstallationResult(downloadId, false)
                        if (status != PackageInstaller.STATUS_FAILURE_ABORTED) {
                            if (DeviceUtil.isMiui) {
                                context.toast(MR.strings.extensions_miui_warning, Toast.LENGTH_LONG)
                            } else {
                                context.toast(MR.strings.could_not_install_extension)
                            }
                        }
                    }

                    else -> {
                        awaitingConfirmation -= downloadId
                        extensionManager.setInstallationResult(downloadId, false)
                    }
                }
            }
        }

        private fun awaitConfirmationOrFail(context: Context, downloadId: Long) {
            awaitingConfirmation += downloadId
            val appContext = context.applicationContext
            @Suppress("OPT_IN_USAGE")
            GlobalScope.launch(Dispatchers.Main) {
                delay(20_000)
                if (awaitingConfirmation.remove(downloadId)) {
                    val extensionManager: ExtensionManager by injectLazy()
                    extensionManager.setInstallationResult(downloadId, false)
                    appContext.toast(MR.strings.could_not_install_extension)
                }
            }
        }

        private fun showInstallConfirmNotification(context: Context, confirmIntent: Intent?, downloadId: Long) {
            confirmIntent ?: return
            val pendingIntent = PendingIntent.getActivity(
                context,
                downloadId.hashCode(),
                confirmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            with(
                context.notificationBuilder(Notifications.CHANNEL_EXT_PROGRESS) {
                    setContentTitle(context.getString(MR.strings.install))
                    setSmallIcon(AR.drawable.stat_sys_download_done)
                    setAutoCancel(true)
                    setOngoing(false)
                    setContentIntent(pendingIntent)
                    addAction(R.drawable.ic_system_update_24dp, context.getString(MR.strings.install), pendingIntent)
                },
            ) {
                context.notificationManager.notify(Notifications.ID_EXTENSION_INSTALL_CONFIRM, build())
            }
        }
    }
}

/**
 * Activity used to install extensions, that receives callbacks from package installer.
 * Used when we need to prompt the user to install multiple apps
 */
class ExtensionInstallActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            if (PACKAGE_INSTALLED_ACTION == intent.action) {
                packageInstallStep(this, intent)
                finish()
                return
            }

            val downloadId = intent.extras!!.getLong(ExtensionInstaller.EXTRA_DOWNLOAD_ID)
            val packageInstaller = packageManager.packageInstaller
            val data = UniFile.fromUri(this, intent.data)!!.openInputStream()

            val params = SessionParams(
                SessionParams.MODE_FULL_INSTALL,
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                params.setRequireUserAction(USER_ACTION_NOT_REQUIRED)
            }
            val sessionId = packageInstaller.createSession(params)
            val session = packageInstaller.openSession(sessionId)
            session.openWrite("package", 0, -1).use { packageInSession ->
                data.copyTo(packageInSession)
            }

            val newIntent = Intent(this, ExtensionInstallActivity::class.java)
                .setAction(PACKAGE_INSTALLED_ACTION)
                .putExtra(ExtensionInstaller.EXTRA_DOWNLOAD_ID, downloadId)
                .putExtra(EXTRA_SESSION_ID, sessionId)
            val mutableFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.FLAG_MUTABLE
            } else {
                0
            }
            val pendingIntent = PendingIntent.getActivity(
                this,
                downloadId.hashCode(),
                newIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or mutableFlag,
            )
            val statusReceiver = pendingIntent.intentSender
            session.commit(statusReceiver)
            val extensionManager: ExtensionManager by injectLazy()
            extensionManager.setInstalling(downloadId, sessionId)
            data.close()
        } catch (error: Exception) {
            // Either install package can't be found (probably bots) or there's a security exception.
            // Nothing we can workaround.
            toast(error.message)
            val extensionManager: ExtensionManager by injectLazy()
            extensionManager.setInstallationResult(intent.getLongExtra(ExtensionInstaller.EXTRA_DOWNLOAD_ID, 0), false)
        }
        finish()
    }
}
