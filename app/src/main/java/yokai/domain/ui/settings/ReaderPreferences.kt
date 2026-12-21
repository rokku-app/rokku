package yokai.domain.ui.settings

import dev.icerock.moko.resources.StringResource
import eu.kanade.tachiyomi.BuildConfig
import eu.kanade.tachiyomi.core.preference.PreferenceStore
import eu.kanade.tachiyomi.core.preference.getEnum
import eu.kanade.tachiyomi.data.preference.PreferenceKeys
import eu.kanade.tachiyomi.ui.reader.viewer.pager.PagerConfig
import eu.kanade.tachiyomi.ui.reader.viewer.webgpu.WebGpuShader
import eu.kanade.tachiyomi.ui.reader.viewer.webgpu.WebGpuShaders
import yokai.i18n.MR

class ReaderPreferences(private val preferenceStore: PreferenceStore) {
    fun cutoutShort() = preferenceStore.getBoolean("cutout_short", true)

    fun pagerCutoutBehavior() = preferenceStore.getEnum(PreferenceKeys.pagerCutoutBehavior, CutoutBehaviour.IGNORE)

    fun landscapeCutoutBehavior() = preferenceStore.getEnum("landscape_cutout_behavior", LandscapeCutoutBehaviour.HIDE)

    enum class CutoutBehaviour(val titleResId: StringResource) {
        HIDE(MR.strings.pad_cutout_areas), // Similar to CUTOUT_MODE_NEVER / J2K's pad
        SHOW(MR.strings.start_past_cutout), // Similar to CUTOUT_MODE_SHORT_EDGES / J2K's start past
        IGNORE(MR.strings.cutout_ignore), // Similar to CUTOUT_MODE_DEFAULT / J2K's ignore
        ;

        companion object {
            fun migrate(oldValue: Int) =
                when (oldValue) {
                    PagerConfig.CUTOUT_PAD -> CutoutBehaviour.HIDE
                    PagerConfig.CUTOUT_IGNORE -> CutoutBehaviour.IGNORE
                    else -> CutoutBehaviour.SHOW
                }
        }
    }

    enum class LandscapeCutoutBehaviour(val titleResId: StringResource) {
        HIDE(MR.strings.pad_cutout_areas), // Similar to CUTOUT_MODE_NEVER / J2K's pad
        DEFAULT(MR.strings.cutout_ignore), // Similar to CUTOUT_MODE_SHORT_EDGES / J2K's ignore
        ;

        companion object {
            fun migrate(oldValue: Int) =
                when (oldValue) {
                    0 -> LandscapeCutoutBehaviour.HIDE
                    else -> LandscapeCutoutBehaviour.DEFAULT
                }
        }
    }

    fun pageTransitionEffect() = preferenceStore.getInt("page_transition_effect", 0)

    fun pageTransitionSpeed() = preferenceStore.getInt("page_transition_speed", 0)

    fun webtoonDoubleTapZoomEnabled() = preferenceStore.getBoolean("pref_enable_double_tap_zoom_webtoon", true)

    fun debugMode() = preferenceStore.getBoolean("pref_enable_reader_debug_mode", BuildConfig.DEBUG)

    fun autoScroll() = preferenceStore.getBoolean("pref_reader_auto_scroll", false)

    fun autoScrollInterval() = preferenceStore.getInt("pref_reader_auto_scroll_interval", 8)

    fun dualPageView() = preferenceStore.getEnum("pref_dual_page_view", DualPageView.NEVER)

    fun transitionAnimation() = preferenceStore.getEnum("webgpu_transition_animation", TransitionAnimation.BASIC)

    fun transitionAnimationDual() =
        preferenceStore.getEnum("webgpu_dual_transition_animation", TransitionAnimation.BASIC)

    fun cutoutMode() = preferenceStore.getEnum("webgpu_cutout_mode", CutoutMode.AVOID)

    fun cutoutModeDual() = preferenceStore.getEnum("webgpu_dual_cutout_mode", CutoutMode.IGNORE)

    fun continuousMinWidth() = preferenceStore.getInt("webgpu_continuous_minwidth", 100)

    fun continuousGap() = preferenceStore.getInt("webgpu_continuous_gap", 10)

    fun fastRenderingOnly() = preferenceStore.getBoolean("webgpu_fast_rendering_only", false)

    fun holdUntilFinal() = preferenceStore.getBoolean("webgpu_hold_until_final", false)

    fun cropInsteadOfZoom() = preferenceStore.getBoolean("webgpu_crop_instead_of_zoom", false)

    fun disableDoubleTapGestures() = preferenceStore.getBoolean("webgpu_disable_double_tap_gestures", false)

    /** In run order. */
    fun imageFilters() = shaders("webgpu_image_filters")

    /** In run order. */
    fun tileFilters() = shaders("webgpu_tile_filters")

    /** At most one; none for the default. */
    fun upscaler() = shaders("webgpu_upscaler")

    /** At most one; none for the default. */
    fun downscaler() = shaders("webgpu_downscaler")

    private fun shaders(key: String) =
        preferenceStore.getObject<List<WebGpuShader>>(
            key,
            emptyList(),
            WebGpuShaders::serialize,
            WebGpuShaders::deserialize,
        )

    enum class TransitionAnimation(val titleRes: StringResource) {
        BASIC(MR.strings.transition_animation_basic),
        FLIP(MR.strings.transition_animation_flip),
        FLIP_LEFT(MR.strings.transition_animation_flip_left),
        FLIP_RIGHT(MR.strings.transition_animation_flip_right),
        STACK_LEFT(MR.strings.transition_animation_stack_left),
        STACK_RIGHT(MR.strings.transition_animation_stack_right),
        STACK_UP(MR.strings.transition_animation_stack_up),
        STACK_DOWN(MR.strings.transition_animation_stack_down),
        SPHERE(MR.strings.transition_animation_sphere),
        CUBE_INSIDE(MR.strings.transition_animation_cube_inside),
        CUBE_OUTSIDE(MR.strings.transition_animation_cube_outside),
        FADE(MR.strings.transition_animation_fade),
        FADE_WHITE(MR.strings.transition_animation_fade_white),
        NONE(MR.strings.transition_animation_none),
    }

    enum class CutoutMode(val titleRes: StringResource) {
        IGNORE(MR.strings.cutout_mode_ignore),
        AVOID(MR.strings.cutout_mode_avoid),
        SHIFT(MR.strings.cutout_mode_shift),
    }

    enum class DualPageView(val titleRes: StringResource) {
        NEVER(MR.strings.dual_page_view_never),
        ALWAYS(MR.strings.dual_page_view_always),
        WIDE(MR.strings.dual_page_view_wide),
    }

    companion object {
        val AUTO_SCROLL_INTERVALS = 1..30
    }
}
