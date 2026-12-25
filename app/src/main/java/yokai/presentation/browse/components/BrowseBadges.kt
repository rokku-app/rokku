package yokai.presentation.browse.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.icerock.moko.resources.compose.stringResource
import yokai.i18n.MR
import yokai.presentation.component.preference.LegacyText

private val BadgeShape = RoundedCornerShape(topStart = 12.dp, topEnd = 4.dp, bottomEnd = 12.dp, bottomStart = 4.dp)

@Composable
internal fun InLibraryBadge(showOutline: Boolean, modifier: Modifier = Modifier) {
    BrowseBadge(
        text = stringResource(MR.strings.in_library),
        color = MaterialTheme.colorScheme.secondary,
        showOutline = showOutline,
        modifier = modifier,
    )
}

/** The manga itself isn't in the library, but another one with the same title is. */
@Composable
internal fun DuplicateBadge(showOutline: Boolean, modifier: Modifier = Modifier) {
    BrowseBadge(
        text = stringResource(MR.strings.duplicate_in_library),
        color = lerp(MaterialTheme.colorScheme.secondary, Color.White, 0.5f),
        showOutline = showOutline,
        modifier = modifier,
    )
}

@Composable
private fun BrowseBadge(text: String, color: Color, showOutline: Boolean, modifier: Modifier) {
    Surface(
        modifier = modifier,
        shape = BadgeShape,
        color = color,
        shadowElevation = if (showOutline) 0.dp else 3.dp,
        border = if (showOutline) BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant) else null,
    ) {
        LegacyText(
            text = text,
            modifier = Modifier.padding(horizontal = 5.dp),
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = TextUnit.Unspecified),
            color = MaterialTheme.colorScheme.onSecondary,
            maxLines = 1,
        )
    }
}
