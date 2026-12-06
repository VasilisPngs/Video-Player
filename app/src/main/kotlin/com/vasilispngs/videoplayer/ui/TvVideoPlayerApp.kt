package com.vasilispngs.videoplayer.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.Settings
import android.util.Size
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.ReportDrawnWhen
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSerializable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalWindow
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.IconButton
import androidx.tv.material3.ListItem
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.NavigationDrawer
import androidx.tv.material3.NavigationDrawerItem
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.RadioButton
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import com.vasilispngs.videoplayer.AppContainer
import com.vasilispngs.videoplayer.R
import com.vasilispngs.videoplayer.appContainer
import com.vasilispngs.videoplayer.data.Entry
import com.vasilispngs.videoplayer.data.Kind
import com.vasilispngs.videoplayer.data.SelfUpdate
import com.vasilispngs.videoplayer.data.ThemeMode
import com.vasilispngs.videoplayer.data.Thumbnails
import com.vasilispngs.videoplayer.data.fileName
import com.vasilispngs.videoplayer.player.resetDisplayMode
import com.vasilispngs.videoplayer.player.subtitlesOf
import kotlinx.serialization.serializer
import kotlin.math.ceil

internal val TvOverscanHorizontal = 48.dp
internal val TvOverscanVertical = 27.dp
private val TvDrawerGap = 16.dp
private val TvContentGap = 24.dp
internal val TvItemSpacing = 12.dp
private val TvSectionTopSpacing = 16.dp
internal val TvDialogPadding = 24.dp
internal val TvDialogMaxWidth = 520.dp
private val TvEmptyIconSize = 48.dp
private val TvThumbWidth = 114.dp
private val TvThumbHeight = 64.dp
private val TvSpinnerSize = 40.dp
private val TvSpinnerStroke = 4.dp
private const val TV_SPINNER_DURATION_MS = 900
private const val TV_SPINNER_SWEEP = 270f

private enum class TvSection(
    @StringRes val labelRes: Int,
    @DrawableRes val iconRes: Int,
    @DrawableRes val selectedIconRes: Int
) {
    Home(R.string.home, R.drawable.ic_home, R.drawable.ic_home_filled),
    Settings(R.string.settings, R.drawable.ic_settings, R.drawable.ic_settings_filled)
}

@Composable
fun TvVideoPlayerApp(viewModel: HomeViewModel, themeMode: ThemeMode, modifier: Modifier = Modifier) {
    val backStack = rememberSerializable(serializer = serializer()) { NavBackStack<Screen>(Screen.Home) }
    val context = LocalContext.current
    val container = remember(context) { context.appContainer }
    val window = LocalWindow.current
    val playing = backStack.last() is Screen.Player

    LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.checkSelfUpdate() }
    SideEffect(playing) { if (!playing) window?.resetDisplayMode() }

    val updateConfirmation by viewModel.updateConfirmation.collectAsStateWithLifecycle()
    updateConfirmation?.let { confirmation ->
        SideEffect(confirmation) {
            viewModel.updateConfirmationShown(confirmation)
            val _ = runCatching { context.startActivity(confirmation) }
        }
    }

    val goBack: () -> Unit = { backStack.removeLastOrNull() }

    NavDisplay(
        backStack = if (playing) listOf(Screen.Home, backStack.last()) else listOf(Screen.Home),
        modifier = modifier,
        onBack = goBack,
        entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator(), rememberViewModelStoreNavEntryDecorator()),
        entryProvider = entryProvider {
            entry<Screen.Home> {
                TvLibrary(
                    backStack = backStack,
                    viewModel = viewModel,
                    themeMode = themeMode,
                    container = container
                )
            }
            entry<Screen.Player> { key ->
                val player = viewModel {
                    PlayerViewModel(key.uri.toUri(), container.library, container.playback, container.scope)
                }
                TvPlayerScreen(
                    viewModel = player,
                    onExit = goBack,
                    onNext = { next ->
                        if (backStack.lastOrNull() is Screen.Player) {
                            backStack[backStack.lastIndex] = Screen.Player(next.toString())
                        }
                    }
                )
            }
        }
    )
}

@Composable
private fun TvLibrary(
    backStack: NavBackStack<Screen>,
    viewModel: HomeViewModel,
    themeMode: ThemeMode,
    container: AppContainer
) {
    val entries = backStack.filterNot { it is Screen.Player }
    val current = entries.last()
    val topLevel = if (current == Screen.Settings) TvSection.Settings else TvSection.Home
    val selfUpdate by viewModel.selfUpdate.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = LocalActivity.current
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { viewModel.updateApp() }
    val onUpdateApp = {
        if (askForNotifications(context, activity)) {
            notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.updateApp()
        }
    }
    val open: (Screen) -> Unit = { screen ->
        if (backStack.last() != screen) backStack.add(screen)
    }
    val goBack: () -> Unit = { backStack.removeLastOrNull() }
    val navigate: (TvSection) -> Unit = { target ->
        val screen = if (target == TvSection.Home) Screen.Home else Screen.Settings
        if (screen != current) {
            backStack.subList(1, backStack.size).clear()
            if (screen != Screen.Home) backStack.add(screen)
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        colors = SurfaceDefaults.colors(containerColor = MaterialTheme.colorScheme.background)
    ) {
        NavigationDrawer(
            drawerContent = {
                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .padding(
                            start = TvOverscanHorizontal,
                            top = TvOverscanVertical,
                            end = TvDrawerGap,
                            bottom = TvOverscanVertical
                        )
                        .selectableGroup(),
                    verticalArrangement = Arrangement.spacedBy(TvItemSpacing, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.Start
                ) {
                    TvSection.entries.forEach { item ->
                        val selected = item == topLevel
                        NavigationDrawerItem(
                            selected = selected,
                            onClick = { navigate(item) },
                            leadingContent = {
                                Icon(
                                    painter = painterResource(if (selected) item.selectedIconRes else item.iconRes),
                                    contentDescription = null
                                )
                            }
                        ) {
                            Text(text = stringResource(item.labelRes))
                        }
                    }
                }
            }
        ) {
            NavDisplay(
                backStack = entries,
                onBack = goBack,
                entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator(), rememberViewModelStoreNavEntryDecorator()),
                entryProvider = entryProvider {
                    entry<Screen.Home> {
                        TvHomeView(
                            viewModel = viewModel,
                            thumbnails = container.thumbnails,
                            selfUpdate = selfUpdate,
                            onUpdateApp = onUpdateApp,
                            onOpen = open
                        )
                    }
                    entry<Screen.Settings> {
                        TvSettingsView(
                            themeMode = themeMode,
                            selfUpdate = selfUpdate,
                            onUpdateApp = onUpdateApp,
                            onThemeMode = viewModel::setThemeMode
                        )
                    }
                    entry<Screen.Folder> { key ->
                        val folder = viewModel { FolderViewModel(key.uri.toUri(), container.library, container.playback, container.scope) }
                        TvFolderView(
                            title = key.title,
                            viewModel = folder,
                            thumbnails = container.thumbnails,
                            onOpen = open,
                            onBack = goBack
                        )
                    }
                }
            )
        }
    }
}

@Composable
private fun TvHomeView(
    viewModel: HomeViewModel,
    thumbnails: Thumbnails,
    selfUpdate: SelfUpdate,
    onUpdateApp: () -> Unit,
    onOpen: (Screen) -> Unit
) {
    val volumes by viewModel.volumes.collectAsStateWithLifecycle()
    val inProgress by viewModel.inProgress.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var allFiles by remember { mutableStateOf(Environment.isExternalStorageManager()) }
    val allFilesSettings = remember(context) { context.allFilesSettings() }
    val loaded = volumes != null && inProgress != null
    val progress = inProgress.orEmpty()
    val usb = volumes.orEmpty()
    val empty = loaded && progress.isEmpty() && allFiles && usb.isEmpty()
    val thumbnailSize = rememberTvThumbnailSize()
    val initialFocus = remember { FocusRequester() }
    val firstFocusKey = when {
        !loaded -> null
        selfUpdate == SelfUpdate.Available || selfUpdate is SelfUpdate.Failed -> "self-update"
        progress.isNotEmpty() -> "${progress.first().uri}#${progress.first().size}"
        !allFiles && allFilesSettings != null -> "all-files"
        usb.isNotEmpty() -> usb.first().uri.toString()
        else -> null
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { allFiles = Environment.isExternalStorageManager() }
    ReportDrawnWhen { loaded }
    LaunchedEffect(firstFocusKey) { if (firstFocusKey != null) initialFocus.requestFocus() }

    if (empty && selfUpdate == SelfUpdate.Idle) {
        TvEmptyState(
            symbol = R.drawable.ic_usb,
            title = stringResource(R.string.usb_empty),
            modifier = Modifier
                .fillMaxSize()
                .padding(start = TvContentGap, top = TvOverscanVertical, end = TvOverscanHorizontal, bottom = TvOverscanVertical)
        )
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = TvContentGap,
            top = TvOverscanVertical,
            end = TvOverscanHorizontal,
            bottom = TvOverscanVertical
        ),
        verticalArrangement = Arrangement.spacedBy(TvItemSpacing)
    ) {
        item(key = "title") {
            Text(
                text = stringResource(R.string.home),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier
                    .padding(bottom = TvItemSpacing)
                    .semantics { heading() }
            )
        }

        if (selfUpdate != SelfUpdate.Idle) {
            item(key = "self-update") {
                TvSelfUpdateBanner(
                    selfUpdate = selfUpdate,
                    onUpdateApp = onUpdateApp,
                    modifier = if (firstFocusKey == "self-update") Modifier.focusRequester(initialFocus) else Modifier
                )
            }
        }

        if (!loaded) return@LazyColumn

        if (progress.isNotEmpty()) {
            item(key = "continue") {
                TvSectionHeader(text = stringResource(R.string.continue_watching))
            }
            items(progress, key = { "${it.uri}#${it.size}" }) { item ->
                val itemKey = "${item.uri}#${item.size}"
                val video = remember(item.uri) { item.uri.toUri() }
                val title = video.fileName
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(TvItemSpacing)
                ) {
                    ListItem(
                        selected = false,
                        onClick = { onOpen(Screen.Player(item.uri)) },
                        modifier = Modifier
                            .weight(1f)
                            .then(if (firstFocusKey == itemKey) Modifier.focusRequester(initialFocus) else Modifier),
                        leadingContent = {
                            TvThumbnail(video = video, icon = R.drawable.ic_movie, thumbnails = thumbnails, size = thumbnailSize)
                        },
                        headlineContent = { Text(text = title) },
                        supportingContent = if (item.durationMs > item.positionMs) {
                            {
                                val minutes = ceil((item.durationMs - item.positionMs) / MILLIS_PER_MINUTE).toInt()
                                Text(text = pluralStringResource(R.plurals.minutes_left, minutes, minutes))
                            }
                        } else {
                            null
                        }
                    )
                    IconButton(onClick = { viewModel.forgetPlayback(item.uri) }) {
                        Icon(
                            painter = painterResource(R.drawable.ic_close),
                            contentDescription = stringResource(R.string.remove_named, title)
                        )
                    }
                }
            }
        }

        if (!allFiles || usb.isNotEmpty()) {
            item(key = "sources") {
                TvSectionHeader(text = stringResource(R.string.sources))
            }
            if (!allFiles) {
                item(key = "all-files") {
                    ListItem(
                        selected = false,
                        onClick = { allFilesSettings?.let(context::open) },
                        enabled = allFilesSettings != null,
                        modifier = if (firstFocusKey == "all-files") Modifier.focusRequester(initialFocus) else Modifier,
                        leadingContent = {
                            Icon(
                                painter = painterResource(R.drawable.ic_warning),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error
                            )
                        },
                        headlineContent = { Text(text = stringResource(R.string.all_files_access)) },
                        supportingContent = {
                            Text(
                                text = stringResource(
                                    R.string.all_files_access_description,
                                    stringResource(R.string.all_files_access_command, context.packageName)
                                )
                            )
                        }
                    )
                }
            }
            items(usb, key = { it.uri.toString() }) { volume ->
                ListItem(
                    selected = false,
                    onClick = { onOpen(Screen.Folder(volume.uri.toString(), volume.name)) },
                    modifier = if (firstFocusKey == volume.uri.toString()) Modifier.focusRequester(initialFocus) else Modifier,
                    leadingContent = { Icon(painter = painterResource(R.drawable.ic_usb), contentDescription = null) },
                    headlineContent = { Text(text = volume.name) }
                )
            }
        } else if (empty) {
            item(key = "empty") {
                TvEmptyState(
                    symbol = R.drawable.ic_usb,
                    title = stringResource(R.string.usb_empty),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = TvOverscanVertical)
                )
            }
        }
    }
}

@Composable
private fun TvFolderView(
    title: String,
    viewModel: FolderViewModel,
    thumbnails: Thumbnails,
    onOpen: (Screen) -> Unit,
    onBack: () -> Unit
) {
    val listing by viewModel.listing.collectAsStateWithLifecycle()
    val deleteFailure by viewModel.deleteFailure.collectAsStateWithLifecycle()
    val entries = (listing as? Listing.Loaded)?.entries
    val thumbnailSize = rememberTvThumbnailSize()
    val resources = LocalResources.current
    val initialFocus = remember { FocusRequester() }
    var deleting by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(entries) {
        if (!entries.isNullOrEmpty()) initialFocus.requestFocus()
    }

    entries?.firstOrNull { it.uri.toString() == deleting }?.let { target ->
        TvDeleteDialog(
            message = when {
                target.kind == Kind.Folder -> stringResource(R.string.delete_folder_message, target.name)
                entries.subtitlesOf(target.name).isNotEmpty() -> stringResource(R.string.delete_message_subtitles, target.name)
                else -> stringResource(R.string.delete_message, target.name)
            },
            onDismiss = { deleting = null },
            onDelete = {
                deleting = null
                viewModel.delete(target)
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                start = TvContentGap,
                top = TvOverscanVertical,
                end = TvOverscanHorizontal,
                bottom = TvOverscanVertical
            ),
        verticalArrangement = Arrangement.spacedBy(TvItemSpacing)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TvDrawerGap)
        ) {
            OutlinedButton(
                onClick = onBack,
                contentPadding = ButtonDefaults.ButtonWithIconContentPadding
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_back),
                    contentDescription = null,
                    modifier = Modifier.size(ButtonDefaults.IconSize)
                )
                Spacer(modifier = Modifier.width(ButtonDefaults.IconSpacing))
                Text(text = stringResource(R.string.back))
            }
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.semantics { heading() }
            )
        }

        deleteFailure?.let { code ->
            ListItem(
                selected = false,
                onClick = viewModel::deleteFailureShown,
                leadingContent = {
                    Icon(
                        painter = painterResource(R.drawable.ic_warning),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error
                    )
                },
                headlineContent = { Text(text = stringResource(R.string.delete_failed).withCode(code, resources)) }
            )
        }

        when (val current = listing) {
            Listing.Loading -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                TvProgressSpinner()
            }
            is Listing.Failed -> TvEmptyState(
                symbol = R.drawable.ic_warning,
                title = stringResource(R.string.folder_failed).withCode(current.code, resources),
                modifier = Modifier.fillMaxSize()
            )
            is Listing.Loaded if current.entries.isEmpty() -> TvEmptyState(
                symbol = R.drawable.ic_folder,
                title = stringResource(R.string.folder_empty),
                modifier = Modifier.fillMaxSize()
            )
            is Listing.Loaded -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(TvItemSpacing)
            ) {
                items(current.entries, key = { it.uri.toString() }) { entry ->
                    val isFirst = entry == current.entries.first()
                    val onClick: (() -> Unit)? = when (entry.kind) {
                        Kind.Folder -> {
                            { onOpen(Screen.Folder(entry.uri.toString(), entry.name)) }
                        }
                        Kind.Video -> {
                            { onOpen(Screen.Player(entry.uri.toString())) }
                        }
                        Kind.File -> null
                    }
                    val onDelete: (() -> Unit)? = if (entry.kind == Kind.File) {
                        null
                    } else {
                        { deleting = entry.uri.toString() }
                    }
                    TvFolderEntryRow(
                        entry = entry,
                        thumbnails = thumbnails,
                        thumbnailSize = thumbnailSize,
                        onClick = onClick,
                        onDelete = onDelete,
                        modifier = if (isFirst) Modifier.focusRequester(initialFocus) else Modifier
                    )
                }
            }
        }
    }
}

@Composable
private fun TvFolderEntryRow(
    entry: Entry,
    thumbnails: Thumbnails,
    thumbnailSize: Size,
    onClick: (() -> Unit)?,
    onDelete: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TvItemSpacing)
    ) {
        ListItem(
            selected = false,
            onClick = { onClick?.invoke() },
            enabled = onClick != null,
            onLongClick = onDelete,
            modifier = modifier.weight(1f),
            leadingContent = {
                TvThumbnail(
                    video = entry.uri.takeIf { entry.kind == Kind.Video },
                    icon = when (entry.kind) {
                        Kind.Folder -> R.drawable.ic_folder
                        Kind.Video -> R.drawable.ic_movie
                        Kind.File -> R.drawable.ic_draft
                    },
                    thumbnails = thumbnails,
                    size = thumbnailSize
                )
            },
            headlineContent = { Text(text = entry.name) }
        )
        if (onDelete != null) {
            IconButton(onClick = onDelete) {
                Icon(
                    painter = painterResource(R.drawable.ic_delete),
                    contentDescription = stringResource(R.string.delete_named, entry.name)
                )
            }
        }
    }
}

@Composable
private fun TvSettingsView(
    themeMode: ThemeMode,
    selfUpdate: SelfUpdate,
    onUpdateApp: () -> Unit,
    onThemeMode: (ThemeMode) -> Unit
) {
    val context = LocalContext.current
    var themeDialog by rememberSaveable { mutableStateOf(false) }
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { firstFocus.requestFocus() }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = TvContentGap,
            top = TvOverscanVertical,
            end = TvOverscanHorizontal,
            bottom = TvOverscanVertical
        ),
        verticalArrangement = Arrangement.spacedBy(TvItemSpacing)
    ) {
        item(key = "title") {
            Text(
                text = stringResource(R.string.settings),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier
                    .padding(bottom = TvItemSpacing)
                    .semantics { heading() }
            )
        }

        if (selfUpdate != SelfUpdate.Idle) {
            item(key = "self-update") {
                TvSelfUpdateBanner(selfUpdate = selfUpdate, onUpdateApp = onUpdateApp)
            }
        }

        item(key = "playback") {
            TvSectionHeader(text = stringResource(R.string.playback))
        }
        item(key = "subtitles") {
            ListItem(
                selected = false,
                onClick = { val _ = runCatching { context.startActivity(Intent(Settings.ACTION_CAPTIONING_SETTINGS)) } },
                modifier = Modifier.focusRequester(firstFocus),
                headlineContent = { Text(text = stringResource(R.string.subtitles)) },
                supportingContent = { Text(text = stringResource(R.string.subtitle_size_and_style)) }
            )
        }

        item(key = "appearance") {
            TvSectionHeader(text = stringResource(R.string.appearance))
        }
        item(key = "theme") {
            ListItem(
                selected = false,
                onClick = { themeDialog = true },
                headlineContent = { Text(text = stringResource(R.string.theme)) },
                supportingContent = { Text(text = stringResource(themeMode.labelRes)) }
            )
        }
    }

    if (themeDialog) {
        TvOptionDialog(
            title = stringResource(R.string.theme),
            options = ThemeMode.entries,
            current = themeMode,
            label = { stringResource(it.labelRes) },
            onDismiss = { themeDialog = false },
            onSelect = {
                themeDialog = false
                onThemeMode(it)
            }
        )
    }
}

@Composable
private fun TvSelfUpdateBanner(
    selfUpdate: SelfUpdate,
    onUpdateApp: () -> Unit,
    modifier: Modifier = Modifier
) {
    val resources = LocalResources.current
    val actionable = selfUpdate == SelfUpdate.Available || selfUpdate is SelfUpdate.Failed
    val headline = when (selfUpdate) {
        SelfUpdate.Available -> stringResource(R.string.self_update_available)
        SelfUpdate.Downloading -> stringResource(R.string.self_update_downloading)
        SelfUpdate.Installing -> stringResource(R.string.self_update_installing)
        is SelfUpdate.Failed -> stringResource(R.string.self_update_failed).withCode(selfUpdate.code, resources)
        SelfUpdate.Idle -> ""
    }
    val actionLabel = when (selfUpdate) {
        SelfUpdate.Available -> stringResource(R.string.self_update_install)
        is SelfUpdate.Failed -> stringResource(R.string.try_again)
        else -> null
    }
    ListItem(
        selected = false,
        onClick = { if (actionable) onUpdateApp() },
        enabled = actionable,
        modifier = modifier,
        headlineContent = { Text(text = headline) },
        trailingContent = actionLabel?.let { label ->
            { Text(text = label, style = MaterialTheme.typography.labelLarge) }
        }
    )
}

@Composable
private fun TvSectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .padding(top = TvSectionTopSpacing)
            .semantics { heading() }
    )
}

@Composable
internal fun TvEmptyState(@DrawableRes symbol: Int, title: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(TvItemSpacing, Alignment.CenterVertically)
    ) {
        Icon(
            painter = painterResource(symbol),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(TvEmptyIconSize)
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
internal fun TvProgressSpinner(modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.primary
    val transition = rememberInfiniteTransition(label = "spinner")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = TV_SPINNER_DURATION_MS, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rotation"
    )
    Canvas(modifier = modifier.size(TvSpinnerSize)) {
        drawArc(
            color = color,
            startAngle = angle,
            sweepAngle = TV_SPINNER_SWEEP,
            useCenter = false,
            style = Stroke(width = TvSpinnerStroke.toPx(), cap = StrokeCap.Round)
        )
    }
}

@Composable
private fun rememberTvThumbnailSize(): Size {
    val density = LocalDensity.current
    return remember(density) { with(density) { Size(TvThumbWidth.roundToPx(), TvThumbHeight.roundToPx()) } }
}

@Composable
private fun TvThumbnail(video: Uri?, @DrawableRes icon: Int, thumbnails: Thumbnails, size: Size) {
    val image by produceState(video?.let { thumbnails.cached(it, size) }, video, size) {
        value = video?.let { thumbnails.cached(it, size) ?: thumbnails.load(it, size) }
    }
    Box(
        modifier = Modifier
            .size(TvThumbWidth, TvThumbHeight)
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        val frame = image
        if (frame != null) {
            Image(bitmap = frame, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Icon(painter = painterResource(icon), contentDescription = null)
        }
    }
}

@Composable
private fun TvDeleteDialog(message: String, onDismiss: () -> Unit, onDelete: () -> Unit) {
    val cancelFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { cancelFocus.requestFocus() }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .widthIn(max = TvDialogMaxWidth)
                .onPreviewKeyEvent { it.nativeKeyEvent.repeatCount > 0 },
            shape = MaterialTheme.shapes.extraLarge,
            colors = SurfaceDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(
                modifier = Modifier.padding(TvDialogPadding),
                verticalArrangement = Arrangement.spacedBy(TvDrawerGap)
            ) {
                Text(text = stringResource(R.string.delete_title), style = MaterialTheme.typography.headlineSmall)
                Text(text = message, style = MaterialTheme.typography.bodyLarge)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(TvItemSpacing, Alignment.End)
                ) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.focusRequester(cancelFocus)) {
                        Text(text = stringResource(R.string.cancel))
                    }
                    Button(onClick = onDelete) {
                        Text(text = stringResource(R.string.delete))
                    }
                }
            }
        }
    }
}

@Composable
internal fun <T> TvOptionDialog(
    title: String,
    options: List<T>,
    current: T,
    onDismiss: () -> Unit,
    onSelect: (T) -> Unit,
    label: @Composable (T) -> String,
    extraButton: (@Composable () -> Unit)? = null
) {
    val focus = remember { FocusRequester() }
    val focusedIndex = options.indexOf(current).takeIf { it >= 0 } ?: 0
    LaunchedEffect(Unit) { focus.requestFocus() }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.widthIn(max = TvDialogMaxWidth),
            shape = MaterialTheme.shapes.extraLarge,
            colors = SurfaceDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(
                modifier = Modifier
                    .padding(TvDialogPadding)
                    .selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(TvItemSpacing)
            ) {
                Text(text = title, style = MaterialTheme.typography.headlineSmall)
                options.forEachIndexed { index, option ->
                    val selected = option == current
                    ListItem(
                        selected = selected,
                        onClick = { onSelect(option) },
                        modifier = (if (index == focusedIndex) Modifier.focusRequester(focus) else Modifier)
                            .semantics { role = Role.RadioButton },
                        leadingContent = { RadioButton(selected = selected, onClick = null) },
                        headlineContent = { Text(text = label(option)) }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(TvItemSpacing, Alignment.End)
                ) {
                    extraButton?.invoke()
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = if (options.isEmpty()) Modifier.focusRequester(focus) else Modifier
                    ) {
                        Text(text = stringResource(R.string.cancel))
                    }
                }
            }
        }
    }
}
