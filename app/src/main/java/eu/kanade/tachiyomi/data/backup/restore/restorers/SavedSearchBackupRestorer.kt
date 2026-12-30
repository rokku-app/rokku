package eu.kanade.tachiyomi.data.backup.restore.restorers

import eu.kanade.tachiyomi.data.backup.models.BackupSavedSearch
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import yokai.domain.source.browse.filter.interactor.GetSavedSearch
import yokai.domain.source.browse.filter.interactor.InsertSavedSearch

class SavedSearchBackupRestorer(
    private val getSavedSearch: GetSavedSearch = Injekt.get(),
    private val insertSavedSearch: InsertSavedSearch = Injekt.get(),
) {
    suspend fun restoreSavedSearches(savedSearches: List<BackupSavedSearch>) {
        savedSearches.forEach {
            if (getSavedSearch.awaitBySourceIdAndName(it.source, it.name) != null) return@forEach
            insertSavedSearch.await(it.source, it.name, it.query, it.filterList.ifEmpty { null })
        }
    }
}
