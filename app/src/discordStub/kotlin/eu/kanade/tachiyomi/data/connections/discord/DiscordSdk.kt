package eu.kanade.tachiyomi.data.connections.discord

import android.app.Activity

internal object DiscordSdk {
    const val AVAILABLE = false

    fun setEngineActivity(activity: Activity) = Unit

    fun authorize(oauthUrl: String, onResult: (error: String?, authCode: String?) -> Unit) {
        onResult("Discord SDK not included in this build", null)
    }
}
