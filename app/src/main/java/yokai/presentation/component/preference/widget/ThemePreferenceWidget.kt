package yokai.presentation.component.preference.widget

import android.content.Context
import android.content.res.Configuration
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.google.android.material.color.DynamicColors
import dev.icerock.moko.resources.compose.stringResource
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.core.storage.preference.collectAsState
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.util.system.Themes
import eu.kanade.tachiyomi.util.system.appDelegateNightMode
import eu.kanade.tachiyomi.util.system.getResourceColor
import eu.kanade.tachiyomi.util.system.isInNightMode
import yokai.i18n.MR
import yokai.presentation.component.preference.LegacyPreferenceStyle
import yokai.presentation.component.preference.LegacyText
import android.R as AR

@Composable
fun ThemePreferenceWidget(
    preferences: PreferencesHelper,
    onRecreate: () -> Unit,
) {
    val context = LocalContext.current
    val nightMode by remember { preferences.nightMode() }.collectAsState()
    val lightTheme by remember { preferences.lightTheme() }.collectAsState()
    val darkTheme by remember { preferences.darkTheme() }.collectAsState()
    val isAmoled by remember { preferences.themeDarkAmoled() }.collectAsState()

    // The preferences change before the activity recreates, while the colors are still the old ones
    var selectionBeforeRecreation by remember { mutableStateOf<Pair<Themes?, Themes?>?>(null) }
    val currentSelection = Pair(
        lightTheme.takeIf { nightMode != AppCompatDelegate.MODE_NIGHT_YES },
        darkTheme.takeIf { nightMode != AppCompatDelegate.MODE_NIGHT_NO },
    )
    val (selectedLight, selectedDark) = selectionBeforeRecreation ?: currentSelection

    fun select(theme: Themes, isDarkTheme: Boolean, wasSelected: Boolean) {
        if (preferences.selectTheme(context, theme, isDarkTheme, wasSelected)) {
            selectionBeforeRecreation = currentSelection
            onRecreate()
        }
    }

    Column {
        ThemeRow(
            title = stringResource(MR.strings.light_theme),
            isDarkTheme = false,
            selected = selectedLight,
            isAmoled = isAmoled,
            onClick = { theme, wasSelected -> select(theme, isDarkTheme = false, wasSelected) },
        )
        ThemeRow(
            title = stringResource(MR.strings.dark_theme),
            isDarkTheme = true,
            selected = selectedDark,
            isAmoled = isAmoled,
            onClick = { theme, wasSelected -> select(theme, isDarkTheme = true, wasSelected) },
        )
    }
}

@Composable
private fun ThemeRow(
    title: String,
    isDarkTheme: Boolean,
    selected: Themes?,
    isAmoled: Boolean,
    onClick: (theme: Themes, wasSelected: Boolean) -> Unit,
) {
    val themes = remember(isDarkTheme) {
        Themes.entries.filter {
            (it.isDarkTheme == isDarkTheme || it.followsSystem) &&
                (it.styleRes != R.style.Theme_Tachiyomi_Monet || DynamicColors.isDynamicColorAvailable())
        }
    }

    LegacyText(
        text = title,
        style = LegacyPreferenceStyle.title,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.padding(start = PrefsHorizontalPadding, top = 4.dp, bottom = 4.dp),
    )
    LazyRow(
        state = rememberLazyListState(
            initialFirstVisibleItemIndex = (themes.indexOf(selected) - 1).coerceAtLeast(0),
        ),
        contentPadding = PaddingValues(start = 4.dp),
    ) {
        items(themes, key = { it.name }) { theme ->
            ThemeCard(
                theme = theme,
                isDarkTheme = isDarkTheme,
                selected = theme == selected,
                isAmoled = isAmoled,
                onClick = { onClick(theme, theme == selected) },
            )
        }
    }
}

@Composable
private fun ThemeCard(
    theme: Themes,
    isDarkTheme: Boolean,
    selected: Boolean,
    isAmoled: Boolean,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val matchesApp = isDarkTheme == context.isInNightMode()
    Column(
        modifier = Modifier
            .width(110.dp)
            .selectable(
                selected = selected,
                interactionSource = null,
                indication = null,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .padding(start = 6.dp, top = 6.dp, end = 6.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp),
        ) {
            val selectionAlpha = if (matchesApp) 1f else 0.5f
            if (selected) {
                val borderColor = MaterialTheme.colorScheme.secondary.copy(alpha = selectionAlpha)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .border(width = 4.dp, color = borderColor, shape = RoundedCornerShape(20.dp)),
                )
            }
            ThemePreview(
                colors = remember(context, theme, isDarkTheme) { context.previewColors(theme, isDarkTheme) },
                isPureBlack = isDarkTheme && isAmoled,
                modifier = Modifier.padding(6.dp),
            )
            if (selected) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = null,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                        .alpha(selectionAlpha)
                        .size(20.dp)
                        .background(color = MaterialTheme.colorScheme.onPrimary, shape = CircleShape),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
        LegacyText(
            text = stringResource(if (isDarkTheme) theme.darkNameRes else theme.nameRes),
            style = TextStyle(fontSize = 12.sp, letterSpacing = 0.033333.em, textAlign = TextAlign.Center),
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier
                .padding(top = 2.dp)
                .fillMaxWidth()
                .height(with(LocalDensity.current) { 32.sp.toDp() }),
        )
    }
}

@Composable
private fun ThemePreview(colors: PreviewColors, isPureBlack: Boolean, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = modifier
            .fillMaxSize()
            .clip(shape)
            .background(if (isPureBlack) Color.Black else colors.background)
            .border(width = 1.dp, color = MaterialTheme.colorScheme.outlineVariant, shape = shape),
    ) {
        PreviewBlock(x = 0, y = 0, width = 86, height = 20, color = colors.appBar, radius = 0)
        PreviewBlock(x = 10, y = 5, width = 46, height = 10, color = colors.appBarText)
        PreviewBlock(x = 6, y = 26, width = 74, height = 20, color = colors.primaryText.copy(alpha = 0.7f))
        PreviewBlock(x = 6, y = 51, width = 48, height = 10, color = colors.primaryText)
        PreviewBlock(x = 57, y = 51, width = 16, height = 10, color = colors.accent, radius = 5)
        PreviewBlock(x = 6, y = 66, width = 24, height = 10, color = colors.secondaryText)
        PreviewBlock(x = 33, y = 66, width = 27, height = 10, color = colors.secondaryText)
        PreviewBlock(x = 0, y = 102, width = 86, height = 26, color = colors.bottomBar, radius = 0)
        PreviewBlock(x = 12, y = 109, width = 12, height = 12, color = colors.inactiveTab, radius = 6)
        PreviewBlock(x = 37, y = 109, width = 12, height = 12, color = colors.activeTab, radius = 6)
        PreviewBlock(x = 62, y = 109, width = 12, height = 12, color = colors.inactiveTab, radius = 6)
    }
}

@Composable
private fun PreviewBlock(x: Int, y: Int, width: Int, height: Int, color: Color, radius: Int = 4) {
    Box(
        modifier = Modifier
            .offset(x = x.dp, y = y.dp)
            .size(width = width.dp, height = height.dp)
            .background(color = color, shape = RoundedCornerShape(radius.dp)),
    )
}

private data class PreviewColors(
    val background: Color,
    val appBar: Color,
    val appBarText: Color,
    val primaryText: Color,
    val secondaryText: Color,
    val accent: Color,
    val bottomBar: Color,
    val inactiveTab: Color,
    val activeTab: Color,
)

private fun Context.previewColors(theme: Themes, isDarkTheme: Boolean): PreviewColors {
    val configuration = Configuration(resources.configuration)
    configuration.uiMode = if (isDarkTheme) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
    val themeContext = createConfigurationContext(configuration)
    themeContext.setTheme(theme.styleRes)
    fun color(attr: Int) = Color(themeContext.getResourceColor(attr))
    return PreviewColors(
        background = color(R.attr.background),
        appBar = color(R.attr.colorSurface),
        appBarText = color(R.attr.actionBarTintColor),
        primaryText = color(AR.attr.textColorPrimary),
        secondaryText = color(AR.attr.textColorSecondary),
        accent = color(R.attr.colorPrimary),
        bottomBar = color(R.attr.colorPrimaryVariant),
        inactiveTab = color(R.attr.tabBarIconInactive),
        activeTab = color(R.attr.tabBarIconColor),
    )
}

/** Returns whether the change affects the theme on screen, which only applies after recreating the activity. */
private fun PreferencesHelper.selectTheme(
    context: Context,
    theme: Themes,
    isDarkTheme: Boolean,
    wasSelected: Boolean,
): Boolean {
    val themeMode = if (isDarkTheme) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
    if (isDarkTheme) darkTheme().set(theme) else lightTheme().set(theme)

    // Tapping a selected theme while following the system locks the app to that theme's mode
    if (wasSelected || nightMode().get() != AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM) {
        nightMode().set(themeMode)
    }

    val matchesApp = themeMode == context.appDelegateNightMode()
    val followsSystem = nightMode().get() == AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
    return if (matchesApp) !wasSelected else !followsSystem
}
