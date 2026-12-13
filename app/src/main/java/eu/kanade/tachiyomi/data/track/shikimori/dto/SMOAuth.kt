package eu.kanade.tachiyomi.data.track.shikimori.dto

import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class SMOAuth(
    @SerialName("access_token")
    val accessToken: String,
    @SerialName("token_type")
    val tokenType: String,
    // Shikimori stopped sending created_at; encode the fallback so stored tokens keep it.
    @SerialName("created_at")
    @EncodeDefault
    val createdAt: Long = System.currentTimeMillis() / 1000,
    @SerialName("expires_in")
    val expiresIn: Long,
    @SerialName("refresh_token")
    val refreshToken: String?,
) {

    // Access token lives 1 day
    fun isExpired() = (System.currentTimeMillis() / 1000) > (createdAt + expiresIn - 3600)
}
