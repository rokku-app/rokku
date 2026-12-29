package yokai.presentation.migration

import android.content.res.Configuration
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.icerock.moko.resources.compose.stringResource
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.core.storage.preference.collectAsState
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.ui.migration.MigrationFlags
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.launch
import uy.kohesive.injekt.injectLazy
import yokai.i18n.MR
import yokai.presentation.component.IncognitoTextInput
import yokai.presentation.component.preference.LegacyPreferenceStyle
import yokai.presentation.component.preference.LegacyText
import yokai.presentation.component.preference.widget.PreferenceSwitch
import yokai.util.lang.getString

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MigrationConfigScreenSheet(
    onDismissRequest: () -> Unit,
    onStartMigration: (extraSearchParams: String?) -> Unit,
) {
    val preferences: PreferencesHelper by injectLazy()
    var useExtraParams by rememberSaveable { mutableStateOf(false) }
    var extraParams by rememberSaveable { mutableStateOf("") }
    var skipNextTime by rememberSaveable { mutableStateOf(preferences.skipPreMigration().get()) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        shape = RectangleShape,
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        dragHandle = null,
        contentWindowInsets = { WindowInsets(0) },
    ) {
        // The legacy colors come from the context, and the one of the sheet ignores the theme of the app.
        CompositionLocalProvider(LocalContext provides context) {
            Box(modifier = Modifier.imePadding()) {
                Column(
                    modifier = Modifier
                        .padding(top = 32.dp)
                        .fillMaxWidth()
                        .background(
                            color = MaterialTheme.colorScheme.background,
                            shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
                        )
                        .padding(horizontal = 8.dp),
                ) {
                    FlagsSection()
                    OptionsSection()
                    ExtraOptions(
                        useExtraParams = useExtraParams,
                        onUseExtraParamsChange = { useExtraParams = it },
                        extraParams = extraParams,
                        onExtraParamsChange = { extraParams = it },
                        skipNextTime = skipNextTime,
                        onSkipNextTimeChange = { skipNextTime = it },
                    )
                    Spacer(modifier = Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
                }
                FloatingActionButton(
                    onClick = {
                        preferences.skipPreMigration().set(skipNextTime)
                        scope.launch {
                            sheetState.hide()
                            onStartMigration(extraParams.takeIf { useExtraParams && it.isNotBlank() })
                        }
                    },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 3.dp, end = 16.dp),
                    shape = RoundedCornerShape(16.dp),
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary,
                ) {
                    Row(
                        modifier = Modifier.padding(start = 16.dp, end = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(painter = painterResource(R.drawable.ic_arrow_forward_24dp), contentDescription = null)
                        Text(text = stringResource(MR.strings.migrate), style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    LegacyText(
        text = text,
        modifier = Modifier.padding(top = 8.dp),
        style = MaterialTheme.typography.titleSmall,
        color = LegacyPreferenceStyle.onSurfaceColor,
    )
}

@Composable
private fun FlagsSection() {
    val preferences: PreferencesHelper by injectLazy()
    val flags by remember { preferences.migrateFlags() }.collectAsState()
    val enabledFlags = MigrationFlags.getEnabledFlags(flags)
    SectionTitle(stringResource(MR.strings.data_to_include_in_migration))
    FlowRow(
        modifier = Modifier.padding(top = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.5.dp),
    ) {
        MigrationFlags.titles.forEachIndexed { index, title ->
            val checked = enabledFlags[index]
            Row(
                modifier = Modifier
                    .padding(top = 8.dp)
                    .toggleable(value = checked, role = Role.Checkbox) {
                        preferences.migrateFlags().set(
                            MigrationFlags.getFlagsFromPositions(
                                enabledFlags.mapIndexed { i, enabled -> if (i == index) it else enabled }.toTypedArray(),
                            ),
                        )
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(modifier = Modifier.size(32.dp), contentAlignment = Alignment.Center) {
                    Checkbox(
                        checked = checked,
                        onCheckedChange = null,
                        // The View checkbox draws an 18dp box, Compose draws 20dp.
                        modifier = Modifier.scale(0.9f),
                        colors = CheckboxDefaults.colors(
                            checkedColor = MaterialTheme.colorScheme.secondary,
                            uncheckedColor = LegacyPreferenceStyle.secondaryTextColor,
                        ),
                    )
                }
                OptionText(stringResource(title))
            }
        }
    }
}

@Composable
private fun OptionsSection() {
    val preferences: PreferencesHelper by injectLazy()
    val useSourceWithMost by remember { preferences.useSourceWithMost() }.collectAsState()
    SectionTitle(stringResource(MR.strings.options))
    val options = @Composable {
        listOf(
            false to stringResource(MR.strings.use_first_source),
            true to stringResource(MR.strings.use_most_chapters),
        ).forEach { (value, title) ->
            Row(
                modifier = Modifier
                    .height(48.dp)
                    .selectable(
                        selected = value == useSourceWithMost,
                        role = Role.RadioButton,
                        onClick = { preferences.useSourceWithMost().set(value) },
                    )
                    .padding(end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(modifier = Modifier.size(32.dp), contentAlignment = Alignment.Center) {
                    RadioButton(
                        selected = value == useSourceWithMost,
                        onClick = null,
                        colors = RadioButtonDefaults.colors(
                            selectedColor = MaterialTheme.colorScheme.secondary,
                            unselectedColor = LegacyPreferenceStyle.secondaryTextColor,
                        ),
                    )
                }
                OptionText(title)
            }
        }
    }
    if (isLandscape()) {
        Row(modifier = Modifier.selectableGroup()) { options() }
    } else {
        Column(modifier = Modifier.selectableGroup()) { options() }
    }
}

@Composable
private fun ColumnScope.ExtraOptions(
    useExtraParams: Boolean,
    onUseExtraParamsChange: (Boolean) -> Unit,
    extraParams: String,
    onExtraParamsChange: (String) -> Unit,
    skipNextTime: Boolean,
    onSkipNextTimeChange: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val skipOption = @Composable { modifier: Modifier ->
        SwitchOption(
            text = stringResource(MR.strings.skip_this_step_next_time),
            checked = skipNextTime,
            onCheckedChange = {
                onSkipNextTimeChange(it)
                if (it) context.toast(MR.strings.to_show_again_setting_sources, Toast.LENGTH_LONG)
            },
            modifier = modifier,
        )
    }
    val extraParamsOption = @Composable { modifier: Modifier ->
        SwitchOption(
            text = stringResource(MR.strings.include_extra_search_parameter),
            checked = useExtraParams,
            onCheckedChange = onUseExtraParamsChange,
            modifier = modifier,
        )
    }
    if (isLandscape()) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            extraParamsOption(Modifier)
            skipOption(Modifier.weight(1f))
        }
        if (useExtraParams) ExtraParamsField(extraParams, onExtraParamsChange)
    } else {
        extraParamsOption(Modifier.fillMaxWidth())
        if (useExtraParams) ExtraParamsField(extraParams, onExtraParamsChange)
        skipOption(Modifier.padding(vertical = 8.dp).fillMaxWidth())
    }
}

@Composable
private fun SwitchOption(text: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier) {
    Row(
        modifier = modifier
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .height(48.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OptionText(text)
        PreferenceSwitch(checked = checked)
    }
}

@Composable
private fun OptionText(text: String) {
    LegacyText(
        text = text,
        style = MaterialTheme.typography.bodyMedium.copy(letterSpacing = 0.25.sp),
        color = LegacyPreferenceStyle.onSurfaceColor,
        maxLines = 1,
    )
}

@Composable
private fun ExtraParamsField(value: String, onValueChange: (String) -> Unit) {
    val style = TextStyle(fontSize = 18.sp)
    IncognitoTextInput {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier
                .padding(start = 4.dp, top = 8.dp, end = 4.dp, bottom = 7.5.dp)
                .fillMaxWidth(),
            textStyle = style.copy(color = LegacyPreferenceStyle.onSurfaceColor),
            singleLine = true,
            cursorBrush = SolidColor(MaterialTheme.colorScheme.secondary),
            decorationBox = { innerTextField ->
                Column {
                    Box(modifier = Modifier.padding(top = 10.dp, bottom = 2.5.dp)) {
                        if (value.isEmpty()) {
                            LegacyText(
                                text = stringResource(MR.strings.search_parameter_eg),
                                style = style,
                                color = colorResource(R.color.text_color_hint),
                                maxLines = 1,
                            )
                        }
                        innerTextField()
                    }
                    HorizontalDivider(color = LegacyPreferenceStyle.secondaryTextColor)
                }
            },
        )
    }
}

@Composable
private fun isLandscape() = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
