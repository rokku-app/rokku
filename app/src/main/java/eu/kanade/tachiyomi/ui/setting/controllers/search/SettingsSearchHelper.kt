package eu.kanade.tachiyomi.ui.setting.controllers.search

import android.annotation.SuppressLint
import android.content.Context
import androidx.preference.Preference
import androidx.preference.PreferenceGroup
import androidx.preference.PreferenceManager
import eu.kanade.tachiyomi.ui.setting.controllers.legacy.SettingsAdvancedLegacyController
import yokai.presentation.settings.screen.SearchResultItem
import yokai.presentation.settings.screen.getLocalizedBreadcrumb

/** Search items of the settings screens that are still View based. */
object SettingsSearchHelper {

    @SuppressLint("RestrictedApi")
    fun getAdvancedSettings(context: Context): List<SearchResultItem> {
        val screen = SettingsAdvancedLegacyController()
            .setupPreferenceScreen(PreferenceManager(context).createPreferenceScreen(context))
        return screen.preferences().flatMap { getSearchItems(context, it, "${screen.title}") }
    }

    private fun getSearchItems(context: Context, pref: Preference, breadcrumbs: String): List<SearchResultItem> {
        if (pref is PreferenceGroup) {
            val path = getLocalizedBreadcrumb(breadcrumbs, "${pref.title}", context.resources)
            return pref.preferences().flatMap { getSearchItems(context, it, path) }
        }
        val title = pref.title?.toString()
        if (title == null || !pref.isVisible) return emptyList()
        // ListPreferences occasionally run into ArrayIndexOutOfBoundsException issues
        val summary = try {
            pref.summary?.toString().orEmpty()
        } catch (e: Throwable) {
            ""
        }
        return listOf(
            SearchResultItem(
                title = title,
                summary = summary,
                breadcrumbs = breadcrumbs,
                createController = { SettingsAdvancedLegacyController().apply { preferenceKey = pref.key } },
            ),
        )
    }

    private fun PreferenceGroup.preferences(): List<Preference> = List(preferenceCount) { getPreference(it) }
}
