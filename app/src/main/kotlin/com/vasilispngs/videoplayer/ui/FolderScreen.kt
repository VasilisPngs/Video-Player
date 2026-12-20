package com.vasilispngs.videoplayer.ui

import android.util.Size
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vasilispngs.videoplayer.R
import com.vasilispngs.videoplayer.data.Entry
import com.vasilispngs.videoplayer.data.Kind
import com.vasilispngs.videoplayer.data.Playback
import com.vasilispngs.videoplayer.data.Thumbnails
import kotlin.math.ceil

@Composable
fun FolderScreen(
    title: String,
    viewModel: FolderViewModel,
    thumbnails: Thumbnails,
    onOpen: (Screen) -> Unit,
    onBack: () -> Unit,
    focus: FocusRequester = remember { FocusRequester() },
    snackbarFocus: FocusRequester? = null,
    snackbarAction: Boolean = false,
    snackbarHost: @Composable () -> Unit = {},
    onFocusContent: (Boolean) -> Unit = {}
) {
    val listing by viewModel.listing.collectAsStateWithLifecycle()
    val progress by viewModel.progress.collectAsStateWithLifecycle()
    FolderContent(
        title = title,
        listing = listing,
        thumbnails = thumbnails,
        onOpen = onOpen,
        onBack = onBack,
        progress = progress,
        focus = focus,
        snackbarFocus = snackbarFocus,
        snackbarAction = snackbarAction,
        snackbarHost = snackbarHost,
        onFocusContent = onFocusContent
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun FolderContent(
    title: String,
    listing: Listing,
    thumbnails: Thumbnails,
    onOpen: (Screen) -> Unit,
    onBack: () -> Unit,
    progress: Map<Pair<String, Long>, Playback> = emptyMap(),
    focus: FocusRequester = remember { FocusRequester() },
    snackbarFocus: FocusRequester? = null,
    snackbarAction: Boolean = false,
    snackbarHost: @Composable () -> Unit = {},
    onFocusContent: (Boolean) -> Unit = {}
) {
    val entries = (listing as? Listing.Loaded)?.entries
    val hasContent = entries?.any { it.kind != Kind.File } == true
    SideEffect { onFocusContent(hasContent) }
    rememberInitialFocus(hasContent, focus)
    val listState = rememberLazyListState()
    val thumbnailSize = rememberThumbnailSize()
    val motion = MaterialTheme.motionScheme

    ListScreen(
        title = title,
        focus = focus,
        onBack = onBack,
        listState = listState,
        hasContent = hasContent,
        snackbarFocus = snackbarFocus,
        snackbarAction = snackbarAction,
        snackbarHost = snackbarHost
    ) { contentPadding, nestedScroll, reveal ->
        when (val current = listing) {
            Listing.Loading -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(contentPadding),
                contentAlignment = Alignment.Center
            ) {
                LoadingIndicator()
            }
            is Listing.Failed -> EmptyState(
                symbol = R.drawable.ic_warning,
                title = stringResource(R.string.folder_failed).withCode(current.code),
                contentPadding = contentPadding
            )
            is Listing.Loaded if current.entries.isEmpty() -> EmptyState(
                symbol = R.drawable.ic_folder,
                title = stringResource(R.string.folder_empty),
                contentPadding = contentPadding
            )
            is Listing.Loaded -> LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .nestedScroll(nestedScroll)
                    .focusRequester(focus)
                    .focusRestorer(),
                contentPadding = contentPadding,
                verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)
            ) {
                itemsIndexed(current.entries, key = { _, entry -> entry.uri.toString() }, contentType = { _, entry -> entry.kind }) { index, entry ->
                    val saved = if (entry.kind == Kind.Video) progress[entry.uri.toString() to entry.size] else null
                    EntryItem(
                        entry = entry,
                        saved = saved,
                        index = index,
                        count = current.entries.size,
                        thumbnails = thumbnails,
                        thumbnailSize = thumbnailSize,
                        onClick = when (entry.kind) {
                            Kind.Folder -> {
                                { onOpen(Screen.Folder(entry.uri.toString(), entry.name)) }
                            }
                            Kind.Video -> {
                                { onOpen(Screen.Player(entry.uri.toString())) }
                            }
                            Kind.File -> null
                        },
                        modifier = Modifier
                            .animateItem(
                                fadeInSpec = motion.defaultEffectsSpec(),
                                placementSpec = motion.defaultSpatialSpec(),
                                fadeOutSpec = motion.defaultEffectsSpec()
                            )
                            .then(if (index == 0) reveal.modifier else Modifier)
                    )
                }
            }
        }
    }
}

@Composable
private fun EntryItem(
    entry: Entry,
    saved: Playback?,
    index: Int,
    count: Int,
    thumbnails: Thumbnails,
    thumbnailSize: Size,
    onClick: (() -> Unit)?,
    modifier: Modifier
) {
    val leading = @Composable {
        Thumbnail(
            video = entry.uri.takeIf { entry.kind == Kind.Video },
            icon = when (entry.kind) {
                Kind.Folder -> R.drawable.ic_folder
                Kind.Video -> R.drawable.ic_movie
                Kind.File -> R.drawable.ic_draft
            },
            thumbnails = thumbnails,
            size = thumbnailSize
        )
    }
    val supporting: (@Composable () -> Unit)? = when {
        saved != null && saved.positionMs > 0 && saved.durationMs > saved.positionMs -> {
            {
                val minutes = ceil((saved.durationMs - saved.positionMs) / MILLIS_PER_MINUTE).toInt()
                Text(text = pluralStringResource(R.plurals.minutes_left, minutes, minutes))
            }
        }
        saved?.watched == true -> {
            { Text(text = stringResource(R.string.watched)) }
        }
        else -> null
    }
    val name = @Composable { Text(text = entry.name) }
    if (onClick != null) {
        SegmentedListItem(
            onClick = onClick,
            shapes = ListItemDefaults.segmentedShapes(index, count),
            modifier = modifier,
            colors = listItemColors(),
            leadingContent = leading,
            supportingContent = supporting,
            content = name
        )
    } else {
        SegmentedListItem(
            shapes = ListItemDefaults.segmentedShapes(index, count),
            modifier = modifier,
            colors = listItemColors(),
            leadingContent = leading,
            supportingContent = supporting,
            content = name
        )
    }
}
