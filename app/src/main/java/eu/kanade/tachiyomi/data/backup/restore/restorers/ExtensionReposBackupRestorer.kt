package eu.kanade.tachiyomi.data.backup.restore.restorers

import eu.kanade.tachiyomi.data.backup.models.BackupExtensionRepo
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import yokai.domain.extension.repo.ExtensionRepoRepository
import yokai.domain.extension.repo.interactor.CreateExtensionRepo

class ExtensionReposBackupRestorer(
    private val extensionRepoRepository: ExtensionRepoRepository = Injekt.get(),
) {
    suspend fun restoreExtensionRepos(backupExtensionRepos: List<BackupExtensionRepo>) {
        backupExtensionRepos.forEach {
            // upsertRepository() only resolves conflicts on base_url (its primary key), but
            // signing_key_fingerprint is unique too, so restoring a repo whose fingerprint
            // already exists under a different base_url throws SQLiteConstraintException.
            // replaceRepository() resolves conflicts on the fingerprint instead, which is what
            // we want here: the fingerprint is the repo's trust anchor, and a backup should win
            // over whatever base_url a same-fingerprint repo is currently registered under.
            // Mihon's extension store backups reuse this field number but store the full index URL
            // (e.g. .../index.pb) where Rokku keeps the repo base URL
            val repo = it.getExtensionRepo()
            val baseUrl = CreateExtensionRepo.normalizeToBaseUrl(repo.baseUrl) ?: repo.baseUrl.removeSuffix("/repo.json")
            extensionRepoRepository.replaceRepository(repo.copy(baseUrl = baseUrl))
        }
    }
}
