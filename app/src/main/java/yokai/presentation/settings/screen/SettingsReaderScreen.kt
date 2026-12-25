package yokai.presentation.settings.screen

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import dev.icerock.moko.resources.StringResource
import dev.icerock.moko.resources.compose.pluralStringResource
import dev.icerock.moko.resources.compose.stringResource
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.core.storage.preference.collectAsState
import eu.kanade.tachiyomi.data.preference.PreferenceValues
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.ui.reader.settings.OrientationType
import eu.kanade.tachiyomi.ui.reader.settings.PageLayout
import eu.kanade.tachiyomi.ui.reader.settings.ReaderBackgroundColor
import eu.kanade.tachiyomi.ui.reader.settings.ReaderBottomButton
import eu.kanade.tachiyomi.ui.reader.settings.ReadingModeType
import eu.kanade.tachiyomi.ui.reader.viewer.ViewerNavigation
import eu.kanade.tachiyomi.util.system.DeviceUtil
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableMap
import uy.kohesive.injekt.injectLazy
import yokai.domain.ui.settings.ReaderPreferences
import yokai.domain.ui.settings.ReaderPreferences.CutoutBehaviour
import yokai.domain.ui.settings.ReaderPreferences.LandscapeCutoutBehaviour
import yokai.i18n.MR
import yokai.presentation.component.preference.Preference
import yokai.presentation.settings.ComposableSettings

object SettingsReaderScreen : ComposableSettings() {

    private fun readResolve() = SettingsReaderScreen

    override val useLegacyStyle = true

    @ReadOnlyComposable
    @Composable
    override fun getTitleRes(): StringResource = MR.strings.reader

    @Composable
    override fun getPreferences(): List<Preference> {
        val activity = LocalContext.current as? Activity
        val preferences: PreferencesHelper by injectLazy()
        val readerPreferences: ReaderPreferences by injectLazy()
        val cutoutSupport = remember { DeviceUtil.hasCutout(activity) }

        return listOf(
            getGeneralGroup(preferences),
            getDisplayGroup(preferences, readerPreferences, cutoutSupport),
            getReadingGroup(preferences),
            Preference.PreferenceGroup(
                title = stringResource(MR.strings.pref_auto_scroll),
                preferenceItems = persistentListOf(
                    Preference.PreferenceItem.SwitchPreference(
                        pref = readerPreferences.autoScroll(),
                        title = stringResource(MR.strings.pref_auto_scroll_controls),
                        subtitle = stringResource(MR.strings.pref_auto_scroll_controls_summary),
                    ),
                ),
            ),
            getPagedGroup(preferences, readerPreferences, cutoutSupport),
            getLongStripGroup(preferences, readerPreferences),
            getNavigationGroup(preferences),
            Preference.PreferenceGroup(
                title = stringResource(MR.strings.actions),
                preferenceItems = persistentListOf(
                    Preference.PreferenceItem.SwitchPreference(
                        pref = preferences.readWithLongTap(),
                        title = stringResource(MR.strings.show_on_long_press),
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        pref = preferences.folderPerManga(),
                        title = stringResource(MR.strings.save_pages_separately),
                        subtitle = stringResource(MR.strings.create_folders_by_manga_title),
                    ),
                ),
            ),
        )
    }

    @Composable
    private fun getGeneralGroup(preferences: PreferencesHelper): Preference.PreferenceGroup {
        val preloadSummary = stringResource(MR.strings.amount_of_pages_to_preload)
        val displayOptions = stringResource(MR.strings.display_options)

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.general),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.ListPreference(
                    pref = preferences.defaultReadingMode(),
                    title = stringResource(MR.strings.default_reading_mode),
                    entries = readingModes.associate { it.flagValue to stringResource(it.stringRes) }.toImmutableMap(),
                ),
                Preference.PreferenceItem.ListPreference(
                    pref = preferences.doubleTapAnimSpeed(),
                    title = stringResource(MR.strings.double_tap_anim_speed),
                    entries = persistentMapOf(
                        // using a value of 0 breaks the image viewer, so min is 1
                        1 to stringResource(MR.strings.no_animation),
                        250 to stringResource(MR.strings.fast),
                        500 to stringResource(MR.strings.normal),
                    ),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    pref = preferences.pageTransitions(),
                    title = stringResource(MR.strings.animate_page_transitions),
                ),
                Preference.PreferenceItem.ListPreference(
                    pref = preferences.preloadSize(),
                    title = stringResource(MR.strings.page_preload_amount),
                    subtitleProvider = { _, _ -> preloadSummary },
                    entries = PreloadSizes
                        .associateWith { pluralStringResource(MR.plurals.pages_plural, it, it) }
                        .toImmutableMap(),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    pref = preferences.preloadOnlyOnWifi(),
                    title = stringResource(MR.strings.preload_only_on_wifi),
                    subtitle = stringResource(MR.strings.preload_only_on_wifi_summary),
                ),
                Preference.PreferenceItem.MultiSelectListPreference(
                    pref = preferences.readerBottomButtons(),
                    title = stringResource(MR.strings.display_buttons_bottom_reader),
                    subtitleProvider = { selected, entries ->
                        (entries.filterKeys { it in selected }.values + displayOptions).joinToString()
                    },
                    entries = ReaderBottomButton.entries
                        .associate { it.value to stringResource(it.stringRes) }
                        .toImmutableMap(),
                    alwaysSelectedEntry = displayOptions,
                ),
                Preference.PreferenceItem.InfoPreference(stringResource(MR.strings.certain_buttons_can_be_found)),
            ),
        )
    }

    @Composable
    private fun getDisplayGroup(
        preferences: PreferencesHelper,
        readerPreferences: ReaderPreferences,
        cutoutSupport: DeviceUtil.CutoutSupport,
    ): Preference.PreferenceGroup {
        val context = LocalContext.current
        val fullscreenPref = remember { preferences.fullscreen() }
        val fullscreen by fullscreenPref.collectAsState()
        val showCutoutOptions = fullscreen && cutoutSupport >= DeviceUtil.CutoutSupport.MODERN

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.display),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.ListPreference(
                    pref = preferences.defaultOrientationType(),
                    title = stringResource(MR.strings.default_orientation),
                    entries = OrientationType.entries.drop(1)
                        .associate { it.flagValue to stringResource(it.stringRes) }
                        .toImmutableMap(),
                ),
                Preference.PreferenceItem.ListPreference(
                    pref = preferences.readerTheme(),
                    title = stringResource(MR.strings.background_color),
                    entries = ReaderBackgroundColor.entries
                        .associate { it.prefValue to stringResource(it.longStringRes ?: it.stringRes) }
                        .toImmutableMap(),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    pref = fullscreenPref,
                    title = stringResource(MR.strings.fullscreen),
                ),
                // FIXME: Transition from reader to homepage is broken when cutout short is disabled
                Preference.PreferenceItem.SwitchPreference(
                    pref = readerPreferences.cutoutShort(),
                    title = stringResource(MR.strings.pref_cutout_short),
                    enabled = showCutoutOptions,
                    isBeta = true,
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.pref_legacy_cutout),
                    subtitle = stringResource(MR.strings.pref_legacy_cutout_info),
                    enabled = DeviceUtil.isVivo && cutoutSupport == DeviceUtil.CutoutSupport.LEGACY,
                    isBeta = true,
                    onClick = {
                        context.startActivity(
                            Intent().setComponent(
                                ComponentName(
                                    "com.android.settings",
                                    "com.vivo.settings.display.FullScreenDisplayActivity",
                                ),
                            ),
                        )
                    },
                ),
                Preference.PreferenceItem.ListPreference(
                    pref = readerPreferences.landscapeCutoutBehavior(),
                    title = "${stringResource(MR.strings.cutout_area_behavior)} " +
                        "(${stringResource(MR.strings.landscape)})",
                    enabled = showCutoutOptions,
                    entries = LandscapeCutoutBehaviour.entries
                        .associateWith { stringResource(it.titleResId) }
                        .toImmutableMap(),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    pref = preferences.keepScreenOn(),
                    title = stringResource(MR.strings.keep_screen_on),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    pref = preferences.showPageNumber(),
                    title = stringResource(MR.strings.show_page_number),
                ),
            ),
        )
    }

    @Composable
    private fun getReadingGroup(preferences: PreferencesHelper): Preference.PreferenceGroup {
        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.reading),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.SwitchPreference(
                    pref = preferences.skipRead(),
                    title = stringResource(MR.strings.skip_read_chapters),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    pref = preferences.skipFiltered(),
                    title = stringResource(MR.strings.skip_filtered_chapters),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    pref = preferences.skipDupe(),
                    title = stringResource(MR.strings.skip_dupe_chapters),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    pref = preferences.alwaysShowChapterTransition(),
                    title = stringResource(MR.strings.always_show_chapter_transition),
                    subtitle = stringResource(MR.strings.if_disabled_transition_will_skip),
                ),
            ),
        )
    }

    @Composable
    private fun getPagedGroup(
        preferences: PreferencesHelper,
        readerPreferences: ReaderPreferences,
        cutoutSupport: DeviceUtil.CutoutSupport,
    ): Preference.PreferenceGroup {
        val imageScaleTypePref = remember { preferences.imageScaleType() }
        val pageLayoutPref = remember { preferences.pageLayout() }
        val imageScaleType by imageScaleTypePref.collectAsState()
        val pageLayout by pageLayoutPref.collectAsState()
        val pageFlashSummary = stringResource(MR.strings.page_flash_summary)

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.paged),
            preferenceItems = buildList {
                add(
                    Preference.PreferenceItem.ListPreference(
                        pref = preferences.navigationModePager(),
                        title = stringResource(MR.strings.tap_zones),
                        entries = tapZoneEntries(),
                    ),
                )
                add(
                    Preference.PreferenceItem.ListPreference(
                        pref = preferences.pagerNavInverted(),
                        title = stringResource(MR.strings.invert_tapping),
                        entries = invertTappingEntries(),
                    ),
                )
                add(
                    Preference.PreferenceItem.ListPreference(
                        pref = imageScaleTypePref,
                        title = stringResource(MR.strings.scale_type),
                        entries = persistentMapOf(
                            FIT_SCREEN to stringResource(MR.strings.fit_screen),
                            2 to stringResource(MR.strings.stretch),
                            3 to stringResource(MR.strings.fit_width),
                            4 to stringResource(MR.strings.fit_height),
                            5 to stringResource(MR.strings.original_size),
                            6 to stringResource(MR.strings.smart_fit),
                        ),
                    ),
                )
                add(
                    Preference.PreferenceItem.ListPreference(
                        pref = readerPreferences.pagerCutoutBehavior(),
                        title = stringResource(MR.strings.cutout_area_behavior),
                        enabled = cutoutSupport >= DeviceUtil.CutoutSupport.LEGACY,
                        entries = CutoutBehaviour.entries
                            .associateWith { stringResource(it.titleResId) }
                            .toImmutableMap(),
                    ),
                )
                add(
                    Preference.PreferenceItem.SwitchPreference(
                        pref = preferences.landscapeZoom(),
                        title = stringResource(MR.strings.zoom_double_page_spreads),
                        enabled = imageScaleType == FIT_SCREEN,
                    ),
                )
                add(
                    Preference.PreferenceItem.ListPreference(
                        pref = preferences.zoomStart(),
                        title = stringResource(MR.strings.zoom_start_position),
                        entries = persistentMapOf(
                            1 to stringResource(MR.strings.automatic),
                            2 to stringResource(MR.strings.left),
                            3 to stringResource(MR.strings.right),
                            4 to stringResource(MR.strings.center),
                        ),
                    ),
                )
                add(
                    Preference.PreferenceItem.SwitchPreference(
                        pref = preferences.cropBorders(),
                        title = stringResource(MR.strings.crop_borders),
                    ),
                )
                add(
                    Preference.PreferenceItem.SwitchPreference(
                        pref = preferences.navigateToPan(),
                        title = stringResource(MR.strings.navigate_pan),
                    ),
                )
                add(
                    Preference.PreferenceItem.ListPreference(
                        pref = preferences.pageFlashMode(),
                        title = stringResource(MR.strings.page_flash),
                        subtitleProvider = { _, _ -> pageFlashSummary },
                        entries = persistentMapOf(
                            0 to stringResource(MR.strings.disabled),
                            1 to stringResource(MR.strings.page_flash_white),
                            2 to stringResource(MR.strings.page_flash_black),
                            3 to stringResource(MR.strings.page_flash_white_then_black),
                        ),
                    ),
                )
                add(
                    Preference.PreferenceItem.ListPreference(
                        pref = pageLayoutPref,
                        title = stringResource(MR.strings.page_layout),
                        isBeta = true,
                        entries = PageLayout.entries
                            .associate { it.value to stringResource(it.fullStringRes) }
                            .toImmutableMap(),
                    ),
                )
                if (pageLayout == PageLayout.AUTOMATIC.value) {
                    add(Preference.PreferenceItem.InfoPreference(stringResource(MR.strings.automatic_can_still_switch)))
                }
                add(
                    Preference.PreferenceItem.SwitchPreference(
                        pref = preferences.automaticSplitsPage(),
                        title = stringResource(MR.strings.split_double_pages_portrait),
                        enabled = pageLayout == PageLayout.AUTOMATIC.value,
                    ),
                )
                add(
                    Preference.PreferenceItem.SwitchPreference(
                        pref = preferences.invertDoublePages(),
                        title = stringResource(MR.strings.invert_double_pages),
                        enabled = pageLayout != PageLayout.SINGLE_PAGE.value,
                    ),
                )
            }.toImmutableList(),
        )
    }

    @Composable
    private fun getLongStripGroup(
        preferences: PreferencesHelper,
        readerPreferences: ReaderPreferences,
    ): Preference.PreferenceGroup {
        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.long_strip),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.ListPreference(
                    pref = preferences.navigationModeWebtoon(),
                    title = stringResource(MR.strings.tap_zones),
                    entries = tapZoneEntries(),
                ),
                Preference.PreferenceItem.ListPreference(
                    pref = preferences.webtoonNavInverted(),
                    title = stringResource(MR.strings.invert_tapping),
                    entries = invertTappingEntries(),
                ),
                Preference.PreferenceItem.ListPreference(
                    pref = preferences.webtoonReaderHideThreshold(),
                    title = stringResource(MR.strings.pref_hide_threshold),
                    entries = PreferenceValues.ReaderHideThreshold.entries
                        .associateWith { stringResource(it.titleResId) }
                        .toImmutableMap(),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    pref = preferences.cropBordersWebtoon(),
                    title = stringResource(MR.strings.crop_borders),
                ),
                Preference.PreferenceItem.ListPreference(
                    pref = preferences.webtoonSidePadding(),
                    title = stringResource(MR.strings.pref_long_strip_side_padding),
                    entries = persistentMapOf(
                        0 to stringResource(MR.strings.long_strip_side_padding_0),
                        5 to stringResource(MR.strings.long_strip_side_padding_5),
                        10 to stringResource(MR.strings.long_strip_side_padding_10),
                        15 to stringResource(MR.strings.long_strip_side_padding_15),
                        20 to stringResource(MR.strings.long_strip_side_padding_20),
                        25 to stringResource(MR.strings.long_strip_side_padding_25),
                    ),
                ),
                Preference.PreferenceItem.ListPreference(
                    pref = preferences.webtoonPageLayout(),
                    title = stringResource(MR.strings.page_layout),
                    entries = listOf(PageLayout.SINGLE_PAGE, PageLayout.SPLIT_PAGES)
                        .associate { it.webtoonValue to stringResource(it.fullStringRes) }
                        .toImmutableMap(),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    pref = preferences.webtoonInvertDoublePages(),
                    title = stringResource(MR.strings.invert_double_pages),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    pref = preferences.webtoonEnableZoomOut(),
                    title = stringResource(MR.strings.enable_zoom_out),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    pref = readerPreferences.webtoonDoubleTapZoomEnabled(),
                    title = stringResource(MR.strings.pref_double_tap_zoom),
                ),
            ),
        )
    }

    @Composable
    private fun getNavigationGroup(preferences: PreferencesHelper): Preference.PreferenceGroup {
        val volumeKeysPref = remember { preferences.readWithVolumeKeys() }
        val seekbarModesPref = remember { preferences.readerVerticalSeekbarModes() }
        val volumeKeys by volumeKeysPref.collectAsState()
        val seekbarModes by seekbarModesPref.collectAsState()

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.navigation),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.SwitchPreference(
                    pref = volumeKeysPref,
                    title = stringResource(MR.strings.volume_keys),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    pref = preferences.readWithVolumeKeysInverted(),
                    title = stringResource(MR.strings.invert_volume_keys),
                    enabled = volumeKeys,
                ),
                Preference.PreferenceItem.MultiSelectListPreference(
                    pref = seekbarModesPref,
                    title = stringResource(MR.strings.vertical_seekbar),
                    subtitleProvider = { selected, entries ->
                        entries.filterKeys { it in selected }.values.joinToString()
                    },
                    entries = readingModes
                        .associate { it.prefValue.toString() to stringResource(it.stringRes) }
                        .toImmutableMap(),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    pref = preferences.readerVerticalSeekbarDockLeft(),
                    title = stringResource(MR.strings.vertical_seekbar_dock_left),
                    enabled = seekbarModes.isNotEmpty(),
                ),
                Preference.PreferenceItem.ListPreference(
                    pref = preferences.readerVerticalSeekbarHeightPercent(),
                    title = stringResource(MR.strings.vertical_seekbar_height),
                    enabled = seekbarModes.isNotEmpty(),
                    entries = (65..100 step 5).associateWith { "$it%" }.toImmutableMap(),
                ),
            ),
        )
    }

    @Composable
    @ReadOnlyComposable
    private fun tapZoneEntries(): ImmutableMap<Int, String> =
        stringArrayResource(R.array.reader_nav).withIndex().associate { it.index to it.value }.toImmutableMap()

    @Composable
    private fun invertTappingEntries(): ImmutableMap<ViewerNavigation.TappingInvertMode, String> = persistentMapOf(
        ViewerNavigation.TappingInvertMode.NONE to stringResource(MR.strings.none),
        ViewerNavigation.TappingInvertMode.HORIZONTAL to stringResource(MR.strings.horizontally),
        ViewerNavigation.TappingInvertMode.VERTICAL to stringResource(MR.strings.vertically),
        ViewerNavigation.TappingInvertMode.BOTH to stringResource(MR.strings.both_axes),
    )
}

private const val FIT_SCREEN = 1
private val PreloadSizes = listOf(4, 6, 8, 10, 12, 14, 16, 20)
private val readingModes = ReadingModeType.entries.filter { it != ReadingModeType.DEFAULT }
