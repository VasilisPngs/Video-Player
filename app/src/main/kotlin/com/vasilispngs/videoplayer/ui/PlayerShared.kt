@file:OptIn(UnstableApi::class)

package com.vasilispngs.videoplayer.ui

import android.text.format.DateUtils
import android.view.accessibility.CaptioningManager
import androidx.annotation.OptIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.text.SubtitleStyle
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.DefaultTrackNameProvider
import androidx.media3.ui.SubtitleView
import androidx.media3.ui.compose.state.rememberCuesState
import com.vasilispngs.videoplayer.R

internal const val NEXT_COUNTDOWN_SECONDS = 10
internal const val PROGRESS_TICK_MS = 1_000L
internal const val CHECKPOINT_INTERVAL_MS = 15_000L

@Composable
internal fun Subtitles(player: Player) {
    val context = LocalContext.current
    val view = remember(context) { SubtitleView(context) }
    val captioning: CaptioningManager? = remember(context) { context.getSystemService(CaptioningManager::class.java) }
    var style by remember(captioning) { mutableStateOf(captioning?.userStyle) }
    var scale by remember(captioning) { mutableFloatStateOf(captioning?.fontScale ?: 1f) }
    DisposableEffect(captioning) {
        if (captioning == null) return@DisposableEffect onDispose {}
        val listener = object : CaptioningManager.CaptioningChangeListener() {
            override fun onUserStyleChanged(userStyle: CaptioningManager.CaptionStyle) {
                style = userStyle
            }

            override fun onFontScaleChanged(fontScale: Float) {
                scale = fontScale
            }
        }
        captioning.addCaptioningChangeListener(listener)
        onDispose { captioning.removeCaptioningChangeListener(listener) }
    }
    LaunchedEffect(view, style, scale) {
        style?.let { view.setStyle(SubtitleStyle.fromCaptionStyle(it)) } ?: view.setUserDefaultStyle()
        view.setFractionalTextSize(SubtitleView.DEFAULT_TEXT_SIZE_FRACTION * scale)
    }
    val cues = rememberCuesState(player).cues
    AndroidView(
        factory = { view },
        modifier = Modifier.fillMaxSize(),
        update = { it.setCues(cues) }
    )
}

@Composable
internal fun trackName(group: Tracks.Group): String {
    val resources = LocalResources.current
    val provider = remember(resources) { DefaultTrackNameProvider(resources) }
    val format = group.getTrackFormat(0)
    val name = provider.getTrackName(format)
    return format.label?.takeIf { it.isNotBlank() && it !in name }?.let { resources.getString(R.string.track_label, name, it) } ?: name
}

internal fun elapsed(milliseconds: Long): String = DateUtils.formatElapsedTime(milliseconds.coerceAtLeast(0) / 1000)
