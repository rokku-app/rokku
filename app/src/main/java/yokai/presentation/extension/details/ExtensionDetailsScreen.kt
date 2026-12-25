package yokai.presentation.extension.details

import android.annotation.SuppressLint
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.FrameLayout
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.res.use
import androidx.core.graphics.drawable.toBitmap
import androidx.core.net.toUri
import androidx.preference.PreferenceViewHolder
import cafe.adriel.voyager.core.model.rememberScreenModel
import cafe.adriel.voyager.navigator.currentOrThrow
import dev.icerock.moko.resources.compose.stringResource
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.core.storage.preference.collectAsState
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.extension.model.Extension
import eu.kanade.tachiyomi.ui.extension.getApplicationIcon
import eu.kanade.tachiyomi.ui.extension.label
import eu.kanade.tachiyomi.util.compose.LocalRouter
import eu.kanade.tachiyomi.util.system.LocaleHelper
import eu.kanade.tachiyomi.util.system.getResourceColor
import eu.kanade.tachiyomi.util.system.toast
import eu.kanade.tachiyomi.util.view.snack
import uy.kohesive.injekt.injectLazy
import yokai.i18n.MR
import yokai.presentation.AppBarType
import yokai.presentation.component.LegacyActionMenu
import yokai.presentation.component.PreferenceAlertDialog
import yokai.presentation.component.ToolTipButton
import yokai.presentation.component.preference.LegacyPreferenceStyle
import yokai.presentation.component.preference.LegacyText
import yokai.presentation.component.preference.LocalLegacyPreferenceStyle
import yokai.presentation.core.drawVerticalScrollbar
import yokai.presentation.core.enterAlwaysCollapsedAppBarScrollBehavior
import yokai.presentation.settings.SettingsScaffold
import yokai.util.Screen
import android.R as AR

class ExtensionDetailsScreen(private val pkgName: String) : Screen() {

    @Composable
    override fun Content() {
        val preferences: PreferencesHelper by injectLazy()
        val useLargeAppBar by remember { preferences.useLargeToolbar() }.collectAsState()
        val screenModel = rememberScreenModel { ExtensionDetailsScreenModel(pkgName) }
        val state by screenModel.state.collectAsState()
        val listState = rememberLazyListState()
        val router = LocalRouter.currentOrThrow

        LaunchedEffect(state.isOutdated) {
            if (state.isOutdated) router.popCurrentController()
        }

        CompositionLocalProvider(LocalLegacyPreferenceStyle provides true) {
            SettingsScaffold(
                title = stringResource(MR.strings.extension_info),
                appBarType = if (useLargeAppBar) AppBarType.LARGE else AppBarType.SMALL,
                appBarActions = { AppBarActions(screenModel) },
                appBarScrollBehavior = if (useLargeAppBar) {
                    enterAlwaysCollapsedAppBarScrollBehavior(listState)
                } else {
                    null
                },
            ) { innerPadding ->
                val extension = screenModel.extension ?: return@SettingsScaffold
                val extensionPreferences = rememberExtensionPreferences(extension)
                LazyColumn(
                    modifier = Modifier.drawVerticalScrollbar(listState),
                    state = listState,
                    contentPadding = PaddingValues(
                        top = innerPadding.calculateTopPadding(),
                        bottom = innerPadding.calculateBottomPadding(),
                    ),
                ) {
                    item(key = "header", contentType = "header") {
                        Column {
                            DetailsHeader(
                                extension = extension,
                                repoName = state.repoName,
                                onUninstall = screenModel::uninstallExtension,
                            )
                            ListDivider(visible = false)
                        }
                    }
                    items(
                        items = extensionPreferences.rows,
                        key = { it.id },
                        contentType = { it.viewType },
                    ) { row ->
                        Column(modifier = Modifier.animateItem()) {
                            PreferenceRow(extensionPreferences, row)
                            ListDivider(visible = row.hasDivider)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun rememberExtensionPreferences(extension: Extension.Installed): ExtensionPreferences {
    val activity = LocalContext.current as Activity
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val extensionPreferences = remember(extension) { ExtensionPreferences(activity, view, extension, scope) }
    DisposableEffect(extensionPreferences) {
        onDispose(extensionPreferences::dispose)
    }
    return extensionPreferences
}

@Composable
private fun AppBarActions(screenModel: ExtensionDetailsScreenModel) {
    val context = LocalContext.current
    val view = LocalView.current
    screenModel.repoPageUrl?.let { url ->
        ToolTipButton(
            toolTipLabel = stringResource(MR.strings.action_open_repo),
            painter = painterResource(R.drawable.ic_code_blocks_24dp),
            buttonClicked = {
                try {
                    context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
                } catch (e: ActivityNotFoundException) {
                    context.toast(e.message)
                }
            },
        )
    }
    var expanded by remember { mutableStateOf(false) }
    Box {
        ToolTipButton(
            toolTipLabel = stringResource(MR.strings.action_menu_overflow_description),
            modifier = Modifier.offset(x = 2.dp),
            icon = Icons.Filled.MoreVert,
            buttonClicked = { expanded = true },
        )
        LegacyActionMenu(
            expanded = expanded,
            actions = listOf(
                stringResource(MR.strings.clear_cookies) to {
                    screenModel.clearCookies()
                    view.snack(MR.strings.cookies_cleared)
                },
            ),
            onDismissRequest = { expanded = false },
        )
    }
}

@SuppressLint("RestrictedApi")
@Composable
private fun PreferenceRow(extensionPreferences: ExtensionPreferences, row: ExtensionPreferences.Row) {
    val adapter = extensionPreferences.adapter
    AndroidView(
        factory = {
            FrameLayout(extensionPreferences.themedContext).apply {
                val holder = adapter.onCreateViewHolder(this, row.viewType)
                addView(holder.itemView)
                tag = holder
            }
        },
        modifier = Modifier.fillMaxWidth(),
        onReset = {},
        update = {
            val position = adapter.getPreferenceAdapterPosition(row.preference)
            if (position >= 0) adapter.onBindViewHolder(it.tag as PreferenceViewHolder, position)
        },
    )
}

@Composable
private fun ListDivider(visible: Boolean) {
    val context = LocalContext.current
    val divider = remember(context) {
        context.obtainStyledAttributes(intArrayOf(AR.attr.listDivider)).use { it.getDrawable(0)!! }
    }
    val height = with(LocalDensity.current) { divider.intrinsicHeight.toDp() }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .drawBehind {
                if (!visible) return@drawBehind
                val inset = 12.dp.roundToPx()
                val isLtr = layoutDirection == LayoutDirection.Ltr
                drawIntoCanvas {
                    divider.setBounds(
                        if (isLtr) inset else 0,
                        0,
                        size.width.toInt() - if (isLtr) 0 else inset,
                        divider.intrinsicHeight,
                    )
                    divider.draw(it.nativeCanvas)
                }
            },
    )
}

private val HeaderTextStyle = TextStyle(fontSize = 14.sp)

@Composable
private fun DetailsHeader(extension: Extension.Installed, repoName: String?, onUninstall: () -> Unit) {
    val context = LocalContext.current
    var showUninstallDialog by rememberSaveable { mutableStateOf(false) }

    if (extension.isObsolete) {
        LegacyText(
            text = stringResource(MR.strings.obsolete_extension_message),
            style = HeaderTextStyle.copy(textAlign = TextAlign.Center),
            color = MaterialTheme.colorScheme.onError,
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.error)
                .padding(16.dp),
        )
    }
    Column(modifier = Modifier.padding(16.dp)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ExtensionIcon(extension)
            ExtensionInfo(extension = extension, repoName = repoName)
        }
        Row(
            modifier = Modifier.padding(top = 8.dp, end = if (extension.isShared) 0.dp else 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            HeaderButton(
                text = stringResource(if (extension.isShared) MR.strings.uninstall else MR.strings.remove),
                containerColor = Color.Transparent,
                contentColor = MaterialTheme.colorScheme.secondary,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.weight(1f),
                onClick = { if (extension.isShared) onUninstall() else showUninstallDialog = true },
            )
            if (extension.isShared) {
                HeaderButton(
                    text = stringResource(MR.strings.app_info),
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        context.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                data = Uri.fromParts("package", extension.pkgName, null)
                            },
                        )
                    },
                )
            }
        }
    }

    if (showUninstallDialog) {
        PreferenceAlertDialog(
            onDismissRequest = { showUninstallDialog = false },
            title = extension.name,
            confirmButton = {
                TextButton(
                    onClick = {
                        showUninstallDialog = false
                        onUninstall()
                    },
                ) {
                    Text(text = stringResource(MR.strings.remove))
                }
            },
            dismissButton = {
                TextButton(onClick = { showUninstallDialog = false }) {
                    Text(text = context.getString(AR.string.cancel))
                }
            },
            content = {},
        )
    }
}

@Composable
private fun ExtensionIcon(extension: Extension.Installed) {
    val context = LocalContext.current
    val size = with(LocalDensity.current) { 56.dp.roundToPx() }
    val bitmap = remember(extension) {
        (extension.icon ?: extension.getApplicationIcon(context))?.toBitmap(size, size)?.asImageBitmap()
    }
    if (bitmap == null) {
        Box(modifier = Modifier.size(56.dp))
    } else {
        Image(bitmap = bitmap, contentDescription = null, modifier = Modifier.size(56.dp))
    }
}

@Composable
private fun ExtensionInfo(extension: Extension.Installed, repoName: String?) {
    val context = LocalContext.current
    val textColor = MaterialTheme.colorScheme.onBackground
    Column {
        LegacyText(
            text = extension.name,
            style = MaterialTheme.typography.bodyLarge,
            color = LegacyPreferenceStyle.onSurfaceColor,
        )
        LegacyText(
            text = stringResource(MR.strings.version_, extension.versionName),
            style = HeaderTextStyle,
            color = textColor,
        )
        LegacyText(
            text = stringResource(MR.strings.language_, LocaleHelper.getSourceDisplayName(extension.lang, context)),
            style = HeaderTextStyle,
            color = textColor,
        )
        ContentWarning(extension)
        if (repoName != null) {
            LegacyText(
                text = repoName,
                style = HeaderTextStyle,
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.padding(top = 6.dp),
                maxLines = 1,
            )
        }
        LegacyText(
            text = extension.pkgName,
            style = HeaderTextStyle,
            color = textColor,
            modifier = Modifier.padding(top = 6.dp),
            maxLines = 1,
            overflow = TextOverflow.MiddleEllipsis,
        )
    }
}

@Composable
private fun ContentWarning(extension: Extension.Installed) {
    val warning = extension.contentWarning.label ?: return
    val context = LocalContext.current
    val color = Color(context.getResourceColor(warning.colorAttr))
    var showDescription by rememberSaveable { mutableStateOf(false) }
    Row(
        modifier = Modifier.clickable { showDescription = true },
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LegacyText(text = stringResource(warning.title), style = HeaderTextStyle, color = color)
        Icon(
            painter = painterResource(R.drawable.ic_info_outline_24dp),
            contentDescription = null,
            tint = color,
        )
    }
    if (showDescription) {
        PreferenceAlertDialog(
            onDismissRequest = { showDescription = false },
            title = stringResource(warning.title),
            message = stringResource(warning.description),
            confirmButton = {
                TextButton(onClick = { showDescription = false }) {
                    Text(text = context.getString(AR.string.ok))
                }
            },
            content = {},
        )
    }
}

@Composable
private fun HeaderButton(
    text: String,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    border: BorderStroke? = null,
) {
    // MaterialButton cuts its 4dp inset down to whole pixels.
    val inset = with(LocalDensity.current) { 4.dp.toPx().toInt().toDp() }
    Surface(
        onClick = onClick,
        modifier = modifier
            .height(48.dp)
            .padding(vertical = inset),
        shape = CircleShape,
        color = containerColor,
        border = border,
    ) {
        Box(contentAlignment = Alignment.Center) {
            LegacyText(
                text = text,
                style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 0.sp),
                color = contentColor,
                maxLines = 1,
            )
        }
    }
}
