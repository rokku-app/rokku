package eu.kanade.tachiyomi.data.backup.models

import kotlinx.serialization.Serializable
import kotlinx.serialization.protobuf.ProtoNumber
import yokai.domain.extension.repo.interactor.CreateExtensionRepo
import yokai.domain.extension.repo.model.ExtensionRepo

/**
 * Same field numbers as Mihon's BackupExtensionStore, so backups restore in both apps. Field 1 is the
 * store's index URL, as Mihon reads it; Rokku derives its repo base URL from it.
 */
@Serializable
data class BackupExtensionRepo(
    @ProtoNumber(1) var baseUrl: String,
    @ProtoNumber(2) var name: String,
    @ProtoNumber(3) var shortName: String? = null,
    @ProtoNumber(4) var website: String,
    @ProtoNumber(5) var signingKeyFingerprint: String,
    @ProtoNumber(6) var contactDiscord: String? = null,
    @ProtoNumber(7) var isLegacy: Boolean? = null,
    @ProtoNumber(8) var extensionListUrl: String? = null,
    @ProtoNumber(9) var iconUrl: String? = null,
) {
    fun getExtensionRepo(): ExtensionRepo {
        val repoBaseUrl = CreateExtensionRepo.normalizeToBaseUrl(baseUrl) ?: baseUrl.removeSuffix("/repo.json")
        val indexUrl = baseUrl.takeIf { it != repoBaseUrl }
        return ExtensionRepo(
            baseUrl = repoBaseUrl,
            name = name,
            shortName = shortName,
            website = website,
            signingKeyFingerprint = signingKeyFingerprint,
            indexUrl = indexUrl,
            contactDiscord = contactDiscord,
            // Mihon treats a store without the flag as legacy; older Rokku backups only wrote .../repo.json
            isLegacy = isLegacy ?: (indexUrl == null || indexUrl.endsWith("/repo.json")),
            extensionListUrl = extensionListUrl,
            iconUrl = iconUrl,
        )
    }

    companion object {
        fun copyFrom(repo: ExtensionRepo): BackupExtensionRepo {
            return BackupExtensionRepo(
                // Not resolved yet: Mihon reads a repo.json URL as a legacy store
                baseUrl = repo.indexUrl ?: "${repo.baseUrl}/repo.json",
                name = repo.name,
                shortName = repo.shortName,
                website = repo.website,
                signingKeyFingerprint = repo.signingKeyFingerprint,
                contactDiscord = repo.contactDiscord,
                isLegacy = repo.indexUrl?.let { repo.isLegacy },
                extensionListUrl = repo.extensionListUrl,
                iconUrl = repo.iconUrl,
            )
        }
    }
}
