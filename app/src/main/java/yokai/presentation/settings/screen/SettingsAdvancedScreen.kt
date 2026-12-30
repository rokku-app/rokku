package yokai.presentation.settings.screen

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.webkit.WebStorage
import android.webkit.WebView
import android.widget.Toast
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import cafe.adriel.voyager.navigator.LocalNavigator
import co.touchlab.kermit.Logger
import dev.icerock.moko.resources.StringResource
import dev.icerock.moko.resources.compose.stringResource
import eu.kanade.tachiyomi.BuildConfig
import eu.kanade.tachiyomi.core.storage.preference.collectAsState
import eu.kanade.tachiyomi.data.download.DownloadManager
import eu.kanade.tachiyomi.data.download.DownloadProvider
import eu.kanade.tachiyomi.data.library.LibraryUpdateJob
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.extension.installer.ShizukuInstaller
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.NetworkPreferences
import eu.kanade.tachiyomi.network.PREF_DOH_360
import eu.kanade.tachiyomi.network.PREF_DOH_ADGUARD
import eu.kanade.tachiyomi.network.PREF_DOH_ALIDNS
import eu.kanade.tachiyomi.network.PREF_DOH_CLOUDFLARE
import eu.kanade.tachiyomi.network.PREF_DOH_CONTROLD
import eu.kanade.tachiyomi.network.PREF_DOH_DNSPOD
import eu.kanade.tachiyomi.network.PREF_DOH_GOOGLE
import eu.kanade.tachiyomi.network.PREF_DOH_MULLVAD
import eu.kanade.tachiyomi.network.PREF_DOH_NJALLA
import eu.kanade.tachiyomi.network.PREF_DOH_QUAD101
import eu.kanade.tachiyomi.network.PREF_DOH_QUAD9
import eu.kanade.tachiyomi.network.PREF_DOH_SHECAN
import eu.kanade.tachiyomi.source.SourceManager
import eu.kanade.tachiyomi.ui.setting.controllers.database.ClearDatabaseController
import eu.kanade.tachiyomi.ui.setting.controllers.debug.DebugController
import eu.kanade.tachiyomi.util.CrashLogUtil
import eu.kanade.tachiyomi.util.compose.LocalRouter
import eu.kanade.tachiyomi.util.compose.currentOrThrow
import eu.kanade.tachiyomi.util.system.GLUtil
import eu.kanade.tachiyomi.util.system.ImageUtil
import eu.kanade.tachiyomi.util.system.isShizukuInstalled
import eu.kanade.tachiyomi.util.system.launchIO
import eu.kanade.tachiyomi.util.system.localeContext
import eu.kanade.tachiyomi.util.system.openInBrowser
import eu.kanade.tachiyomi.util.system.setDefaultSettings
import eu.kanade.tachiyomi.util.system.toast
import eu.kanade.tachiyomi.util.system.withUIContext
import eu.kanade.tachiyomi.util.system.workManager
import eu.kanade.tachiyomi.util.view.withFadeTransaction
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.Job
import okhttp3.Headers
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import uy.kohesive.injekt.injectLazy
import yokai.domain.base.BasePreferences
import yokai.domain.chapter.interactor.GetChapter
import yokai.domain.extension.interactor.TrustExtension
import yokai.domain.manga.interactor.GetManga
import yokai.domain.source.SourcePreferences
import yokai.domain.ui.settings.ReaderPreferences
import yokai.i18n.MR
import yokai.presentation.component.PreferenceAlertDialog
import yokai.presentation.component.preference.Preference
import yokai.presentation.component.preference.widget.MultiChoiceDialog
import yokai.presentation.settings.ComposableSettings
import yokai.presentation.settings.screen.advanced.StoryBookScreen
import yokai.util.lang.getString
import java.io.File
import android.R as AR
import androidx.compose.ui.res.stringResource as androidStringResource

object SettingsAdvancedScreen : ComposableSettings() {

    private fun readResolve() = SettingsAdvancedScreen

    override val useLegacyStyle = true

    @Composable
    override fun getTitleRes(): StringResource = MR.strings.advanced

    @Composable
    override fun getPreferences(): List<Preference> {
        val preferences: PreferencesHelper by injectLazy()
        val basePreferences: BasePreferences by injectLazy()
        val networkPreferences: NetworkPreferences by injectLazy()
        val isUpdaterEnabled = BuildConfig.INCLUDE_UPDATER

        return buildList {
            add(
                Preference.PreferenceItem.SwitchPreference(
                    pref = basePreferences.crashReport(),
                    title = stringResource(MR.strings.send_crash_report),
                    subtitle = stringResource(MR.strings.helps_fix_bugs),
                ),
            )
            add(getDumpCrashLog())
            add(
                Preference.PreferenceItem.SwitchPreference(
                    pref = networkPreferences.verboseLogging(),
                    title = stringResource(MR.strings.pref_verbose_logging),
                    subtitle = stringResource(MR.strings.pref_verbose_logging_summary),
                ),
            )
            add(getDebugInfo())
            add(getBackgroundActivityGroup())
            if (isUpdaterEnabled) {
                add(getCheckForBeta(preferences))
            }
            add(getDataManagementGroup())
            add(getNetworkGroup(networkPreferences))
            add(getExtensionGroup(basePreferences))
            add(getLibraryGroup(basePreferences))
            add(getReaderGroup(basePreferences))
            add(getLocalSourceGroup())
            if (BuildConfig.FLAVOR == "dev" || BuildConfig.DEBUG || BuildConfig.NIGHTLY) {
                add(getDangerZoneGroup())
            }
        }.toPersistentList()
    }

    @Composable
    private fun getDumpCrashLog(): Preference.PreferenceItem.TextPreference {
        val scope = rememberCoroutineScope()
        val context = LocalContext.current

        return Preference.PreferenceItem.TextPreference(
            title = stringResource(MR.strings.dump_crash_logs),
            subtitle = stringResource(MR.strings.saves_error_logs),
            onClick = {
                scope.launchIO {
                    CrashLogUtil(context.localeContext).dumpLogs()
                }
            },
        )
    }

    @Composable
    private fun getDebugInfo(): Preference.PreferenceItem.TextPreference {
        val router = LocalRouter.currentOrThrow

        return Preference.PreferenceItem.TextPreference(
            title = stringResource(MR.strings.pref_debug_info),
            onClick = {
                router.pushController(DebugController().withFadeTransaction())
            },
        )
    }

    @Composable
    private fun getBackgroundActivityGroup(): Preference.PreferenceGroup {
        val context = LocalContext.current

        val children = buildList {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager?
            if (pm != null) {
                add(
                    Preference.PreferenceItem.TextPreference(
                        title = stringResource(MR.strings.disable_battery_optimization),
                        subtitle = stringResource(MR.strings.disable_if_issues_with_updating),
                        onClick = {
                            val packageName: String = context.packageName
                            if (!pm.isIgnoringBatteryOptimizations(packageName)) {
                                val intent = Intent().apply {
                                    action = Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS
                                    data = "package:$packageName".toUri()
                                }
                                context.startActivity(intent)
                            } else {
                                context.toast(MR.strings.battery_optimization_disabled)
                            }
                        },
                    ),
                )
            }
            add(
                Preference.PreferenceItem.TextPreference(
                    title = "Don't kill my app!",
                    subtitle = stringResource(MR.strings.about_dont_kill_my_app),
                    onClick = {
                        context.openInBrowser("https://dontkillmyapp.com/")
                    },
                ),
            )
        }.toPersistentList()

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.label_background_activity),
            preferenceItems = children,
        )
    }

    @Composable
    private fun getCheckForBeta(preferences: PreferencesHelper): Preference.PreferenceItem.SwitchPreference {
        val pref = preferences.checkForBetas()
        var pendingValue by remember { mutableStateOf<Boolean?>(null) }
        pendingValue?.let { value ->
            ConfirmDialog(
                title = stringResource(MR.strings.warning),
                message = stringResource(
                    if (value) MR.strings.warning_enroll_into_beta else MR.strings.warning_unenroll_from_beta,
                ),
                onDismissRequest = { pendingValue = null },
                onConfirm = { pref.set(value) },
            )
        }

        return Preference.PreferenceItem.SwitchPreference(
            pref = pref,
            title = stringResource(MR.strings.check_for_beta_releases),
            subtitle = stringResource(MR.strings.try_new_features),
            onValueChanged = {
                if (it != BuildConfig.BETA) {
                    pendingValue = it
                    false
                } else {
                    true
                }
            },
        )
    }

    @Composable
    private fun getDataManagementGroup(): Preference.PreferenceGroup {
        // FIXME: Maybe this should be moved to Data and storage?
        val context = LocalContext.current
        val router = LocalRouter.currentOrThrow

        val downloadManager: DownloadManager by injectLazy()

        var showCleanupDialog by remember { mutableStateOf(false) }
        if (showCleanupDialog) {
            MultiChoiceDialog(
                title = stringResource(MR.strings.clean_up_downloaded_chapters),
                values = CleanupOption.entries.toSet(),
                entries = CleanupOption.entries.associateWith { stringResource(it.titleRes) },
                lockedEntries = setOf(CleanupOption.ORPHANED),
                onValuesChange = {
                    context.cleanupDownloads(
                        removeRead = CleanupOption.READ in it,
                        removeNonFavorite = CleanupOption.NOT_IN_LIBRARY in it,
                    )
                },
                onDismissRequest = { showCleanupDialog = false },
            )
        }

        val children = buildList {
            add(
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.force_download_cache_refresh),
                    subtitle = stringResource(MR.strings.force_download_cache_refresh_summary),
                    onClick = { downloadManager.refreshCache() },
                ),
            )
            add(
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.clean_up_downloaded_chapters),
                    subtitle = stringResource(MR.strings.delete_unused_chapters),
                    onClick = { showCleanupDialog = true },
                ),
            )
            add(
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.pref_clear_webview_data),
                    onClick = { context.clearWebViewData() },
                ),
            )
            add(
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.clear_database),
                    subtitle = stringResource(MR.strings.clear_database_summary),
                    onClick = { router.pushController(ClearDatabaseController().withFadeTransaction()) },
                ),
            )
        }.toPersistentList()

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.data_management),
            preferenceItems = children,
        )
    }

    @OptIn(DelicateCoroutinesApi::class)
    private fun Context.cleanupDownloads(removeRead: Boolean, removeNonFavorite: Boolean) {
        if (cleanupJob?.isActive == true) return
        toast(MR.strings.starting_cleanup)
        cleanupJob = GlobalScope.launchIO {
            val downloadManager: DownloadManager = Injekt.get()
            val getChapter: GetChapter = Injekt.get()
            val mangaList = Injekt.get<GetManga>().awaitAll()
            val downloadProvider = DownloadProvider(this@cleanupDownloads)
            var foldersCleared = 0

            for (source in Injekt.get<SourceManager>().getOnlineSources()) {
                val sourceManga = mangaList.filter { it.source == source.id }

                for (mangaFolder in downloadManager.getMangaFolders(source)) {
                    // Titles with the same name share the folder
                    val sameFolder = sourceManga.filter { downloadProvider.getMangaDirName(it) == mangaFolder.name }
                    val manga = sameFolder.find { it.favorite } ?: sameFolder.firstOrNull()
                    if (manga == null) {
                        // download is orphaned and not even in the db delete it if remove non favorited is enabled
                        if (removeNonFavorite) {
                            foldersCleared += 1 + (mangaFolder.listFiles()?.size ?: 0)
                            mangaFolder.delete()
                        }
                        continue
                    }
                    val chapterList = sameFolder.flatMap { getChapter.awaitAll(it, false) }
                    foldersCleared +=
                        downloadManager.cleanupChapters(chapterList, manga, source, removeRead, removeNonFavorite)
                }
            }
            withUIContext {
                toast(
                    if (foldersCleared == 0) {
                        getString(MR.strings.no_folders_to_cleanup)
                    } else {
                        getString(MR.plurals.cleanup_done, foldersCleared, foldersCleared)
                    },
                    Toast.LENGTH_LONG,
                )
            }
        }
    }

    private fun Context.clearWebViewData() {
        try {
            val webview = WebView(this)
            webview.setDefaultSettings()
            webview.clearCache(true)
            webview.clearFormData()
            webview.clearHistory()
            webview.clearSslPreferences()
            WebStorage.getInstance().deleteAllData()
            applicationInfo?.dataDir?.let { File("$it/app_webview/").deleteRecursively() }
            toast(MR.strings.webview_data_deleted)
        } catch (e: Throwable) {
            Logger.e(e) { "Unable to delete WebView data" }
            toast(MR.strings.cache_delete_error)
        }
    }

    @Composable
    private fun getNetworkGroup(networkPreferences: NetworkPreferences): Preference.PreferenceGroup {
        val network: NetworkHelper by injectLazy()
        val context = LocalContext.current

        val children = buildList {
            add(
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.clear_cookies),
                    onClick = {
                        network.cookieJar.removeAll()
                        context.toast(MR.strings.cookies_cleared)
                    },
                ),
            )
            add(
                Preference.PreferenceItem.ListPreference(
                    pref = networkPreferences.dohProvider(),
                    title = stringResource(MR.strings.doh),
                    entries = mapOf(
                        -1 to stringResource(MR.strings.disabled),
                        PREF_DOH_CLOUDFLARE to "Cloudflare",
                        PREF_DOH_GOOGLE to "Google",
                        PREF_DOH_ADGUARD to "AdGuard",
                        PREF_DOH_QUAD9 to "Quad9",
                        PREF_DOH_ALIDNS to "AliDNS",
                        PREF_DOH_DNSPOD to "DNSPod",
                        PREF_DOH_360 to "360",
                        PREF_DOH_QUAD101 to "Quad 101",
                        PREF_DOH_MULLVAD to "Mullvad",
                        PREF_DOH_CONTROLD to "Control D",
                        PREF_DOH_NJALLA to "Njalla",
                        PREF_DOH_SHECAN to "Shecan",
                    ).toImmutableMap(),
                    onValueChanged = {
                        context.toast(MR.strings.requires_app_restart)
                        true
                    },
                ),
            )
            add(
                Preference.PreferenceItem.EditTextPreference(
                    pref = networkPreferences.defaultUserAgent(),
                    title = stringResource(MR.strings.user_agent_string),
                    onValueChanged = onChange@{
                        try {
                            // OkHttp checks for valid values internally
                            Headers.Builder().add("User-Agent", it)
                        } catch (_: IllegalArgumentException) {
                            context.toast(MR.strings.error_user_agent_string_invalid)
                            return@onChange false
                        }
                        context.toast(MR.strings.requires_app_restart)
                        true
                    },
                ),
            )
        }.toPersistentList()

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.network),
            preferenceItems = children,
        )
    }

    @Composable
    private fun getExtensionGroup(basePreferences: BasePreferences): Preference.PreferenceGroup {
        val context = LocalContext.current
        val trustExtension: TrustExtension by injectLazy()
        val installerPref by basePreferences.extensionInstaller().collectAsState()

        var showShizukuDialog by remember { mutableStateOf(false) }
        if (showShizukuDialog) {
            ConfirmDialog(
                title = stringResource(MR.strings.ext_installer_shizuku),
                message = stringResource(MR.strings.ext_installer_shizuku_unavailable_dialog),
                confirmText = stringResource(MR.strings.download),
                onDismissRequest = { showShizukuDialog = false },
                onConfirm = { context.openInBrowser(ShizukuInstaller.downloadLink) },
            )
        }
        var showRevokeDialog by remember { mutableStateOf(false) }
        if (showRevokeDialog) {
            ConfirmDialog(
                title = stringResource(MR.strings.confirm_revoke_all_extensions),
                onDismissRequest = { showRevokeDialog = false },
                onConfirm = { trustExtension.revokeAll() },
            )
        }

        val children = buildList {
            add(
                Preference.PreferenceItem.ListPreference(
                    pref = basePreferences.extensionInstaller(),
                    title = stringResource(MR.strings.ext_installer_pref),
                    entries = BasePreferences.ExtensionInstaller.entries
                        .associateWith { stringResource(it.titleResId) }
                        .toImmutableMap(),
                    onValueChanged = onChange@{
                        if (it == BasePreferences.ExtensionInstaller.SHIZUKU) {
                            return@onChange if (!context.isShizukuInstalled) {
                                showShizukuDialog = true
                                false
                            } else {
                                true
                            }
                        }
                        true
                    },
                ),
            )
            if ((
                    installerPref == BasePreferences.ExtensionInstaller.SHIZUKU &&
                        Build.VERSION.SDK_INT < Build.VERSION_CODES.S
                    ) ||
                installerPref == BasePreferences.ExtensionInstaller.LEGACY
            ) {
                add(
                    Preference.PreferenceItem.InfoPreference(
                        title = stringResource(
                            when (installerPref) {
                                BasePreferences.ExtensionInstaller.SHIZUKU -> {
                                    MR.strings.ext_installer_summary
                                }

                                BasePreferences.ExtensionInstaller.LEGACY -> {
                                    MR.strings.ext_installer_summary_legacy
                                }

                                else -> {
                                    throw IllegalStateException("How?")
                                }
                            },
                        ),
                    ),
                )
            }
            add(
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.action_revoke_all_extensions),
                    onClick = { showRevokeDialog = true },
                ),
            )
        }.toPersistentList()

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.extensions),
            preferenceItems = children,
        )
    }

    @Composable
    private fun getLibraryGroup(basePreferences: BasePreferences): Preference.PreferenceGroup {
        val context = LocalContext.current

        val children = buildList {
            add(
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.refresh_library_metadata),
                    subtitle = stringResource(MR.strings.updates_covers_genres_desc),
                    onClick = { LibraryUpdateJob.startNow(context, target = LibraryUpdateJob.Target.DETAILS) },
                ),
            )
            add(
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.refresh_tracking_metadata),
                    subtitle = stringResource(MR.strings.updates_tracking_details),
                    onClick = { LibraryUpdateJob.startNow(context, target = LibraryUpdateJob.Target.TRACKING) },
                ),
            )
            if (BuildConfig.FLAVOR == "dev" || BuildConfig.DEBUG) {
                add(
                    Preference.PreferenceItem.SwitchPreference(
                        pref = basePreferences.composeLibrary(),
                        title = stringResource(MR.strings.pref_use_compose_library),
                        isBeta = true,
                    ),
                )
            }
        }.toPersistentList()

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.library),
            preferenceItems = children,
        )
    }

    @Composable
    private fun getReaderGroup(basePreferences: BasePreferences): Preference.PreferenceGroup {
        val readerPreferences: ReaderPreferences by injectLazy()
        val thresholds = GLUtil.CUSTOM_TEXTURE_LIMIT_OPTIONS.mapIndexed { index, option ->
            option to if (index == 0) {
                stringResource(MR.strings.pref_hardware_bitmap_threshold_default, option)
            } else {
                option.toString()
            }
        }.toMap().toImmutableMap()

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.reader),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.ListPreference(
                    pref = basePreferences.hardwareBitmapThreshold(),
                    title = stringResource(MR.strings.pref_hardware_bitmap_threshold),
                    subtitleProvider = { value, entries ->
                        stringResource(MR.strings.pref_hardware_bitmap_threshold_summary, entries[value].orEmpty())
                    },
                    enabled = !ImageUtil.HARDWARE_BITMAP_UNSUPPORTED &&
                        GLUtil.DEVICE_TEXTURE_LIMIT > GLUtil.SAFE_TEXTURE_LIMIT,
                    entries = thresholds,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    pref = basePreferences.alwaysDecodeLongStripWithSSIV(),
                    title = stringResource(MR.strings.pref_always_decode_long_strip_with_ssiv),
                    subtitle = stringResource(MR.strings.pref_always_decode_long_strip_with_ssiv_summary),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    pref = basePreferences.highQualityRenderer(),
                    title = stringResource(MR.strings.pref_high_quality_renderer),
                    subtitle = stringResource(MR.strings.pref_high_quality_renderer_summary),
                    isBeta = true,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    pref = readerPreferences.debugMode(),
                    title = stringResource(MR.strings.pref_reader_debug_mode),
                ),
            ),
        )
    }

    @Composable
    private fun getLocalSourceGroup(): Preference.PreferenceGroup {
        val sourcePreferences: SourcePreferences by injectLazy()

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.local_source),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.SwitchPreference(
                    pref = sourcePreferences.externalLocalSource(),
                    title = stringResource(MR.strings.pref_external_local_source),
                ),
            ),
        )
    }

    @Composable
    private fun getDangerZoneGroup(): Preference.PreferenceGroup {
        val context = LocalContext.current
        val navigator = LocalNavigator.current

        var showCrashDialog by remember { mutableStateOf(false) }
        if (showCrashDialog) {
            ConfirmDialog(
                title = stringResource(MR.strings.warning),
                message = "I told you this would crash the app, why would you want that?",
                confirmText = "Crash it anyway",
                dismissText = "Nevermind",
                onDismissRequest = { showCrashDialog = false },
                onConfirm = { throw RuntimeException("Fell into the void") },
            )
        }
        var showPruneDialog by remember { mutableStateOf(false) }
        if (showPruneDialog) {
            ConfirmDialog(
                title = "Are you sure?",
                message = "Failed workers should clear out by itself eventually, " +
                    "this option should only be used if you're being impatient and you know what you're doing.",
                confirmText = "Prune",
                dismissText = "Cancel",
                onDismissRequest = { showPruneDialog = false },
                onConfirm = { context.workManager.pruneWork() },
            )
        }

        val children = buildList {
            add(
                Preference.PreferenceItem.TextPreference(
                    title = "Crash the app!",
                    subtitle = "To test crashes",
                    onClick = { showCrashDialog = true },
                ),
            )
            add(
                Preference.PreferenceItem.TextPreference(
                    title = "Prune finished workers",
                    subtitle = "In case worker stuck in FAILED state and you're too impatient to wait",
                    onClick = { showPruneDialog = true },
                ),
            )
            if (BuildConfig.FLAVOR == "dev" || BuildConfig.DEBUG) {
                add(
                    Preference.PreferenceItem.TextPreference(
                        title = "Storybook",
                        onClick = { navigator?.push(StoryBookScreen()) },
                    ),
                )
            }
        }.toPersistentList()

        return Preference.PreferenceGroup(
            title = "Danger zone!",
            preferenceItems = children,
        )
    }

    @Composable
    private fun ConfirmDialog(
        title: String,
        onDismissRequest: () -> Unit,
        onConfirm: () -> Unit,
        message: String? = null,
        confirmText: String = androidStringResource(AR.string.ok),
        dismissText: String = androidStringResource(AR.string.cancel),
    ) {
        PreferenceAlertDialog(
            onDismissRequest = onDismissRequest,
            title = title,
            message = message,
            confirmButton = {
                TextButton(
                    onClick = {
                        onConfirm()
                        onDismissRequest()
                    },
                ) {
                    Text(text = confirmText)
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissRequest) {
                    Text(text = dismissText)
                }
            },
            content = {},
        )
    }

    private var cleanupJob: Job? = null

    private enum class CleanupOption(val titleRes: StringResource) {
        ORPHANED(MR.strings.clean_orphaned_downloads),
        READ(MR.strings.clean_read_downloads),
        NOT_IN_LIBRARY(MR.strings.clean_read_manga_not_in_library),
    }
}
