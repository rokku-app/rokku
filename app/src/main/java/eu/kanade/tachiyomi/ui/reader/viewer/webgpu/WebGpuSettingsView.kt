package eu.kanade.tachiyomi.ui.reader.viewer.webgpu

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.widget.NestedScrollView
import ca.mpreg.webgpuviewer.renderer.ImageFilterWgsl
import ca.mpreg.webgpuviewer.renderer.Sampler
import co.touchlab.kermit.Logger
import dev.icerock.moko.resources.StringResource
import dev.icerock.moko.resources.compose.stringResource
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.core.preference.Preference
import eu.kanade.tachiyomi.core.storage.preference.collectAsState
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.util.system.toast
import eu.kanade.tachiyomi.util.view.RecyclerWindowInsetsListener
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import uy.kohesive.injekt.injectLazy
import yokai.domain.ui.settings.ReaderPreferences
import yokai.i18n.MR
import yokai.presentation.component.LabeledCheckbox
import yokai.presentation.theme.YokaiTheme
import java.text.NumberFormat
import kotlin.math.roundToInt

/**
 * The reader sheet's tab for what only the high quality renderer reads; what every viewer shares stays in the
 * other tabs.
 */
class WebGpuSettingsView(context: Context, private val viewer: WebGpuViewer) : NestedScrollView(context) {

    init {
        clipToPadding = false
        setBackgroundResource(R.drawable.bottom_sheet_rounded_background)
        setOnApplyWindowInsetsListener(RecyclerWindowInsetsListener)
        addView(
            ComposeView(context).apply {
                setContent {
                    YokaiTheme {
                        Column(modifier = Modifier.padding(vertical = 8.dp)) {
                            WebGpuViewerSettings(viewer)
                        }
                    }
                }
            },
        )
    }
}

private val HorizontalPadding = 16.dp

@Composable
private fun WebGpuViewerSettings(viewer: WebGpuViewer) {
    val preferences = remember { injectLazy<ReaderPreferences>().value }
    val basePreferences = remember { injectLazy<PreferencesHelper>().value }
    val isPaged = viewer !is WebGpuViewerContinuous

    val dualPageView by preferences.dualPageView().collectAsState()
    val windowSize = LocalWindowInfo.current.containerSize
    val isDual = isPaged && when (dualPageView) {
        ReaderPreferences.DualPageView.NEVER -> false
        ReaderPreferences.DualPageView.ALWAYS -> true
        ReaderPreferences.DualPageView.WIDE -> windowSize.width > windowSize.height
    }
    val isSingle = isPaged && !isDual

    if (isPaged) {
        ChipRow(MR.strings.pref_dual_page_view, ReaderPreferences.DualPageView.entries, preferences.dualPageView()) {
            it.titleRes
        }
    }

    if (!isPaged) {
        val numberFormat = remember { NumberFormat.getPercentInstance() }
        PercentSlider(MR.strings.pref_continuous_minwidth, preferences.continuousMinWidth(), numberFormat)
        if ((viewer as WebGpuViewerContinuous).useGap) {
            PercentSlider(MR.strings.pref_continuous_gap, preferences.continuousGap(), numberFormat)
        }
    }

    if (isSingle) {
        val cropBorders by basePreferences.cropBorders().collectAsState()
        if (cropBorders) {
            CheckboxItem(MR.strings.pref_crop_instead_of_zoom, preferences.cropInsteadOfZoom())
        }
    }

    CheckboxItem(MR.strings.pref_disable_double_tap_gestures, preferences.disableDoubleTapGestures())

    if (isSingle) {
        ChipRow(MR.strings.pref_cutout_mode, ReaderPreferences.CutoutMode.entries, preferences.cutoutMode()) {
            it.titleRes
        }
        ChipRow(
            MR.strings.pref_transition_animation,
            ReaderPreferences.TransitionAnimation.entries,
            preferences.transitionAnimation(),
        ) { it.titleRes }
    }

    if (isDual) {
        ChipRow(MR.strings.pref_cutout_mode_dual, ReaderPreferences.CutoutMode.entries, preferences.cutoutModeDual()) {
            it.titleRes
        }
        ChipRow(
            MR.strings.pref_transition_animation_dual,
            ReaderPreferences.TransitionAnimation.entries - ReaderPreferences.TransitionAnimation.FLIP_LEFT -
                ReaderPreferences.TransitionAnimation.FLIP_RIGHT,
            preferences.transitionAnimationDual(),
        ) { it.titleRes }
    }

    val context = LocalContext.current
    LaunchedEffect(Unit) {
        WebGpuShaders.prune(
            context,
            listOf(preferences.imageFilters(), preferences.tileFilters(), preferences.upscaler(), preferences.downscaler()),
        )
    }

    CheckboxItem(MR.strings.pref_fast_rendering_only, preferences.fastRenderingOnly())
    val fastRenderingOnly by preferences.fastRenderingOnly().collectAsState()
    if (!fastRenderingOnly) {
        ShaderList(MR.strings.pref_image_filters, preferences.imageFilters())
        ShaderList(MR.strings.pref_tile_filters, preferences.tileFilters())
        SamplerItem(MR.strings.pref_upscaler, Sampler.CATMULL_ROM_FILE, preferences.upscaler())
        SamplerItem(MR.strings.pref_downscaler, Sampler.BOX_FILE, preferences.downscaler())
        CheckboxItem(MR.strings.pref_hold_until_final, preferences.holdUntilFinal())
    }
}

@Composable
private fun Heading(labelRes: StringResource) {
    Text(
        text = stringResource(labelRes),
        modifier = Modifier.padding(horizontal = HorizontalPadding, vertical = 8.dp),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> ChipRow(labelRes: StringResource, entries: List<T>, pref: Preference<T>, title: (T) -> StringResource) {
    val selected by pref.collectAsState()
    Heading(labelRes)
    FlowRow(
        modifier = Modifier.padding(horizontal = HorizontalPadding),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        entries.forEach {
            FilterChip(
                selected = it == selected,
                onClick = { pref.set(it) },
                label = { Text(stringResource(title(it))) },
            )
        }
    }
}

@Composable
private fun CheckboxItem(labelRes: StringResource, pref: Preference<Boolean>) {
    val checked by pref.collectAsState()
    LabeledCheckbox(
        label = stringResource(labelRes),
        checked = checked,
        onCheckedChange = { pref.set(it) },
        modifier = Modifier.padding(horizontal = HorizontalPadding - 2.dp),
    )
}

@Composable
private fun PercentSlider(labelRes: StringResource, pref: Preference<Int>, format: NumberFormat) {
    val value by pref.collectAsState()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = HorizontalPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(text = stringResource(labelRes), style = MaterialTheme.typography.bodyMedium)
            Slider(
                value = value.toFloat(),
                onValueChange = { pref.set(it.roundToInt()) },
                valueRange = 1f..100f,
            )
        }
        Text(
            text = format.format(value / 100f),
            modifier = Modifier.padding(start = 16.dp),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

/** Imports into [pref] - see [WebGpuShaders.import]. Shows its own errors. */
@Composable
private fun rememberShaderPicker(pref: Preference<List<WebGpuShader>>, sampler: Boolean): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var error by remember { mutableStateOf<String?>(null) }

    val pickShader = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            try {
                WebGpuShaders.import(context, uri, pref, sampler)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.w(e) { "Couldn't import shader" }
                error = e.message ?: e.toString()
            }
        }
    }

    error?.let { message ->
        AlertDialog(
            onDismissRequest = { error = null },
            confirmButton = {
                TextButton(onClick = { error = null }) {
                    Text(androidx.compose.ui.res.stringResource(android.R.string.ok))
                }
            },
            title = { Text(stringResource(MR.strings.image_filter_invalid)) },
            text = {
                SelectionContainer(Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        text = message,
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            },
        )
    }

    return {
        try {
            pickShader.launch(arrayOf("*/*"))
        } catch (e: Exception) {
            context.toast(e.message)
        }
    }
}

@Composable
private fun ExpandButton(expanded: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(
            imageVector = if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
            contentDescription = stringResource(MR.strings.shader_parameters),
        )
    }
}

@Composable
private fun SamplerItem(labelRes: StringResource, defaultName: String, pref: Preference<List<WebGpuShader>>) {
    val context = LocalContext.current
    val shader = pref.collectAsState().value.firstOrNull()
    val pick = rememberShaderPicker(pref, sampler = true)
    val params by produceState(emptyList<ImageFilterWgsl.Param>(), shader?.file) {
        value = shader?.let { WebGpuShaders.params(context, it, sampler = true) }.orEmpty()
    }
    var expanded by rememberSaveable(shader?.file) { mutableStateOf(false) }

    Heading(labelRes)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = HorizontalPadding, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = shader?.name ?: defaultName,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        TextButton(onClick = pick) {
            Text(stringResource(MR.strings.action_choose_shader))
        }
        if (params.isNotEmpty()) ExpandButton(expanded) { expanded = !expanded }
        shader?.let {
            IconButton(onClick = { WebGpuShaders.remove(context, pref, it) }) {
                Icon(imageVector = Icons.Rounded.Delete, contentDescription = stringResource(MR.strings.remove))
            }
        }
    }
    if (shader != null && expanded) ShaderParams(pref, shader, params)
}

@Composable
private fun ShaderList(labelRes: StringResource, pref: Preference<List<WebGpuShader>>) {
    val context = LocalContext.current
    val filters by pref.collectAsState()
    val pick = rememberShaderPicker(pref, sampler = false)

    Heading(labelRes)
    filters.forEachIndexed { index, shader ->
        key(shader.file) {
            val params by produceState(emptyList<ImageFilterWgsl.Param>(), shader.file) {
                value = WebGpuShaders.params(context, shader)
            }
            var expanded by rememberSaveable { mutableStateOf(false) }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = HorizontalPadding, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = shader.name,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                IconButton(onClick = { move(pref, shader, -1) }, enabled = index > 0) {
                    Icon(imageVector = Icons.Rounded.ArrowUpward, contentDescription = stringResource(MR.strings.move_up))
                }
                IconButton(onClick = { move(pref, shader, 1) }, enabled = index < filters.lastIndex) {
                    Icon(
                        imageVector = Icons.Rounded.ArrowDownward,
                        contentDescription = stringResource(MR.strings.move_down),
                    )
                }
                if (params.isNotEmpty()) ExpandButton(expanded) { expanded = !expanded }
                IconButton(onClick = { WebGpuShaders.remove(context, pref, shader) }) {
                    Icon(imageVector = Icons.Rounded.Delete, contentDescription = stringResource(MR.strings.delete))
                }
            }
            if (expanded) ShaderParams(pref, shader, params)
        }
    }
    TextButton(onClick = pick, modifier = Modifier.padding(horizontal = HorizontalPadding - 8.dp)) {
        Icon(imageVector = Icons.Rounded.Add, contentDescription = null)
        Text(text = stringResource(MR.strings.action_add_shader), modifier = Modifier.padding(start = 8.dp))
    }
}

/** Moves [shader] by [offset] in the run order, as the preference holds it now. */
private fun move(pref: Preference<List<WebGpuShader>>, shader: WebGpuShader, offset: Int) {
    val current = pref.get().toMutableList()
    val from = current.indexOfFirst { it.file == shader.file }
    val to = from + offset
    if (from < 0 || to !in current.indices) return
    current.add(to, current.removeAt(from))
    pref.set(current)
}

private const val SLIDER_POSITIONS = 100

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ShaderParams(
    pref: Preference<List<WebGpuShader>>,
    shader: WebGpuShader,
    params: List<ImageFilterWgsl.Param>,
) {
    val format = remember { NumberFormat.getNumberInstance().apply { maximumFractionDigits = 3 } }
    params.forEach { param ->
        key(param.name) {
            val value = shader.values[param.name] ?: param.default
            val integer = param.type != ImageFilterWgsl.ParamType.Float

            // The default is stored as no value, so a later default in the file takes over.
            fun set(new: Float?) = WebGpuShaders.setValue(pref, shader, param.name, new?.takeIf { it != param.default })

            val min = param.minimum
            val max = param.maximum
            val title = param.name
            val meta = if (min != null && max != null) {
                stringResource(
                    MR.strings.shader_param_range,
                    format.format(min),
                    format.format(max),
                    format.format(param.default),
                )
            } else {
                stringResource(MR.strings.shader_param_default, format.format(param.default))
            }
            val subtitle = listOf(param.description, meta).filter { it.isNotEmpty() }.joinToString("\n")

            Row(verticalAlignment = Alignment.CenterVertically) {
                val itemModifier = Modifier
                    .weight(1f)
                    .padding(start = HorizontalPadding, top = 8.dp)
                if (param.type == ImageFilterWgsl.ParamType.Bool) {
                    val checked = value != 0f
                    Row(
                        modifier = itemModifier.toggleable(
                            value = checked,
                            role = Role.Checkbox,
                            onValueChange = { set(if (it) 1f else 0f) },
                        ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(text = title, style = MaterialTheme.typography.bodyMedium)
                            if (param.description.isNotEmpty()) {
                                Text(text = param.description, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        Checkbox(checked = checked, onCheckedChange = null)
                    }
                } else if (param.type == ImageFilterWgsl.ParamType.Enum) {
                    Column(itemModifier) {
                        Text(text = title, style = MaterialTheme.typography.bodyMedium)
                        if (param.description.isNotEmpty()) {
                            Text(text = param.description, style = MaterialTheme.typography.bodySmall)
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            param.options.forEachIndexed { i, option ->
                                FilterChip(
                                    selected = value.roundToInt() == i,
                                    onClick = { set(i.toFloat()) },
                                    label = { Text(option) },
                                )
                            }
                        }
                    }
                } else if (min != null && max != null && max > min) {
                    val span = max - min
                    val positions = if (integer && span <= SLIDER_POSITIONS) span.toInt() else SLIDER_POSITIONS
                    val position = ((value - min) / span * positions).roundToInt().coerceIn(0, positions)
                    Column(itemModifier) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = title,
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Text(text = format.format(value), style = MaterialTheme.typography.bodyMedium)
                        }
                        Text(text = subtitle, style = MaterialTheme.typography.bodySmall)
                        Slider(
                            value = position.toFloat(),
                            onValueChange = {
                                val new = min + span * it.roundToInt() / positions
                                set(if (integer) new.roundToInt().toFloat() else new)
                            },
                            valueRange = 0f..positions.toFloat(),
                            steps = if (positions < SLIDER_POSITIONS) positions - 1 else 0,
                        )
                    }
                } else {
                    var text by remember(value) { mutableStateOf(format.format(value)) }
                    OutlinedTextField(
                        value = text,
                        onValueChange = { new ->
                            text = new
                            val parsed = runCatching { format.parse(new)?.toFloat() }.getOrNull()
                            if (parsed != null && parsed.isFinite()) {
                                set(if (integer) parsed.roundToInt().toFloat() else parsed)
                            }
                        },
                        label = { Text(title) },
                        supportingText = { Text(subtitle) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = itemModifier,
                    )
                }
                IconButton(
                    onClick = { set(null) },
                    enabled = param.name in shader.values,
                    modifier = Modifier.padding(end = 4.dp),
                ) {
                    Icon(imageVector = Icons.Rounded.Refresh, contentDescription = stringResource(MR.strings.reset))
                }
            }
        }
    }
}
