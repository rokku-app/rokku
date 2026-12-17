package yokai.domain.extension.repo.model

data class ExtensionRepo(
    val baseUrl: String,
    val name: String,
    val shortName: String?,
    val website: String,
    val signingKeyFingerprint: String,
    val indexUrl: String? = null,
    val contactDiscord: String? = null,
    val isLegacy: Boolean = false,
    val extensionListUrl: String? = null,
    val iconUrl: String? = null,
)
