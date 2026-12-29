package yokai.presentation.extension.details

import androidx.compose.runtime.Immutable
import cafe.adriel.voyager.core.model.StateScreenModel
import cafe.adriel.voyager.core.model.screenModelScope
import co.touchlab.kermit.Logger
import eu.kanade.tachiyomi.extension.ExtensionManager
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.source.online.HttpSource
import eu.kanade.tachiyomi.util.system.launchIO
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import okhttp3.HttpUrl.Companion.toHttpUrl
import uy.kohesive.injekt.injectLazy
import yokai.domain.extension.repo.interactor.GetExtensionRepo

class ExtensionDetailsScreenModel(private val pkgName: String) :
    StateScreenModel<ExtensionDetailsScreenModel.State>(State()) {

    private val extensionManager: ExtensionManager by injectLazy()
    private val getExtensionRepo: GetExtensionRepo by injectLazy()
    private val network: NetworkHelper by injectLazy()

    val extension = extensionManager.installedExtensionsFlow.value.find { it.pkgName == pkgName }

    val repoPageUrl = extension?.repoUrl?.let { url ->
        RAW_GITHUB_URL.find(url)?.let {
            val (user, repo) = it.destructured
            "https://github.com/$user/$repo"
        } ?: url
    }

    init {
        extensionManager.installedExtensionsFlow
            .drop(1)
            .onEach { mutableState.update { it.copy(isOutdated = true) } }
            .launchIn(screenModelScope)
        loadRepo()
    }

    private fun loadRepo() {
        val repoUrl = extension?.repoUrl ?: return
        screenModelScope.launchIO {
            val repo = getExtensionRepo.getAll().find { it.baseUrl == repoUrl } ?: return@launchIO
            mutableState.update { it.copy(repoName = repo.name) }
        }
    }

    fun uninstallExtension() {
        extensionManager.uninstallExtension(pkgName)
    }

    fun clearCookies() {
        val urls = extension?.sources.orEmpty()
            .filterIsInstance<HttpSource>()
            .map { it.baseUrl }
            .distinct()
        val cleared = urls.sumOf { network.cookieJar.remove(it.toHttpUrl()) }
        Logger.d { "Cleared $cleared cookies for: ${urls.joinToString()}" }
    }

    @Immutable
    data class State(
        val repoName: String? = null,
        /** The installed extensions changed, so [extension] can no longer be trusted. */
        val isOutdated: Boolean = false,
    )

    private companion object {
        val RAW_GITHUB_URL = """https://raw.githubusercontent.com/(.+?)/(.+?)/.+""".toRegex()
    }
}
