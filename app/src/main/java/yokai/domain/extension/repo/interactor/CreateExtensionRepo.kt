package yokai.domain.extension.repo.interactor

import co.touchlab.kermit.Logger
import eu.kanade.tachiyomi.network.NetworkHelper
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import yokai.domain.extension.repo.ExtensionRepoRepository
import yokai.domain.extension.repo.exception.SaveExtensionRepoException
import yokai.domain.extension.repo.model.ExtensionRepo
import yokai.domain.extension.repo.service.ExtensionRepoService

class CreateExtensionRepo(
    private val extensionRepoRepository: ExtensionRepoRepository,
    serviceProvider: () -> ExtensionRepoService = { ExtensionRepoService(Injekt.get<NetworkHelper>().client) },
) {
    private val extensionRepoService by lazy(serviceProvider)

    suspend fun await(repoUrl: String): Result {
        val baseUrl = normalizeToBaseUrl(repoUrl) ?: return Result.InvalidUrl
        return extensionRepoService.resolve(baseUrl, normalizeIndexUrl(repoUrl))?.let { insert(it) }
            ?: Result.InvalidUrl
    }

    suspend fun awaitEdit(oldBaseUrl: String, newUrl: String): Result {
        val baseUrl = normalizeToBaseUrl(newUrl) ?: return Result.InvalidUrl
        val repo = extensionRepoService.resolve(baseUrl, normalizeIndexUrl(newUrl)) ?: return Result.InvalidUrl
        if (baseUrl == oldBaseUrl) {
            // Another index file of the same repo: inserting would hit the primary key
            return try {
                extensionRepoRepository.updateRepository(repo)
                Result.Success
            } catch (e: SaveExtensionRepoException) {
                // The only other unique column is the signing key: that store is already added as another repo
                Result.RepoAlreadyExists
            }
        }
        return when (val result = insert(repo)) {
            is Result.Success -> {
                extensionRepoRepository.deleteRepository(oldBaseUrl)
                result
            }

            // Same signing key as the repo being edited: it is the same store at a new address
            is Result.DuplicateFingerprint if result.oldRepo.baseUrl == oldBaseUrl -> {
                extensionRepoRepository.replaceRepository(repo)
                Result.Success
            }

            else -> result
        }
    }

    private suspend fun insert(repo: ExtensionRepo): Result {
        return try {
            extensionRepoRepository.insertRepository(repo)
            Result.Success
        } catch (e: SaveExtensionRepoException) {
            return handleInsertionError(repo, e)
        }
    }

    /**
     * Error Handler for insert when there are trying to create new repositories
     *
     * SaveExtensionRepoException doesn't provide constraint info in exceptions.
     * First check if the conflict was on primary key. if so return RepoAlreadyExists
     * Then check if the conflict was on fingerprint. if so Return DuplicateFingerprint
     * If neither are found, there was some other Error, and return Result.Error - only
     * that last, genuinely unexplained case is reported to Crashlytics; a plain "repo
     * already added" or matching-fingerprint conflict is expected user input.
     *
     * @param repo Extension Repo holder for passing to DB/Error Dialog
     */
    @Suppress("ReturnCount")
    private suspend fun handleInsertionError(repo: ExtensionRepo, cause: SaveExtensionRepoException): Result {
        val repoExists = extensionRepoRepository.getRepository(repo.baseUrl)
        if (repoExists != null) {
            return Result.RepoAlreadyExists
        }
        val matchingFingerprintRepo =
            extensionRepoRepository.getRepositoryBySigningKeyFingerprint(repo.signingKeyFingerprint)
        if (matchingFingerprintRepo != null) {
            return Result.DuplicateFingerprint(matchingFingerprintRepo, repo)
        }
        Logger.e(cause) { "Failed to add extension repository ${repo.baseUrl}" }
        return Result.Error
    }

    sealed interface Result {
        data class DuplicateFingerprint(val oldRepo: ExtensionRepo, val newRepo: ExtensionRepo) : Result
        data object InvalidUrl : Result
        data object RepoAlreadyExists : Result
        data object Success : Result
        data object Error : Result
    }

    companion object {
        private val SCHEME_AND_HOST_REGEX = Regex("""^[A-Za-z][A-Za-z0-9+.-]*://[^/]*""")

        private val GITHUB_RAW_REGEX =
            Regex("""^https://github\.com/([^/]+)/([^/]+)/raw/([^/]+)/(.*)$""")

        /**
         * Accepts Keiyoushi/Mihon repo URLs in any of these forms and returns the repo base URL:
         * - `.../index.pb` (current Keiyoushi official URL)
         * - `.../index.min.json` (legacy)
         * - `.../repo.json`
         * - bare base URL (e.g. `https://raw.githubusercontent.com/keiyoushi/extensions/repo`)
         */
        fun normalizeToBaseUrl(repoUrl: String): String? {
            val trimmed = normalizeIndexUrl(repoUrl) ?: return null

            val base = when {
                trimmed.endsWith("/index.min.json") -> trimmed.removeSuffix("/index.min.json")
                trimmed.endsWith("/index.json") -> trimmed.removeSuffix("/index.json")
                trimmed.endsWith("/index.pb") -> trimmed.removeSuffix("/index.pb")
                trimmed.endsWith("/repo.json") -> trimmed.removeSuffix("/repo.json")
                else -> trimmed
            }.trimEnd('/')

            // Require at least https://host/path
            return base.takeIf { url -> url.count { c -> c == '/' } >= 3 }
        }

        fun normalizeIndexUrl(repoUrl: String): String? {
            return repoUrl.trim()
                .substringBefore('?')
                .substringBefore('#')
                .lowercaseSchemeAndHost()
                .toRawGithubusercontentIfNeeded()
                .trimEnd('/')
                .takeIf { it.startsWith("https://") }
        }

        // Phone keyboards capitalize the start of typed URLs; scheme and host are case-insensitive, paths are not
        private fun String.lowercaseSchemeAndHost(): String {
            val match = SCHEME_AND_HOST_REGEX.find(this) ?: return this
            return match.value.lowercase() + substring(match.range.last + 1)
        }

        /**
         * `https://github.com/{owner}/{repo}/raw/{ref}/{path}`
         * → `https://raw.githubusercontent.com/{owner}/{repo}/{ref}/{path}`
         */
        private fun String.toRawGithubusercontentIfNeeded(): String {
            val match = GITHUB_RAW_REGEX.matchEntire(this) ?: return this
            val (owner, repo, ref, path) = match.destructured
            return "https://raw.githubusercontent.com/$owner/$repo/$ref/$path"
        }
    }
}
