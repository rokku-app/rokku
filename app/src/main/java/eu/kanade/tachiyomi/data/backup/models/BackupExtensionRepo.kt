package eu.kanade.tachiyomi.data.backup.models

import kotlinx.serialization.Serializable
import kotlinx.serialization.protobuf.ProtoNumber
import yokai.domain.extension.repo.model.ExtensionRepo

@Serializable
data class BackupExtensionRepo(
    @ProtoNumber(1) var baseUrl: String,
    @ProtoNumber(2) var name: String,
    @ProtoNumber(3) var shortName: String? = null,
    @ProtoNumber(4) var website: String,
    @ProtoNumber(5) var signingKeyFingerprint: String,
) {
    fun getExtensionRepo(): ExtensionRepo {
        return ExtensionRepo(
            baseUrl = baseUrl,
            name = name,
            shortName = shortName,
            website = website,
            signingKeyFingerprint = signingKeyFingerprint,
        )
    }

    companion object {
        fun copyFrom(repo: ExtensionRepo): BackupExtensionRepo {
            return BackupExtensionRepo(
                // Mihon reads this field as the store's index URL; a repo.json URL is what it
                // expects for a legacy repo, and Rokku's restore strips it back to the base URL
                baseUrl = "${repo.baseUrl}/repo.json",
                name = repo.name,
                shortName = repo.shortName,
                website = repo.website,
                signingKeyFingerprint = repo.signingKeyFingerprint,
            )
        }
    }
}
