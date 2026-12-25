package yokai.presentation.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import yokai.presentation.component.preference.LegacyPreferenceStyle
import yokai.presentation.component.preference.LegacyText
import yokai.presentation.component.preference.LocalLegacyPreferenceStyle
import kotlin.math.ln

/** An [AlertDialog] that follows [LocalLegacyPreferenceStyle]. */
@Composable
fun PreferenceAlertDialog(
    onDismissRequest: () -> Unit,
    title: String?,
    confirmButton: @Composable () -> Unit,
    message: String? = null,
    dismissButton: @Composable (() -> Unit)? = null,
    neutralButton: @Composable (() -> Unit)? = null,
    legacyContentGap: Dp = 16.dp,
    content: @Composable () -> Unit,
) {
    if (!LocalLegacyPreferenceStyle.current) {
        AlertDialog(
            onDismissRequest = onDismissRequest,
            title = title?.let { { Text(text = it) } },
            text = if (message == null) {
                content
            } else {
                {
                    Column {
                        Text(text = message, modifier = Modifier.padding(bottom = 16.dp))
                        content()
                    }
                }
            },
            confirmButton = confirmButton,
            dismissButton = if (neutralButton == null) {
                dismissButton
            } else {
                {
                    neutralButton()
                    if (dismissButton != null) dismissButton()
                }
            },
        )
        return
    }

    LegacyStyledDialog(
        onDismissRequest = onDismissRequest,
        portraitWidthFraction = 0.88f,
        shadowElevation = 6.dp,
    ) {
        val colors = MaterialTheme.colorScheme
        MaterialTheme(colorScheme = colors.copy(primary = colors.secondary)) {
            Column(modifier = Modifier.padding(top = 18.dp, bottom = 14.dp)) {
                if (title != null) LegacyDialogTitle(title)
                if (message != null) {
                    LegacyText(
                        text = message,
                        style = LegacyPreferenceStyle.summary,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 24.dp, end = 24.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .padding(top = legacyContentGap)
                        .weight(1f, fill = false),
                ) {
                    content()
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 24.dp, top = 14.dp, end = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                ) {
                    if (neutralButton != null) {
                        LegacyDialogButton(neutralButton)
                        Spacer(modifier = Modifier.weight(1f))
                    }
                    listOfNotNull(dismissButton, confirmButton).forEach { LegacyDialogButton(it) }
                }
            }
        }
    }
}

@Composable
private fun LegacyDialogButton(button: @Composable () -> Unit) {
    Box(
        modifier = Modifier.widthIn(min = 64.dp),
        propagateMinConstraints = true,
    ) {
        button()
    }
}

@Composable
private fun LegacyDialogTitle(title: String) {
    val style = MaterialTheme.typography.headlineSmall
    val width = rememberTextMeasurer().measure(text = title, style = style, maxLines = 1).size.width
    // The View dialog is first measured with the platform's preferred width, where a longer title shrinks for good.
    val isTablet = LocalConfiguration.current.smallestScreenWidthDp >= 600
    val availableWidth = with(LocalDensity.current) { (if (isTablet) 512.dp else 252.dp).toPx() }
    LegacyText(
        text = title,
        style = if (width > availableWidth) style.copy(fontSize = 18.sp) else style,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(horizontal = 24.dp),
        maxLines = 2,
    )
}

/** Unselected color of the check marks and radio buttons in the View dialogs. */
internal val LegacyControlColor: Color
    @Composable
    @ReadOnlyComposable
    get() = LegacyPreferenceStyle.secondaryTextColor

internal const val LEGACY_DISABLED_ALPHA = 0.3f

@Composable
internal fun LegacyDialogRow(
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    control: @Composable () -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            control()
        }
        Text(
            text = label,
            modifier = Modifier
                .padding(start = 24.dp)
                .alpha(if (enabled) 1f else LEGACY_DISABLED_ALPHA),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}

/**
 * Compose counterpart of the legacy MaterialAlertDialog (Theme.Widget.Yokai.AlertDialog):
 * 10dp background inset (80dp at the top and bottom of tall screens), 28dp corners, [portraitWidthFraction] of the
 * width in portrait (65% in landscape) and a colorSurface background with a colorSecondary elevation overlay at the M3
 * dialog elevation (6dp).
 */
@Composable
fun LegacyStyledDialog(
    onDismissRequest: () -> Unit,
    dismissible: Boolean = true,
    portraitWidthFraction: Float = 0.95f,
    shadowElevation: Dp = 0.dp,
    content: @Composable () -> Unit,
) {
    val configuration = LocalConfiguration.current
    val widthFraction = if (configuration.screenWidthDp > configuration.screenHeightDp) 0.65f else portraitWidthFraction
    val maxWidth = if (configuration.smallestScreenWidthDp >= 600) 560.dp else Dp.Infinity
    val verticalInset = if (configuration.screenHeightDp >= 480) 80.dp else 10.dp
    val systemBars = WindowInsets.systemBars.asPaddingValues()
    val windowSize = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.toSize().toDpSize() }
    val maxHeight = windowSize.height - systemBars.calculateTopPadding() - systemBars.calculateBottomPadding() -
        verticalInset * 2
    val overlayAlpha = (4.5f * ln(6f + 1f) + 2f) / 100f
    val colors = MaterialTheme.colorScheme

    // The Material one is never wider than 560dp, which narrows the dialog in landscape.
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            dismissOnBackPress = dismissible,
            dismissOnClickOutside = dismissible,
            usePlatformDefaultWidth = false,
        ),
    ) {
        Surface(
            modifier = Modifier
                .width(minOf(windowSize.width, maxWidth) * widthFraction)
                .padding(10.dp)
                .heightIn(max = maxHeight),
            shape = RoundedCornerShape(28.dp),
            color = colors.secondary.copy(alpha = overlayAlpha).compositeOver(colors.surface),
            contentColor = colors.onSurface,
            shadowElevation = shadowElevation,
            content = content,
        )
    }
}
