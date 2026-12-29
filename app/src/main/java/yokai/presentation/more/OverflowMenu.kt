package yokai.presentation.more

import android.widget.ImageView
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.ColorUtils
import androidx.vectordrawable.graphics.drawable.AnimatedVectorDrawableCompat
import dev.icerock.moko.resources.compose.stringResource
import eu.kanade.tachiyomi.BuildConfig
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.core.preference.toggle
import eu.kanade.tachiyomi.core.storage.preference.collectAsState
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.util.system.getResourceColor
import uy.kohesive.injekt.injectLazy
import yokai.i18n.MR
import yokai.presentation.component.preference.LegacyPreferenceStyle
import yokai.presentation.component.preference.LegacyText

@Composable
fun OverflowMenu(
    toolbarHeight: Int,
    subtitleColor: Color,
    onDismissRequest: () -> Unit,
    onClickSettings: () -> Unit,
    onClickStats: () -> Unit,
    onClickAbout: () -> Unit,
    onClickHelp: () -> Unit,
) {
    val context = LocalContext.current
    val topMargin = with(LocalDensity.current) { toolbarHeight.toDp() } - 2.dp
    val containerColor = remember(context) {
        Color(
            ColorUtils.blendARGB(
                context.getResourceColor(R.attr.background),
                context.getResourceColor(R.attr.colorSecondary),
                0.075f,
            ),
        )
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(onDismissRequest) { detectTapGestures { onDismissRequest() } },
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(start = 24.dp, top = topMargin, end = 14.dp)
                .widthIn(min = 250.dp)
                .width(IntrinsicSize.Max)
                .clip(RoundedCornerShape(12.dp))
                .background(containerColor)
                .pointerInput(Unit) { detectTapGestures {} }
                .verticalScroll(rememberScrollState())
                .padding(vertical = 6.dp),
        ) {
            IncognitoItem(subtitleColor)
            HorizontalDivider(thickness = 1.dp, color = colorResource(R.color.divider))
            OverflowMenuItem(
                text = AnnotatedString(stringResource(MR.strings.settings)),
                icon = R.drawable.ic_outline_settings_24dp,
                onClick = onClickSettings,
            )
            OverflowMenuItem(
                text = AnnotatedString(stringResource(MR.strings.stats)),
                icon = R.drawable.ic_query_stats_24dp,
                onClick = onClickStats,
            )
            OverflowMenuItem(
                text = withSubtitle(stringResource(MR.strings.about), versionName, subtitleColor, BuildConfig.BETA),
                icon = R.drawable.ic_info_outline_24dp,
                onClick = onClickAbout,
            )
            OverflowMenuItem(
                text = AnnotatedString(stringResource(MR.strings.help)),
                icon = R.drawable.ic_help_outline_24dp,
                onClick = onClickHelp,
            )
        }
    }
}

@Composable
private fun IncognitoItem(subtitleColor: Color) {
    val preferences: PreferencesHelper by injectLazy()
    val incognitoMode = remember { preferences.incognitoMode() }
    val isIncognito by incognitoMode.collectAsState()
    val initialValue = remember { incognitoMode.get() }
    val iconColor = MaterialTheme.colorScheme.onBackground.toArgb()

    OverflowMenuItem(
        text = withSubtitle(
            title = stringResource(
                if (isIncognito) MR.strings.turn_off_ else MR.strings.turn_on_,
                stringResource(MR.strings.incognito_mode),
            ),
            subtitle = stringResource(MR.strings.pauses_reading_history),
            subtitleColor = subtitleColor,
        ),
        onClick = { incognitoMode.toggle() },
    ) {
        // An ImageView because animated vectors need another Compose library.
        AndroidView(
            factory = {
                ImageView(it).apply {
                    setColorFilter(iconColor)
                    setImageResource(if (initialValue) R.drawable.ic_incognito_24dp else R.drawable.ic_glasses_24dp)
                    tag = initialValue
                }
            },
            modifier = Modifier.size(24.dp),
            update = { view ->
                if (view.tag == isIncognito) return@AndroidView
                view.tag = isIncognito
                val drawable = AnimatedVectorDrawableCompat.create(
                    view.context,
                    if (isIncognito) R.drawable.anim_read_to_incog else R.drawable.anim_incog_to_read,
                )
                view.setImageDrawable(drawable)
                drawable?.start()
            },
        )
    }
}

@Composable
private fun OverflowMenuItem(text: AnnotatedString, @DrawableRes icon: Int, onClick: () -> Unit) {
    OverflowMenuItem(text = text, onClick = onClick) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onBackground,
        )
    }
}

@Composable
private fun OverflowMenuItem(text: AnnotatedString, onClick: () -> Unit, icon: @Composable () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(with(LocalDensity.current) { 48.sp.toDp() })
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon()
        LegacyText(
            text = text,
            style = LegacyPreferenceStyle.summary.copy(fontSize = 13.sp, lineHeight = 15.2.sp),
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(start = 12.dp),
        )
    }
}

@Composable
private fun withSubtitle(
    title: String,
    subtitle: String,
    subtitleColor: Color,
    isBeta: Boolean = false,
): AnnotatedString {
    val beta = stringResource(MR.strings.beta)
    val betaColor = MaterialTheme.colorScheme.secondary
    return buildAnnotatedString {
        append(title)
        append("\n")
        withStyle(SpanStyle(color = subtitleColor)) { append(subtitle) }
        if (isBeta) {
            withStyle(SpanStyle(color = betaColor, fontSize = 0.75.em, fontWeight = FontWeight.Bold)) { append(beta) }
        }
    }
}

private val versionName = if (BuildConfig.NIGHTLY) {
    "r${BuildConfig.COMMIT_COUNT}"
} else {
    "v${BuildConfig.VERSION_NAME}".substringBefore("-")
}
