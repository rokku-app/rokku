package eu.kanade.tachiyomi.data.connections.discord

import android.app.Activity
import com.discord.socialsdk.AuthenticationClientCallback
import com.discord.socialsdk.DiscordSocialSdkInit
import com.discord.socialsdk.NativeCalls

internal object DiscordSdk {
    const val AVAILABLE = true

    fun setEngineActivity(activity: Activity) = DiscordSocialSdkInit.setEngineActivity(activity)

    fun authorize(oauthUrl: String, onResult: (error: String?, authCode: String?) -> Unit) {
        NativeCalls.authorize(
            oauthUrl,
            object : AuthenticationClientCallback(0) {
                override fun onAuthorizationComplete(error: String?, authCode: String?, state: String?) {
                    onResult(error, authCode)
                }
            },
        )
    }
}
