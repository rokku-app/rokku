package yokai.presentation.browse.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.source.icon

/** Icon of the extension that provides the [source], blank when it isn't installed. */
@Composable
internal fun SourceIcon(source: Source, modifier: Modifier = Modifier) {
    val bitmap = remember(source.id) { source.icon()?.toBitmap()?.asImageBitmap() }
    Box(modifier = modifier.size(40.dp)) {
        if (bitmap != null) Image(bitmap = bitmap, contentDescription = null, modifier = Modifier.size(40.dp))
    }
}
