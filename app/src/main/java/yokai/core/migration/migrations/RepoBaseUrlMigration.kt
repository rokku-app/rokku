package yokai.core.migration.migrations

import co.touchlab.kermit.Logger
import eu.kanade.tachiyomi.util.system.withIOContext
import yokai.core.migration.Migration
import yokai.core.migration.MigrationContext
import yokai.domain.extension.repo.ExtensionRepoRepository
import yokai.domain.extension.repo.interactor.CreateExtensionRepo

/**
 * Restoring a Mihon extension store backup before 1.9.0 saved the full index URL
 * (e.g. .../index.pb) as the repo base URL, so no extension list could be fetched from it.
 */
class RepoBaseUrlMigration : Migration {
    override val version: Float = 163f

    override suspend fun invoke(migrationContext: MigrationContext): Boolean = withIOContext {
        val repository: ExtensionRepoRepository = migrationContext.get() ?: return@withIOContext false

        repository.getAll().forEach { repo ->
            val baseUrl = CreateExtensionRepo.normalizeToBaseUrl(repo.baseUrl) ?: return@forEach
            if (baseUrl == repo.baseUrl) return@forEach
            try {
                if (repository.getRepository(baseUrl) != null) {
                    repository.deleteRepository(repo.baseUrl)
                } else {
                    repository.replaceRepository(repo.copy(baseUrl = baseUrl))
                }
            } catch (e: Exception) {
                Logger.e(e) { "Failed to fix extension repo URL ${repo.baseUrl}" }
            }
        }
        return@withIOContext true
    }
}
