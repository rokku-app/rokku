package yokai.presentation.extension.details

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.util.TypedValue
import android.view.ContextThemeWrapper
import android.view.View
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.preference.DialogPreference
import androidx.preference.EditTextPreference
import androidx.preference.ListPreference
import androidx.preference.MultiSelectListPreference
import androidx.preference.Preference
import androidx.preference.PreferenceGroupAdapter
import androidx.preference.PreferenceManager
import androidx.preference.PreferenceScreen
import androidx.preference.SwitchPreferenceCompat
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.snackbar.Snackbar
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.core.preference.minusAssign
import eu.kanade.tachiyomi.core.preference.plusAssign
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.data.preference.SharedPreferencesDataStore
import eu.kanade.tachiyomi.extension.model.Extension
import eu.kanade.tachiyomi.source.ConfigurableSource
import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.source.preferenceKey
import eu.kanade.tachiyomi.source.sourcePreferences
import eu.kanade.tachiyomi.ui.setting.DSL
import eu.kanade.tachiyomi.ui.setting.addThenInit
import eu.kanade.tachiyomi.ui.setting.defaultValue
import eu.kanade.tachiyomi.ui.setting.iconRes
import eu.kanade.tachiyomi.ui.setting.iconTint
import eu.kanade.tachiyomi.ui.setting.onChange
import eu.kanade.tachiyomi.ui.setting.switchPreference
import eu.kanade.tachiyomi.util.system.LocaleHelper
import eu.kanade.tachiyomi.util.system.getResourceColor
import eu.kanade.tachiyomi.util.view.setAction
import eu.kanade.tachiyomi.util.view.snack
import eu.kanade.tachiyomi.widget.TachiyomiTextInputEditText.Companion.setIncognito
import eu.kanade.tachiyomi.widget.preference.EditTextResetPreference
import eu.kanade.tachiyomi.widget.preference.ListMatPreference
import eu.kanade.tachiyomi.widget.preference.MultiListMatPreference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import uy.kohesive.injekt.injectLazy
import yokai.i18n.MR
import yokai.util.lang.getString

/**
 * The switches of an extension and the preferences its sources define.
 *
 * Extensions build theirs with the androidx preference classes and may subclass them, so the rows are the views
 * androidx creates instead of Compose widgets.
 */
@SuppressLint("RestrictedApi")
class ExtensionPreferences(
    private val activity: Activity,
    private val view: View,
    private val extension: Extension.Installed,
    private val scope: CoroutineScope,
) : PreferenceManager.OnDisplayPreferenceDialogListener {

    private val preferences: PreferencesHelper by injectLazy()

    val themedContext = getPreferenceThemeContext()
    private val manager = PreferenceManager(themedContext)
    val adapter = PreferenceGroupAdapter(createPreferenceScreen())

    var rows by mutableStateOf(createRows())
        private set

    init {
        adapter.registerAdapterDataObserver(
            object : RecyclerView.AdapterDataObserver() {
                override fun onChanged() = updateRows()
                override fun onItemRangeChanged(positionStart: Int, itemCount: Int) = updateRows()
                override fun onItemRangeInserted(positionStart: Int, itemCount: Int) = updateRows()
                override fun onItemRangeRemoved(positionStart: Int, itemCount: Int) = updateRows()
                override fun onItemRangeMoved(fromPosition: Int, toPosition: Int, itemCount: Int) = updateRows()
            },
        )
    }

    fun dispose() {
        manager.onDisplayPreferenceDialogListener = null
    }

    private fun updateRows() {
        rows = createRows()
    }

    private fun createRows() = List(adapter.itemCount) { position ->
        val preference = adapter.getItem(position)!!
        Row(
            id = adapter.getItemId(position),
            viewType = adapter.getItemViewType(position),
            preference = preference,
            hasDivider = adapter.getItem(position + 1) is SwitchPreferenceCompat,
        )
    }

    private fun createPreferenceScreen(): PreferenceScreen {
        manager.preferenceDataStore = SharedPreferencesDataStore(
            activity.getSharedPreferences("extension_${extension.pkgName}", Context.MODE_PRIVATE),
        )
        manager.onDisplayPreferenceDialogListener = this
        val screen = manager.createPreferenceScreen(themedContext)
        val incognitoPreference = addIncognitoPreference(screen)

        val multiSource = extension.sources.size > 1
        val isMultiLangSingleSource = multiSource && extension.sources.map { it.name }.distinct().size == 1
        val languages = preferences.enabledLanguages().get()

        for (source in extension.sources.sortedByDescending { it.isLangEnabled(languages) }) {
            addPreferencesForSource(screen, source, multiSource, isMultiLangSingleSource)
        }

        manager.setPreferences(screen)
        // PreferenceManager.setPreferences() re-dispatches each preference's initial value as it
        // attaches the whole screen, which stomps isChecked a second time even with addThenInit
        // below handling the first stomp at addPreference() - so the real value has to be set
        // after this call is the only way it survives.
        incognitoPreference.isChecked = extension.pkgName in preferences.incognitoExtensions().get()
        screen.setShouldUseGeneratedIds(true)
        return screen
    }

    /**
     * Adds a switch to pause reading history/tracking for every source in this extension,
     * mirroring the global incognito toggle but scoped to just this package.
     *
     * Its real `isChecked` value is set by the caller, after [PreferenceManager.setPreferences] -
     * both that call and this screen's [PreferenceManager] having a manager-level
     * [androidx.preference.PreferenceDataStore] (see [createPreferenceScreen]) independently trigger
     * androidx's `Preference.dispatchSetInitialValue()`, which reads through that store
     * regardless of `isPersistent` and resets `isChecked` to unchecked - even though the
     * underlying [PreferencesHelper.incognitoExtensions] value is unaffected. Setting it any
     * earlier (even via [addThenInit], which only survives the first of those two resets) gets
     * silently overwritten, leaving the switch visually stuck off no matter what it's set to.
     */
    private fun addIncognitoPreference(screen: PreferenceScreen): SwitchPreferenceCompat {
        val context = screen.context
        return screen.addThenInit(SwitchPreferenceCompat(context)) {
            key = "${extension.pkgName}_incognito"
            title = context.getString(MR.strings.incognito_mode)
            summary = context.getString(MR.strings.pauses_reading_history)
            isIconSpaceReserved = true
            iconRes = R.drawable.ic_incognito_circle_24dp
            iconTint = context.getResourceColor(R.attr.colorPrimary)
            isPersistent = false

            onChange { newValue ->
                val enable = newValue as Boolean
                if (enable) {
                    preferences.incognitoExtensions() += extension.pkgName
                } else {
                    preferences.incognitoExtensions() -= extension.pkgName
                }
                true
            }
        }
    }

    private fun addPreferencesForSource(
        screen: PreferenceScreen,
        source: Source,
        isMultiSource: Boolean,
        isMultiLangSingleSource: Boolean,
    ) {
        val context = screen.context

        val prefs = mutableListOf<Preference>()
        val block: (@DSL SwitchPreferenceCompat).() -> Unit = {
            key = source.preferenceKey() + "_enabled"
            title = when {
                isMultiSource && !isMultiLangSingleSource -> source.toString()
                else -> LocaleHelper.getSourceDisplayName(source.lang, context)
            }
            isPersistent = false
            isChecked = source.isEnabled()

            onChange { newValue ->
                if (source.isLangEnabled()) {
                    val checked = newValue as Boolean
                    toggleSource(source, checked)
                    prefs.forEach { it.isVisible = checked }
                    true
                } else {
                    view.snack(
                        context.getString(
                            MR.strings._must_be_enabled_first,
                            title?.toString() ?: "",
                        ),
                        Snackbar.LENGTH_LONG,
                    ) {
                        setAction(MR.strings.enable) {
                            preferences.enabledLanguages() += source.lang
                            // Re-trigger the switch's own click flow now that the language is
                            // enabled, instead of patching isChecked/toggleSource manually here -
                            // that manual patch races with the hiddenSources().changes() listener
                            // below and can leave the switch visually unchecked despite the
                            // preference being enabled correctly.
                            performClick()
                        }
                    }
                    false
                }
            }

            // React to enable/disable all changes
            preferences.hiddenSources().changes()
                .onEach {
                    val enabled = source.isEnabled()
                    isChecked = enabled
                }
                .launchIn(scope)
        }

        screen.switchPreference(block)
        if (source is ConfigurableSource) {
            val newScreen = screen.preferenceManager.createPreferenceScreen(context)
            source.setupPreferenceScreen(newScreen)

            val dataStore = SharedPreferencesDataStore(source.sourcePreferences())
            // Reparent the preferences
            while (newScreen.preferenceCount != 0) {
                val pref = newScreen.getPreference(0)
                pref.isIconSpaceReserved = true
                pref.fragment = "source_${source.id}"
                pref.order = Int.MAX_VALUE
                pref.preferenceDataStore = dataStore
                pref.isVisible = source.isEnabled()

                // Apply incognito IME for EditTextPreference
                if (pref is EditTextPreference) {
                    pref.setOnBindEditTextListener {
                        it.setIncognito(scope) { source.id }
                    }
                }

                prefs.add(pref)
                newScreen.removePreference(pref)
                screen.addPreference(pref)
            }
        }
    }

    private fun toggleSource(source: Source, enable: Boolean) {
        if (enable) {
            preferences.hiddenSources() -= source.id.toString()
        } else {
            preferences.hiddenSources() += source.id.toString()
        }
    }

    private fun getPreferenceThemeContext(): Context {
        val tv = TypedValue()
        activity.theme.resolveAttribute(R.attr.preferenceTheme, tv, true)
        return ContextThemeWrapper(activity, tv.resourceId)
    }

    override fun onDisplayPreferenceDialog(preference: Preference) {
        val context = preferences.context
        val matPref = when (preference) {
            is EditTextPreference -> EditTextResetPreference(activity, context).apply {
                dialogSummary = preference.dialogMessage
                // Forward to the listener with the original EditTextPreference, not this
                // wrapper - extensions' listeners expect the preference they registered on
                // and crash with a ClassCastException otherwise. Also persist the new value
                // back onto the original preference, matching the ListPreference case below -
                // otherwise the change is only ever seen by the listener and never actually saved.
                onPreferenceChangeListener = Preference.OnPreferenceChangeListener { _, newValue ->
                    if (preference.callChangeListener(newValue)) {
                        preference.text = newValue as? String
                        true
                    } else {
                        false
                    }
                }
            }

            is ListPreference -> ListMatPreference(activity, context).apply {
                isPersistent = false
                defaultValue = preference.value
                entries = preference.entries.map { it.toString() }
                entryValues = preference.entryValues.map { it.toString() }
                onChange {
                    if (preference.callChangeListener(it)) {
                        preference.value = it as? String
                        true
                    } else {
                        false
                    }
                }
            }

            is MultiSelectListPreference -> MultiListMatPreference(activity, context).apply {
                isPersistent = false
                defaultValue = preference.values
                entries = preference.entries.map { it.toString() }
                entryValues = preference.entryValues.map { it.toString() }
                onChange { newValue ->
                    if (newValue is Set<*> && preference.callChangeListener(newValue)) {
                        preference.values = newValue.map { it.toString() }.toSet()
                        true
                    } else {
                        false
                    }
                }
            }

            else -> throw IllegalArgumentException(
                "Tried to display dialog for unknown " +
                    "preference type. Did you forget to override onDisplayPreferenceDialog()?",
            )
        }
        matPref.apply {
            key = preference.key
            preferenceDataStore = preference.preferenceDataStore
            title = (preference as? DialogPreference)?.dialogTitle ?: preference.title
        }.performClick()
    }

    private fun Source.isEnabled(): Boolean {
        return id.toString() !in preferences.hiddenSources().get() && isLangEnabled()
    }

    private fun Source.isLangEnabled(langs: Set<String>? = null): Boolean {
        return lang in (langs ?: preferences.enabledLanguages().get())
    }

    /** Not a data class: a changed preference has to give a different row, so that it is bound again. */
    class Row(
        val id: Long,
        val viewType: Int,
        val preference: Preference,
        val hasDivider: Boolean,
    )
}
