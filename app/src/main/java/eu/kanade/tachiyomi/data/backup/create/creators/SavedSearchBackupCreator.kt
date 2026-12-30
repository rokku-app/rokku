package eu.kanade.tachiyomi.data.backup.create.creators

import eu.kanade.tachiyomi.data.backup.models.BackupSavedSearch
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import yokai.domain.source.browse.filter.interactor.GetSavedSearch

class SavedSearchBackupCreator(
    private val getSavedSearch: GetSavedSearch = Injekt.get(),
) {
    suspend operator fun invoke(): List<BackupSavedSearch> {
        return getSavedSearch.awaitAll().map {
            BackupSavedSearch(
                name = it.name,
                query = it.query.orEmpty(),
                filterList = it.filtersJson.orEmpty(),
                source = it.sourceId,
            )
        }
    }
}
