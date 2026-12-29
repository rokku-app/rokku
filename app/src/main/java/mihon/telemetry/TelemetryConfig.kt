package mihon.telemetry

import android.content.Context
import co.touchlab.kermit.Logger
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.crashlytics.FirebaseCrashlytics

object TelemetryConfig {
    private var crashlytics: FirebaseCrashlytics? = null

    fun init(context: Context, crashReportEnabled: Boolean) {
        try {
            // To stop forks/test builds from polluting our data. Both switches persist, so they are
            // also turned off explicitly for installs that had them on before.
            val isProductionApp = context.isRokkuProductionApp()
            FirebaseAnalytics.getInstance(context).setAnalyticsCollectionEnabled(isProductionApp)
            val instance = FirebaseCrashlytics.getInstance()
            instance.isCrashlyticsCollectionEnabled = isProductionApp && crashReportEnabled
            crashlytics = instance.takeIf { isProductionApp }
        } catch (e: Exception) {
            Logger.w(e) { "Failed to initialize Firebase" }
        }
    }

    fun setCrashlyticsEnabled(enabled: Boolean) {
        crashlytics?.isCrashlyticsCollectionEnabled = enabled
    }

    private fun Context.isRokkuProductionApp(): Boolean {
        if (packageName !in ROKKU_PACKAGES) return false

        return packageManager.getPackageInfo(packageName, SignatureFlags)
            .getCertificateFingerprints()
            .any { it == ROKKU_CERTIFICATE_FINGERPRINT }
    }
}

private val ROKKU_PACKAGES = hashSetOf("app.rokku", "app.rokku.nightly")
private const val ROKKU_CERTIFICATE_FINGERPRINT =
    "38:2B:BA:34:8B:B5:DA:85:C3:78:38:79:57:60:65:45:7F:91:8F:20:87:5A:A6:43:1F:E9:24:7C:3B:48:03:C8"
