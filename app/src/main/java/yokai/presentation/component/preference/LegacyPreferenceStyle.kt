package yokai.presentation.component.preference

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.layout.paddingFromBaseline
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import eu.kanade.tachiyomi.util.system.getResourceColor
import kotlin.math.roundToInt
import android.R as AR

/** Makes the preference widgets look like the View based settings screens they replaced. */
val LocalLegacyPreferenceStyle = staticCompositionLocalOf { false }

internal object LegacyPreferenceStyle {
    val title = TextStyle(
        fontSize = 16.sp,
        lineHeight = 24.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.009375.em,
    )
    val summary = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.017857.em)
    val appBarTitle = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, letterSpacing = 0.sp)
    val largeAppBarTitle = TextStyle(fontSize = 32.sp, lineHeight = 40.sp, letterSpacing = 0.sp)
    val header = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium)

    /** Text color of the Material text appearances, which no app theme overrides. */
    val onSurfaceColor: Color
        @Composable
        @ReadOnlyComposable
        get() = Color(LocalContext.current.getResourceColor(AR.attr.textColorPrimary))

    val secondaryTextColor: Color
        @Composable
        @ReadOnlyComposable
        get() = MaterialTheme.colorScheme.onBackground.let { it.copy(alpha = it.alpha * 0.54f) }
}

/**
 * Text measured like a TextView: the font size is rounded to whole pixels, the font padding is kept and the
 * line height is only added between lines.
 */
@Composable
internal fun LegacyText(
    text: AnnotatedString,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    includeFontPadding: Boolean = true,
    overflow: TextOverflow = TextOverflow.Ellipsis,
) {
    val density = LocalDensity.current
    val fontSizePx = with(density) { style.fontSize.toPx() }.roundToInt()
    val typeface = if (style.fontFamily == FontFamily.Monospace) Typeface.MONOSPACE else Typeface.DEFAULT
    val metrics = remember(fontSizePx, typeface) {
        Paint().apply {
            this.typeface = typeface
            textSize = fontSizePx.toFloat()
        }.fontMetricsInt
    }
    with(density) {
        Text(
            text = text,
            modifier = modifier.paddingFromBaseline(
                top = -(if (includeFontPadding) metrics.top else metrics.ascent).toDp(),
                bottom = (if (includeFontPadding) metrics.bottom else metrics.descent).toDp(),
            ),
            color = color,
            overflow = overflow,
            maxLines = maxLines,
            style = style.copy(
                fontSize = fontSizePx.toSp(),
                lineHeight = if (style.lineHeight.isSp) {
                    style.lineHeight.toPx().roundToInt().toSp()
                } else {
                    style.lineHeight
                },
                lineBreak = LineBreak.Paragraph,
                platformStyle = PlatformTextStyle(includeFontPadding = false),
                lineHeightStyle = LineHeightStyle(
                    alignment = LineHeightStyle.Alignment.Top,
                    trim = LineHeightStyle.Trim.LastLineBottom,
                ),
            ),
        )
    }
}

@Composable
internal fun LegacyText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    includeFontPadding: Boolean = true,
    overflow: TextOverflow = TextOverflow.Ellipsis,
) = LegacyText(AnnotatedString(text), style, color, modifier, maxLines, includeFontPadding, overflow)
