package eu.kanade.tachiyomi.ui.reader.viewer.webgpu

import eu.kanade.tachiyomi.core.preference.Preference
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.ui.reader.settings.ReaderBackgroundColor
import eu.kanade.tachiyomi.ui.reader.viewer.ViewerNavigation
import eu.kanade.tachiyomi.ui.reader.viewer.navigation.DisabledNavigation
import eu.kanade.tachiyomi.ui.reader.viewer.navigation.EdgeNavigation
import eu.kanade.tachiyomi.ui.reader.viewer.navigation.KindlishNavigation
import eu.kanade.tachiyomi.ui.reader.viewer.navigation.LNavigation
import eu.kanade.tachiyomi.ui.reader.viewer.navigation.RightAndLeftNavigation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import yokai.domain.ui.settings.ReaderPreferences

enum class ZoomStartPosition { LEFT, RIGHT, CENTER }

/** The reader's own scale types, as stored in [PreferencesHelper.imageScaleType]. */
enum class ScaleType {
    FIT_SCREEN,
    STRETCH,
    FIT_WIDTH,
    FIT_HEIGHT,
    ORIGINAL_SIZE,
    SMART_FIT,
    ;

    companion object {
        fun fromPreference(value: Int): ScaleType = entries.getOrElse(value - 1) { FIT_SCREEN }
    }
}

/**
 * Settings every paged viewer uses, which the WebGPU viewers read from the same preferences as the
 * standard ones, so one choice applies to both.
 */
data class PagedSettings(
    val page: Page,
    val navigateToPan: Boolean,
) {
    data class Page(
        val imageScaleType: ScaleType,
        val zoomStart: Int,
        val cropBorders: Boolean,
        val landscapeZoom: Boolean,
    )
}

data class NavigationSettings(
    val mode: Int,
    val tappingInverted: ViewerNavigation.TappingInvertMode,
)

data class LongStripSettings(
    val cropBorders: Boolean,
    val zoomOutDisabled: Boolean,
)

data class GeneralSettings(
    val theme: Int,
    val alwaysShowChapterTransition: Boolean,
    val longTapEnabled: Boolean,
) {
    /** The page's own background color, rather than one the reader picks. */
    val automaticBackground: Boolean
        get() = ReaderBackgroundColor.fromPreference(theme).isSmartColor
}

/**
 * The preferences the WebGPU viewers read, as state that follows them.
 */
class WebGpuReaderSettings(
    scope: CoroutineScope,
    private val preferences: PreferencesHelper = Injekt.get(),
    readerPreferences: ReaderPreferences = Injekt.get(),
) {
    val paged: StateFlow<PagedSettings> = combine(
        listOf<Flow<Any>>(
            preferences.imageScaleType().changes(),
            preferences.zoomStart().changes(),
            preferences.cropBorders().changes(),
            preferences.landscapeZoom().changes(),
            preferences.navigateToPan().changes(),
        ),
    ) { values ->
        PagedSettings(
            page = PagedSettings.Page(
                imageScaleType = ScaleType.fromPreference(values[0] as Int),
                zoomStart = values[1] as Int,
                cropBorders = values[2] as Boolean,
                landscapeZoom = values[3] as Boolean,
            ),
            navigateToPan = values[4] as Boolean,
        )
    }.state(scope) {
        PagedSettings(
            page = PagedSettings.Page(
                imageScaleType = ScaleType.fromPreference(preferences.imageScaleType().get()),
                zoomStart = preferences.zoomStart().get(),
                cropBorders = preferences.cropBorders().get(),
                landscapeZoom = preferences.landscapeZoom().get(),
            ),
            navigateToPan = preferences.navigateToPan().get(),
        )
    }

    /** The tap zones the standard pager uses, or for [longStrip] the ones the standard long strip uses. */
    fun navigation(scope: CoroutineScope, longStrip: Boolean): StateFlow<NavigationSettings> {
        val mode = if (longStrip) preferences.navigationModeWebtoon() else preferences.navigationModePager()
        val inverted = if (longStrip) preferences.webtoonNavInverted() else preferences.pagerNavInverted()
        return combine(mode.changes(), inverted.changes(), ::NavigationSettings)
            .state(scope) { NavigationSettings(mode.get(), inverted.get()) }
    }

    val longStrip: StateFlow<LongStripSettings> = combine(
        preferences.cropBordersWebtoon().changes(),
        preferences.webtoonEnableZoomOut().changes(),
    ) { cropBorders, zoomOut ->
        LongStripSettings(cropBorders = cropBorders, zoomOutDisabled = !zoomOut)
    }.state(scope) {
        LongStripSettings(
            cropBorders = preferences.cropBordersWebtoon().get(),
            zoomOutDisabled = !preferences.webtoonEnableZoomOut().get(),
        )
    }

    val general: StateFlow<GeneralSettings> = combine(
        preferences.readerTheme().changes(),
        preferences.alwaysShowChapterTransition().changes(),
        preferences.readWithLongTap().changes(),
    ) { theme, transition, longTap ->
        GeneralSettings(theme = theme, alwaysShowChapterTransition = transition, longTapEnabled = longTap)
    }.state(scope) {
        GeneralSettings(
            theme = preferences.readerTheme().get(),
            alwaysShowChapterTransition = preferences.alwaysShowChapterTransition().get(),
            longTapEnabled = preferences.readWithLongTap().get(),
        )
    }

    private val commonPrefs = with(readerPreferences) {
        listOf(
            disableDoubleTapGestures(),
            fastRenderingOnly(),
            holdUntilFinal(),
            imageFilters(),
            tileFilters(),
            upscaler(),
            downscaler(),
        )
    }

    private fun common(readerPreferences: ReaderPreferences) = with(readerPreferences) {
        WebGpuSettings(
            doubleTapGesturesDisabled = disableDoubleTapGestures().get(),
            fastRenderingOnly = fastRenderingOnly().get(),
            holdUntilFinal = holdUntilFinal().get(),
            imageFilters = imageFilters().get(),
            tileFilters = tileFilters().get(),
            upscaler = upscaler().get().firstOrNull(),
            downscaler = downscaler().get().firstOrNull(),
        )
    }

    val webgpuPaged: StateFlow<WebGpuPagedSettings> = with(readerPreferences) {
        settings(
            scope,
            listOf(
                dualPageView(),
                transitionAnimation(),
                transitionAnimationDual(),
                cutoutMode(),
                cutoutModeDual(),
                cropInsteadOfZoom(),
            ) + commonPrefs,
        ) {
            WebGpuPagedSettings(
                page = WebGpuPagedSettings.Page(
                    dualPageView = dualPageView().get(),
                    transitionAnimation = transitionAnimation().get(),
                    transitionAnimationDual = transitionAnimationDual().get(),
                    cutoutMode = cutoutMode().get(),
                    cutoutModeDual = cutoutModeDual().get(),
                    cropInsteadOfZoom = cropInsteadOfZoom().get(),
                ),
                common = common(this),
            )
        }
    }

    val webgpuLongStrip: StateFlow<WebGpuLongStripSettings> = with(readerPreferences) {
        settings(scope, listOf(continuousMinWidth(), continuousGap()) + commonPrefs) {
            WebGpuLongStripSettings(
                page = WebGpuLongStripSettings.Page(
                    continuousMinWidth = continuousMinWidth().get(),
                    continuousGap = continuousGap().get(),
                ),
                common = common(this),
            )
        }
    }

    /** Tap zones for [isVertical] viewers, as the standard viewers pick them. */
    fun navigator(settings: NavigationSettings, isVertical: Boolean): ViewerNavigation {
        val default = { if (isVertical) LNavigation() else RightAndLeftNavigation() }
        return when (settings.mode) {
            1 -> LNavigation()
            2 -> KindlishNavigation()
            3 -> EdgeNavigation()
            4 -> RightAndLeftNavigation()
            5 -> DisabledNavigation()
            else -> default()
        }.also { it.invertMode = settings.tappingInverted }
    }

    private fun <T> Flow<T>.state(scope: CoroutineScope, initial: () -> T): StateFlow<T> =
        stateIn(scope, SharingStarted.Eagerly, initial())

    /** Rebuilt from [prefs] whenever any of them changes. */
    private fun <T> settings(scope: CoroutineScope, prefs: List<Preference<*>>, build: () -> T): StateFlow<T> =
        combine(prefs.map { it.changes() }) { build() }.state(scope, build)
}
