package com.vasilispngs.videoplayer.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarState
import androidx.compose.material3.WavyProgressIndicatorDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vasilispngs.videoplayer.R
import com.vasilispngs.videoplayer.data.SelfUpdate
import com.vasilispngs.videoplayer.data.ThemeMode
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    viewModel: HomeViewModel,
    themeMode: ThemeMode,
    listState: LazyListState,
    barState: TopAppBarState,
    focus: FocusRequester
) {
    val selfUpdate by viewModel.selfUpdate.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = LocalActivity.current
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { viewModel.updateApp() }

    SettingsContent(
        themeMode = themeMode,
        selfUpdate = selfUpdate,
        listState = listState,
        barState = barState,
        focus = focus,
        onUpdateApp = {
            if (askForNotifications(context, activity)) {
                notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                viewModel.updateApp()
            }
        },
        onCaptionPreferences = { val _ = runCatching { context.startActivity(Intent(Settings.ACTION_CAPTIONING_SETTINGS)) } },
        onThemeMode = viewModel::setThemeMode
    )
}

@Composable
internal fun SettingsContent(
    themeMode: ThemeMode,
    selfUpdate: SelfUpdate,
    listState: LazyListState,
    barState: TopAppBarState,
    focus: FocusRequester,
    onUpdateApp: () -> Unit,
    onCaptionPreferences: () -> Unit,
    onThemeMode: (ThemeMode) -> Unit
) {
    var themeDialog by rememberSaveable { mutableStateOf(false) }
    val motion = MaterialTheme.motionScheme
    val fade = motion.defaultEffectsSpec<Float>()
    val placement = motion.defaultSpatialSpec<IntOffset>()

    ListScreen(title = stringResource(R.string.settings), focus = focus, onBack = null, listState = listState, barState = barState) { contentPadding, nestedScroll, reveal ->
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
            if (selfUpdate != SelfUpdate.Idle) {
                item(key = "app-update", contentType = ROW) {
                    AppUpdateItem(status = selfUpdate, onUpdate = onUpdateApp, modifier = reveal.modifier.animateItem(fade, placement, fade))
                }
            }

            item(key = "playback", contentType = HEADER) {
                SectionHeader(text = stringResource(R.string.playback), modifier = Modifier.animateItem(fade, placement, fade))
            }
            item(key = "caption-preferences", contentType = ROW) {
                ValueItem(
                    title = R.string.caption_preferences,
                    value = stringResource(R.string.caption_size_and_style),
                    index = 0,
                    count = 1,
                    onClick = onCaptionPreferences,
                    modifier = (if (selfUpdate == SelfUpdate.Idle) reveal.modifier else Modifier).animateItem(fade, placement, fade)
                )
            }

            item(key = "appearance", contentType = HEADER) {
                SectionHeader(text = stringResource(R.string.appearance), modifier = Modifier.animateItem(fade, placement, fade))
            }
            item(key = "theme", contentType = ROW) {
                ValueItem(R.string.theme, stringResource(themeMode.labelRes), 0, 1, modifier = Modifier.animateItem(fade, placement, fade)) {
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

@Composable
private fun AppUpdateItem(status: SelfUpdate, onUpdate: () -> Unit, modifier: Modifier = Modifier) {
    val shapes = ListItemDefaults.segmentedShapes(0, 1)
    val headline = @Composable { Text(text = stringResource(R.string.self_update_available)) }
    val supporting = @Composable {
        when (status) {
            is SelfUpdate.Downloading -> {
                val animatedProgress by animateFloatAsState(
                    targetValue = status.progress,
                    animationSpec = WavyProgressIndicatorDefaults.ProgressAnimationSpec,
                    label = "progress"
                )
                Column(verticalArrangement = Arrangement.spacedBy(SmallSpacing)) {
                    Text(
                        text = stringResource(R.string.self_update_downloading, (status.progress * 100).roundToInt()),
                        style = LocalTextStyle.current.copy(fontFeatureSettings = TABULAR_FIGURES)
                    )
                    LinearWavyProgressIndicator(progress = { animatedProgress }, modifier = Modifier.fillMaxWidth())
                }
            }
            SelfUpdate.Installing -> Column(verticalArrangement = Arrangement.spacedBy(SmallSpacing)) {
                Text(text = stringResource(R.string.self_update_installing))
                LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            is SelfUpdate.Failed -> Text(text = stringResource(R.string.self_update_failed).withCode(status.code))
            else -> Text(text = stringResource(R.string.self_update_install))
        }
    }
    if (status == SelfUpdate.Available || status is SelfUpdate.Failed) {
        SegmentedListItem(onClick = onUpdate, shapes = shapes, modifier = modifier, colors = listItemColors(), supportingContent = supporting, content = headline)
    } else {
        SegmentedListItem(shapes = shapes, modifier = modifier, colors = listItemColors(), supportingContent = supporting, content = headline)
    }
}

private fun askForNotifications(context: Context, activity: Activity?): Boolean =
    context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
        activity?.shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS) == false

@get:StringRes
private val ThemeMode.labelRes: Int
    get() = when (this) {
        ThemeMode.System -> R.string.theme_system
        ThemeMode.Light -> R.string.theme_light
        ThemeMode.Dark -> R.string.theme_dark
    }
