package eu.kanade.tachiyomi.data.backup.restore.restorers

import android.content.Context
import eu.kanade.tachiyomi.core.preference.AndroidPreferenceStore
import eu.kanade.tachiyomi.core.preference.PreferenceStore
import eu.kanade.tachiyomi.core.preference.getEnum
import eu.kanade.tachiyomi.data.backup.create.BackupCreatorJob
import eu.kanade.tachiyomi.data.backup.models.BackupPreference
import eu.kanade.tachiyomi.data.backup.models.BackupSourcePreferences
import eu.kanade.tachiyomi.data.backup.models.BooleanPreferenceValue
import eu.kanade.tachiyomi.data.backup.models.FloatPreferenceValue
import eu.kanade.tachiyomi.data.backup.models.IntPreferenceValue
import eu.kanade.tachiyomi.data.backup.models.LongPreferenceValue
import eu.kanade.tachiyomi.data.backup.models.StringPreferenceValue
import eu.kanade.tachiyomi.data.backup.models.StringSetPreferenceValue
import eu.kanade.tachiyomi.data.library.LibraryUpdateJob
import eu.kanade.tachiyomi.data.preference.PreferenceKeys
import eu.kanade.tachiyomi.extension.ExtensionUpdateJob
import eu.kanade.tachiyomi.source.sourcePreferences
import eu.kanade.tachiyomi.ui.library.LibrarySort
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import yokai.core.migration.migrations.convertLegacyNsfwPreference
import yokai.domain.base.BasePreferences
import yokai.domain.connections.service.ConnectionsPreferences
import yokai.domain.recents.RecentsPreferences
import yokai.domain.ui.settings.ReaderPreferences

class PreferenceBackupRestorer(
    private val context: Context,
    private val preferenceStore: PreferenceStore = Injekt.get(),
) {
    fun restoreAppPreferences(
        preferences: List<BackupPreference>,
        categoryIds: Map<Int, Int>,
        onComplete: () -> Unit,
    ) {
        restorePreferences(preferences, preferenceStore, categoryIds)
        convertLegacyNsfwPreference(preferenceStore)

        ExtensionUpdateJob.setupTask(context)
        LibraryUpdateJob.setupTask(context)
        BackupCreatorJob.setupTask(context)

        onComplete()
    }

    fun restoreSourcePreferences(preferences: List<BackupSourcePreferences>, onComplete: () -> Unit) {
        preferences.forEach {
            val sourcePrefs = AndroidPreferenceStore(context, sourcePreferences(it.sourceKey))
            restorePreferences(it.prefs, sourcePrefs)
        }
    }

    private fun restorePreferences(
        toRestore: List<BackupPreference>,
        preferenceStore: PreferenceStore,
        categoryIds: Map<Int, Int>? = null,
    ) {
        val prefs = preferenceStore.getAll()
        toRestore.forEach { (key, value) ->
            // j2k fork differences
            if (key == "library_sorting_mode" && value is StringPreferenceValue &&
                prefs[key] is Int?
            ) {
                val intValue = LibrarySort.deserialize(value.value)
                preferenceStore.getInt(key).set(intValue.mainValue)
                return@forEach
            }
            // end j2k fork differences

            // << Yokai-J2K compat
            if (key == "extension_installer" && value is IntPreferenceValue) {
                val enum = BasePreferences.ExtensionInstaller.migrate(value.value)
                preferenceStore.getEnum(key, enum).set(enum)
                return@forEach
            }

            if (key == PreferenceKeys.pagerCutoutBehavior && value is IntPreferenceValue) {
                val enum = ReaderPreferences.CutoutBehaviour.migrate(value.value)
                preferenceStore.getEnum(key, enum).set(enum)
                return@forEach
            }

            if (key == "landscape_cutout_behavior" && value is IntPreferenceValue) {
                val enum = ReaderPreferences.LandscapeCutoutBehaviour.migrate(value.value)
                preferenceStore.getEnum(key, enum).set(enum)
                return@forEach
            }
            // >> Yokai-J2K compat

            when (value) {
                is IntPreferenceValue -> {
                    if (prefs[key] is Int?) {
                        val restored = if (categoryIds != null && key == PreferenceKeys.defaultCategory) {
                            categoryIds.localCategoryId(value.value)
                        } else {
                            value.value
                        }
                        restored?.let { preferenceStore.getInt(key).set(it) }
                    }
                }

                is LongPreferenceValue -> {
                    if (prefs[key] is Long?) {
                        preferenceStore.getLong(key).set(value.value)
                    }
                }

                is FloatPreferenceValue -> {
                    if (prefs[key] is Float?) {
                        preferenceStore.getFloat(key).set(value.value)
                    }
                }

                is StringPreferenceValue -> {
                    if (prefs[key] is String?) {
                        preferenceStore.getString(key).set(value.value)
                    }
                }

                is BooleanPreferenceValue -> {
                    if (prefs[key] is Boolean?) {
                        preferenceStore.getBoolean(key).set(value.value)
                    }
                }

                is StringSetPreferenceValue -> {
                    if (prefs[key] is Set<*>?) {
                        val restored = if (categoryIds != null && key in categorySetKeys) {
                            categoryIds.localCategoryIds(value.value)
                        } else {
                            value.value
                        }
                        restored?.let { preferenceStore.getStringSet(key).set(it) }
                    }
                }
            }
        }
    }
}

private val categorySetKeys = setOf(
    PreferenceKeys.libraryUpdateCategories,
    PreferenceKeys.libraryUpdateCategoriesExclude,
    PreferenceKeys.downloadNewCategories,
    PreferenceKeys.downloadNewCategoriesExclude,
    PreferenceKeys.removeExcludeCategories,
    PreferenceKeys.collapsedCategories,
    RecentsPreferences.FILTER_UPDATES_CATEGORIES,
    ConnectionsPreferences.DISCORD_INCOGNITO_CATEGORIES,
)

// Zero and below are the default category and the other fixed choices, the same everywhere
internal fun Map<Int, Int>.localCategoryId(id: Int): Int? = if (id <= 0) id else get(id)

/** Returns null when none of the categories is known here, to keep what is already set. */
internal fun Map<Int, Int>.localCategoryIds(ids: Set<String>): Set<String>? {
    val local = ids.mapNotNull { id -> id.toIntOrNull()?.let(::localCategoryId)?.toString() }.toSet()
    return local.takeIf { it.isNotEmpty() || ids.isEmpty() }
}
