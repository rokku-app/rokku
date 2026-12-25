package yokai.presentation.category.components

import android.content.res.ColorStateList
import android.widget.ImageView
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.core.preference.CheckboxState
import eu.kanade.tachiyomi.util.system.getResourceColor
import eu.kanade.tachiyomi.util.view.setAnimVectorCompat
import eu.kanade.tachiyomi.util.view.setVectorCompat
import yokai.presentation.component.preference.LegacyPreferenceStyle
import yokai.presentation.component.preference.LegacyText

internal val CheckboxState<*>.isIncluded: Boolean
    get() = this is CheckboxState.State.Checked || this is CheckboxState.TriState.Include

internal val CheckboxState<*>.isExcluded: Boolean
    get() = this is CheckboxState.TriState.Exclude

private enum class CheckboxIcon { UNCHECKED, CHECKED, EXCLUDED }

/** @param useIndeterminateForExclude shows the excluded state as partially checked instead of crossed out. */
@Composable
internal fun CategoryCheckbox(
    text: String,
    state: CheckboxState<*>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    useIndeterminateForExclude: Boolean = false,
    textPadding: Dp = 0.dp,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Checkbox,
                onClick = onClick,
            )
            .semantics {
                toggleableState = when {
                    state.isIncluded -> ToggleableState.On
                    state.isExcluded -> ToggleableState.Indeterminate
                    else -> ToggleableState.Off
                }
            }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .indication(interactionSource, ripple(bounded = false, radius = 16.dp))
                .padding(4.dp),
        ) {
            CheckboxImage(state, useIndeterminateForExclude)
        }
        LegacyText(
            text = text,
            style = MaterialTheme.typography.bodyMedium.copy(letterSpacing = 0.25.sp),
            color = LegacyPreferenceStyle.onSurfaceColor,
            modifier = Modifier.padding(start = textPadding, end = 4.dp),
        )
    }
}

/** An ImageView because animated vectors need another Compose library. */
@Composable
private fun CheckboxImage(state: CheckboxState<*>, useIndeterminateForExclude: Boolean) {
    val icon = when {
        state.isIncluded -> CheckboxIcon.CHECKED
        state.isExcluded -> CheckboxIcon.EXCLUDED
        else -> CheckboxIcon.UNCHECKED
    }
    AndroidView(
        factory = { ImageView(it) },
        modifier = Modifier
            .size(24.dp)
            .clearAndSetSemantics {},
        update = { view ->
            val oldIcon = view.tag
            if (oldIcon == icon) return@AndroidView
            view.tag = icon
            if (oldIcon == null) {
                view.setVectorCompat(
                    when (icon) {
                        CheckboxIcon.UNCHECKED -> R.drawable.ic_check_box_outline_blank_24dp
                        CheckboxIcon.CHECKED -> R.drawable.ic_check_box_24dp
                        CheckboxIcon.EXCLUDED if useIndeterminateForExclude -> R.drawable.ic_check_box_indeterminate_24dp
                        CheckboxIcon.EXCLUDED -> R.drawable.ic_check_box_x_24dp
                    },
                )
            } else {
                view.setAnimVectorCompat(
                    when (icon) {
                        CheckboxIcon.UNCHECKED -> when {
                            oldIcon == CheckboxIcon.CHECKED -> R.drawable.anim_check_box_checked_to_blank_24dp
                            useIndeterminateForExclude -> R.drawable.anim_checkbox_indeterminate_to_blank_24dp
                            else -> R.drawable.anim_check_box_x_to_blank_24dp
                        }

                        CheckboxIcon.CHECKED -> R.drawable.anim_check_box_blank_to_checked_24dp

                        CheckboxIcon.EXCLUDED -> when {
                            useIndeterminateForExclude -> R.drawable.anim_check_box_checked_to_indeterminate_24dp
                            else -> R.drawable.anim_check_box_checked_to_x_24dp
                        }
                    },
                )
            }
            view.imageTintList = ColorStateList.valueOf(
                view.context.getResourceColor(
                    when (icon) {
                        CheckboxIcon.UNCHECKED -> R.attr.colorControlNormal
                        CheckboxIcon.CHECKED -> R.attr.colorSecondary
                        CheckboxIcon.EXCLUDED if useIndeterminateForExclude -> R.attr.colorPrimary
                        CheckboxIcon.EXCLUDED -> R.attr.colorSecondaryVariant
                    },
                ),
            )
        },
    )
}
