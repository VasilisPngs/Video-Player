package com.vasilispngs.videoplayer.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Environment
import android.provider.Settings
import android.util.Size
import androidx.activity.compose.ReportDrawnWhen
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarState
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vasilispngs.videoplayer.R
import com.vasilispngs.videoplayer.data.Playback
import com.vasilispngs.videoplayer.data.Thumbnails
import com.vasilispngs.videoplayer.data.Volume
import com.vasilispngs.videoplayer.data.fileName
import kotlin.math.ceil

internal const val MILLIS_PER_MINUTE = 60_000.0

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    thumbnails: Thumbnails,
    onOpen: (Screen) -> Unit,
    onSettings: () -> Unit = {},
    listState: LazyListState = rememberLazyListState(),
    barState: TopAppBarState = rememberTopAppBarState(),
    focus: FocusRequester = remember { FocusRequester() },
    snackbarFocus: FocusRequester? = null,
    snackbarAction: Boolean = false,
    snackbarHost: @Composable () -> Unit = {}
) {
    val volumes by viewModel.volumes.collectAsStateWithLifecycle()
    val inProgress by viewModel.inProgress.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var allFiles by remember { mutableStateOf(Environment.isExternalStorageManager()) }
    val allFilesSettings = remember(context) { context.allFilesSettings() }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { allFiles = Environment.isExternalStorageManager() }

    HomeContent(
        volumes = volumes,
        inProgress = inProgress,
        allFiles = allFiles,
        onAllFiles = allFilesSettings?.let { intent -> { context.open(intent) } },
        thumbnails = thumbnails,
        listState = listState,
        barState = barState,
        focus = focus,
        onOpen = onOpen,
        onSettings = onSettings,
        onForget = viewModel::forgetPlayback,
        snackbarFocus = snackbarFocus,
        snackbarAction = snackbarAction,
        snackbarHost = snackbarHost
    )
}

@Composable
internal fun HomeContent(
    volumes: List<Volume>?,
    inProgress: List<Playback>?,
    allFiles: Boolean,
    onAllFiles: (() -> Unit)?,
    thumbnails: Thumbnails,
    listState: LazyListState,
    barState: TopAppBarState,
    focus: FocusRequester,
    onOpen: (Screen) -> Unit,
    onSettings: () -> Unit = {},
    onForget: (String) -> Unit = {},
    snackbarFocus: FocusRequester? = null,
    snackbarAction: Boolean = false,
    snackbarHost: @Composable () -> Unit = {}
) {
    val loaded = volumes != null && inProgress != null
    val progress = inProgress.orEmpty()
    val usb = volumes.orEmpty()
    val warning = if (allFiles) 0 else 1
    val sources = warning + usb.size
    val empty = loaded && progress.isEmpty() && sources == 0
    val hasContent = loaded && (progress.isNotEmpty() || usb.isNotEmpty() || (!allFiles && onAllFiles != null))
    val settingsFocus = remember { FocusRequester() }
    val settingsDown = when {
        hasContent -> focus
        snackbarAction && snackbarFocus != null -> snackbarFocus
        else -> FocusRequester.Default
    }
    rememberInitialFocus(loaded, if (hasContent) focus else settingsFocus)
    val thumbnailSize = rememberThumbnailSize()
    val motion = MaterialTheme.motionScheme
    val fade = motion.defaultEffectsSpec<Float>()
    val placement = motion.defaultSpatialSpec<IntOffset>()
    val rowRequesters = remember { HashMap<String, FocusRequester>() }

    ReportDrawnWhen { loaded }

    ListScreen(
        title = stringResource(R.string.app_name),
        focus = focus,
        onBack = null,
        listState = listState,
        barState = barState,
        actions = {
            BarAction(
                icon = R.drawable.ic_settings,
                label = stringResource(R.string.settings),
                onClick = onSettings,
                modifier = Modifier
                    .focusRequester(settingsFocus)
                    .focusProperties { down = settingsDown }
            )
        },
        snackbarHost = snackbarHost
    ) { contentPadding, emptyMinHeight, nestedScroll, reveal ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(nestedScroll)
                .focusRequester(focus)
                .focusRestorer(),
            contentPadding = contentPadding,
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)
        ) {
            if (!loaded) return@LazyColumn
            if (empty) {
                item(key = EMPTY, contentType = EMPTY) {
                    EmptyState(
                        symbol = R.drawable.ic_usb,
                        title = stringResource(R.string.usb_empty),
                        modifier = Modifier
                            .heightIn(min = emptyMinHeight)
                            .animateItem(fade, placement, fade)
                    )
                }
                return@LazyColumn
            }
            if (progress.isNotEmpty()) {
                item(key = "continue", contentType = HEADER) {
                    SectionHeader(text = stringResource(R.string.continue_watching), modifier = Modifier.animateItem(fade, placement, fade))
                }
                itemsIndexed(progress, key = { _, item -> "${item.uri}#${item.size}" }, contentType = { _, _ -> ROW }) { index, item ->
                    val key = "${item.uri}#${item.size}"
                    val rowFocus = remember { FocusRequester() }
                    DisposableEffect(rowRequesters, key) {
                        rowRequesters[key] = rowFocus
                        onDispose { rowRequesters.remove(key) }
                    }
                    val neighborKey = progress.getOrNull(index + 1)?.let { "${it.uri}#${it.size}" }
                        ?: progress.getOrNull(index - 1)?.let { "${it.uri}#${it.size}" }
                    ContinueItem(
                        item = item,
                        index = index,
                        count = progress.size,
                        rowFocus = rowFocus,
                        focusNeighborRow = { neighborKey?.let(rowRequesters::get)?.requestFocus() == true },
                        thumbnails = thumbnails,
                        thumbnailSize = thumbnailSize,
                        onClick = { onOpen(Screen.Player(item.uri)) },
                        onRemove = { onForget(item.uri) },
                        modifier = (if (index == 0) reveal.modifier else Modifier).animateItem(fade, placement, fade)
                    )
                }
            }
            if (sources > 0) {
                item(key = "sources", contentType = HEADER) {
                    SectionHeader(text = stringResource(R.string.sources), modifier = Modifier.animateItem(fade, placement, fade))
                }
                if (!allFiles) {
                    item(key = "all-files", contentType = ROW) {
                        AllFilesItem(
                            count = sources,
                            onClick = onAllFiles,
                            modifier = (if (progress.isEmpty() && onAllFiles != null) reveal.modifier else Modifier).animateItem(fade, placement, fade)
                        )
                    }
                }
                itemsIndexed(usb, key = { _, volume -> volume.uri.toString() }, contentType = { _, _ -> ROW }) { index, volume ->
                    VolumeItem(
                        volume = volume,
                        index = warning + index,
                        count = sources,
                        onClick = { onOpen(Screen.Folder(volume.uri.toString(), volume.name)) },
                        modifier = (if (progress.isEmpty() && (allFiles || onAllFiles == null) && index == 0) reveal.modifier else Modifier).animateItem(fade, placement, fade)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ContinueItem(
    item: Playback,
    index: Int,
    count: Int,
    rowFocus: FocusRequester,
    focusNeighborRow: () -> Boolean,
    thumbnails: Thumbnails,
    thumbnailSize: Size,
    onClick: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier
) {
    val video = remember(item.uri) { item.uri.toUri() }
    val title = video.fileName
    val removeLabel = stringResource(R.string.remove_named, title)
    val remove = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val inputModeManager = LocalInputModeManager.current
    SegmentedListItem(
        onClick = onClick,
        shapes = ListItemDefaults.segmentedShapes(index, count),
        modifier = modifier
            .focusRequester(rowFocus)
            .focusProperties {
                end = remove
                onEnter = {
                    if (requestedFocusDirection == FocusDirection.Enter) cancelFocusChange()
                }
            },
        colors = listItemColors(),
        leadingContent = { Thumbnail(video = video, icon = R.drawable.ic_movie, thumbnails = thumbnails, size = thumbnailSize) },
        trailingContent = {
            ActionTooltip(label = removeLabel) {
                IconButton(
                    onClick = {
                        if (inputModeManager.inputMode == InputMode.Keyboard && !focusNeighborRow()) {
                            val _ = focusManager.moveFocus(FocusDirection.Down) || focusManager.moveFocus(FocusDirection.Up)
                        }
                        onRemove()
                    },
                    shapes = IconButtonDefaults.shapes(),
                    modifier = Modifier
                        .focusRequester(remove)
                        .focusProperties {
                            start = rowFocus
                            end = FocusRequester.Cancel
                        }
                ) {
                    Icon(painter = painterResource(R.drawable.ic_close), contentDescription = removeLabel)
                }
            }
        },
        supportingContent = if (item.durationMs > item.positionMs) {
            {
                val minutes = ceil((item.durationMs - item.positionMs) / MILLIS_PER_MINUTE).toInt()
                Text(text = pluralStringResource(R.plurals.minutes_left, minutes, minutes))
            }
        } else {
            null
        }
    ) {
        Text(text = title)
    }
}

@Composable
private fun AllFilesItem(count: Int, onClick: (() -> Unit)?, modifier: Modifier = Modifier) {
    val leading = @Composable {
        Icon(painter = painterResource(R.drawable.ic_warning), contentDescription = null, tint = MaterialTheme.colorScheme.error)
    }
    val supporting = @Composable {
        Text(
            text = stringResource(
                R.string.all_files_access_description,
                stringResource(R.string.all_files_access_command, LocalContext.current.packageName)
            )
        )
    }
    val title = @Composable { Text(text = stringResource(R.string.all_files_access)) }
    if (onClick != null) {
        SegmentedListItem(
            onClick = onClick,
            shapes = ListItemDefaults.segmentedShapes(0, count),
            modifier = modifier,
            colors = listItemColors(),
            leadingContent = leading,
            supportingContent = supporting,
            content = title
        )
    } else {
        SegmentedListItem(
            shapes = ListItemDefaults.segmentedShapes(0, count),
            modifier = modifier,
            colors = listItemColors(),
            leadingContent = leading,
            supportingContent = supporting,
            content = title
        )
    }
}

@Composable
private fun VolumeItem(volume: Volume, index: Int, count: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    SegmentedListItem(
        onClick = onClick,
        shapes = ListItemDefaults.segmentedShapes(index, count),
        modifier = modifier,
        colors = listItemColors(),
        leadingContent = { Icon(painter = painterResource(R.drawable.ic_usb), contentDescription = null) }
    ) {
        Text(text = volume.name)
    }
}

private fun Context.allFilesSettings(): Intent? =
    Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.fromParts("package", packageName, null))
        .takeIf { packageManager.resolveActivity(it, PackageManager.ResolveInfoFlags.of(0)) != null }

internal fun Context.open(intent: Intent) {
    try {
        startActivity(intent)
    } catch (_: ActivityNotFoundException) {
    }
}

internal const val HEADER = "header"
internal const val ROW = "row"
internal const val EMPTY = "empty"
