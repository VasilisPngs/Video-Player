package com.vasilispngs.videoplayer.ui

import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import com.vasilispngs.videoplayer.R
import com.vasilispngs.videoplayer.data.ThemeMode

@Composable
fun SettingsScreen(
    viewModel: HomeViewModel,
    themeMode: ThemeMode,
    listState: LazyListState,
    barState: TopAppBarState,
    focus: FocusRequester,
    snackbarHost: @Composable () -> Unit = {}
) {
    val context = LocalContext.current
    val captioning = remember(context) {
        Intent(Settings.ACTION_CAPTIONING_SETTINGS).takeIf {
            context.packageManager.resolveActivity(it, PackageManager.ResolveInfoFlags.of(0)) != null
        }
    }

    SettingsContent(
        themeMode = themeMode,
        listState = listState,
        barState = barState,
        focus = focus,
        onSubtitles = captioning?.let { intent -> { context.open(intent) } },
        onThemeMode = viewModel::setThemeMode,
        snackbarHost = snackbarHost
    )
}

@Composable
internal fun SettingsContent(
    themeMode: ThemeMode,
    listState: LazyListState,
    barState: TopAppBarState,
    focus: FocusRequester,
    onSubtitles: (() -> Unit)?,
    onThemeMode: (ThemeMode) -> Unit,
    snackbarHost: @Composable () -> Unit = {}
) {
    var themeDialog by rememberSaveable { mutableStateOf(false) }
    val motion = MaterialTheme.motionScheme
    val fade = motion.defaultEffectsSpec<Float>()
    val placement = motion.defaultSpatialSpec<IntOffset>()

    ListScreen(title = stringResource(R.string.settings), focus = focus, onBack = null, listState = listState, barState = barState, snackbarHost = snackbarHost) { contentPadding, _, nestedScroll, reveal ->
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
            if (onSubtitles != null) {
                item(key = "playback", contentType = HEADER) {
                    SectionHeader(text = stringResource(R.string.playback), modifier = Modifier.animateItem(fade, placement, fade))
                }
                item(key = "subtitles", contentType = ROW) {
                    ValueItem(
                        title = R.string.subtitles,
                        value = stringResource(R.string.subtitle_size_and_style),
                        index = 0,
                        count = 1,
                        onClick = onSubtitles,
                        modifier = reveal.modifier.animateItem(fade, placement, fade)
                    )
                }
            }

            item(key = "appearance", contentType = HEADER) {
                SectionHeader(text = stringResource(R.string.appearance), modifier = Modifier.animateItem(fade, placement, fade))
            }
            item(key = "theme", contentType = ROW) {
                ValueItem(
                    title = R.string.theme,
                    value = stringResource(themeMode.labelRes),
                    index = 0,
                    count = 1,
                    modifier = (if (onSubtitles == null) reveal.modifier else Modifier).animateItem(fade, placement, fade)
                ) {
                    themeDialog = true
                }
            }
        }
    }

    if (themeDialog) {
        OptionDialog(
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
private fun ValueItem(@StringRes title: Int, value: String, index: Int, count: Int, modifier: Modifier = Modifier, onClick: () -> Unit) {
    SegmentedListItem(
        onClick = onClick,
        shapes = ListItemDefaults.segmentedShapes(index, count),
        modifier = modifier,
        colors = listItemColors(),
        supportingContent = { Text(text = value) }
    ) {
        Text(text = stringResource(title))
    }
}

@get:StringRes
private val ThemeMode.labelRes: Int
    get() = when (this) {
        ThemeMode.System -> R.string.theme_system
        ThemeMode.Light -> R.string.theme_light
        ThemeMode.Dark -> R.string.theme_dark
    }
