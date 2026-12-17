package yokai.domain.extension.repo.interactor

import co.touchlab.kermit.Logger
import eu.kanade.tachiyomi.network.NetworkHelper
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import yokai.domain.extension.repo.ExtensionRepoRepository
import yokai.domain.extension.repo.exception.SaveExtensionRepoException
import yokai.domain.extension.repo.model.ExtensionRepo
import yokai.domain.extension.repo.service.ExtensionRepoService

class UpdateExtensionRepo(
    private val extensionRepoRepository: ExtensionRepoRepository,
    networkService: NetworkHelper,
) {
    private val extensionRepoService by lazy { ExtensionRepoService(networkService.client) }

    suspend fun awaitAll() = coroutineScope {
        extensionRepoRepository.getAll()
            .map { async { await(it) } }
            .awaitAll()
    }

    /** Returns the refreshed repo, or null when it couldn't be fetched or its signing key changed. */
    suspend fun await(repo: ExtensionRepo): ExtensionRepo? {
        val newRepo = extensionRepoService.refresh(repo) ?: return null
        if (
            !repo.signingKeyFingerprint.startsWith("NOFINGERPRINT") &&
            repo.signingKeyFingerprint != newRepo.signingKeyFingerprint
        ) {
            return null
        }
        return try {
            // An update, not an upsert, so a repo removed while its index was loading stays removed
            extensionRepoRepository.updateRepository(newRepo)
            newRepo
        } catch (e: SaveExtensionRepoException) {
            Logger.w(e) { "Failed to save extension repo ${repo.baseUrl}" }
            null
        }
    }
}
