@file:OptIn(UnstableApi::class)

package com.vasilispngs.videoplayer.ui

import android.hardware.display.DisplayManager
import android.net.Uri
import android.util.Pair
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import androidx.annotation.DrawableRes
import androidx.annotation.OptIn
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.keepScreenOn
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalWindow
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.C
import androidx.media3.common.ErrorMessageProvider
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.ui.PlayerView
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.vasilispngs.videoplayer.R
import com.vasilispngs.videoplayer.data.fileName
import com.vasilispngs.videoplayer.player.buildPlayer
import com.vasilispngs.videoplayer.player.matchFrameRate
import com.vasilispngs.videoplayer.ui.theme.VideoPlayerTheme
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.seconds

private const val NEXT_COUNTDOWN_SECONDS = 10
private const val CONTROLS_FADE_MS = 250L

@Composable
fun PlayerScreen(viewModel: PlayerViewModel, onExit: () -> Unit, onNext: (Uri) -> Unit) {
    val context = LocalContext.current
    val window = LocalWindow.current
    val displayManager = remember(context) { context.getSystemService(DisplayManager::class.java) }
    val scope = rememberCoroutineScope()
    var player by remember { mutableStateOf<ExoPlayer?>(null) }
    var frameRateNotice by remember { mutableStateOf<CompletableDeferred<Unit>?>(null) }
    val failure by viewModel.failure.collectAsStateWithLifecycle()

    DisposableEffect(window) {
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    LifecycleStartEffect(viewModel) {
        val exo = buildPlayer(context, viewModel.delay)
        val session = MediaSession.Builder(context, exo).setId(viewModel.uri.toString()).build()
        player = exo
        val start = scope.launch {
            viewModel.start(exo) { frameRate -> window?.matchFrameRate(displayManager, frameRate) { frameRateNotice = it } }
        }
        onStopOrDispose {
            start.cancel()
            viewModel.stop(exo)
            session.release()
            exo.release()
            player = null
        }
    }

    VideoPlayerTheme(darkTheme = true) {
        val insets = overlayInsets()
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.scrim) {
            player?.let { PlayerContent(player = it, viewModel = viewModel, frameRateNotice = frameRateNotice, onExit = onExit, onNext = onNext) }
            failure?.let {
                EmptyState(
                    symbol = R.drawable.ic_warning,
                    title = stringResource(R.string.playback_failed).withCode(it),
                    contentPadding = insets.asPaddingValues()
                )
            }
        }
    }
}

@Composable
private fun overlayInsets(): WindowInsets = if (isTelevision()) {
    tvOverscan()
} else {
    val offset = FloatingToolbarDefaults.ScreenOffset
    WindowInsets.safeDrawing.add(WindowInsets(offset, offset, offset, offset))
}

@Composable
internal fun PlayerContent(
    player: Player,
    viewModel: PlayerViewModel,
    frameRateNotice: CompletableDeferred<Unit>?,
    onExit: () -> Unit,
    onNext: (Uri) -> Unit
) {
    val context = LocalContext.current
    val subtitleDelay by viewModel.subtitleDelayMs.collectAsStateWithLifecycle()
    val exit by rememberUpdatedState(onExit)
    val resources = LocalResources.current
    var controller by remember { mutableStateOf(false) }
    var fullyVisible by remember { mutableStateOf(false) }
    var syncing by remember { mutableStateOf(false) }
    var next by remember { mutableStateOf<Uri?>(null) }
    var playing by remember { mutableStateOf(player.isPlaying) }
    var subtitles by remember { mutableStateOf(player.currentTracks.isTypeSelected(C.TRACK_TYPE_TEXT)) }
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val insets = overlayInsets()
    val overlayPadding = insets.asPaddingValues()
    val syncMarginTop = with(density) { overlayPadding.calculateTopPadding().roundToPx() }
    val syncMarginEnd = with(density) { overlayPadding.calculateEndPadding(layoutDirection).roundToPx() }
    val minimumSize = with(density) { LocalMinimumInteractiveComponentSize.current.roundToPx() }
    val syncLabel = stringResource(R.string.subtitle_sync)
    val sync = remember(context) {
        ImageButton(context).apply {
            setImageResource(R.drawable.ic_av_timer)
            scaleType = ImageView.ScaleType.CENTER
            minimumWidth = minimumSize
            minimumHeight = minimumSize
            contentDescription = syncLabel
            alpha = 0f
            setBackgroundResource(TypedValue().also { context.theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, it, true) }.resourceId)
            visibility = View.GONE
        }
    }
    val view = remember(context) {
        PlayerView(context).apply {
            isFocusable = true
            isFocusableInTouchMode = true
            setEnableComposeSurfaceSyncWorkaround(true)
            setControllerAutoShow(false)
            setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
            setShowSubtitleButton(true)
            setShowPreviousButton(false)
            setShowNextButton(false)
            setControllerVisibilityListener(
                PlayerView.ControllerVisibilityListener {
                    controller = it == View.VISIBLE
                    fullyVisible = isControllerFullyVisible
                }
            )
            setErrorMessageProvider(
                ErrorMessageProvider<PlaybackException> {
                    Pair.create(0, resources.getString(R.string.error_with_code, resources.getString(R.string.playback_failed), it.errorCodeName))
                }
            )
            addView(
                sync,
                FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.END)
            )
            sync.setOnClickListener {
                hideController()
                syncing = true
            }
        }
    }

    SideEffect(syncMarginTop, syncMarginEnd) {
        val params = sync.layoutParams as FrameLayout.LayoutParams
        if (params.topMargin != syncMarginTop || params.marginEnd != syncMarginEnd) {
            params.topMargin = syncMarginTop
            params.bottomMargin = syncMarginTop
            params.marginStart = syncMarginEnd
            params.marginEnd = syncMarginEnd
            sync.layoutParams = params
        }
    }

    DisposableEffect(view, player) {
        view.player = player
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                playing = isPlaying
            }

            override fun onTracksChanged(tracks: Tracks) {
                subtitles = tracks.isTypeSelected(C.TRACK_TYPE_TEXT)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState != Player.STATE_ENDED) {
                    next = null
                    return
                }
                val upcoming = viewModel.next
                if (upcoming != null) next = upcoming else exit()
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            view.player = null
        }
    }

    val overlay = syncing || next != null || frameRateNotice != null
    val syncShown = fullyVisible && subtitles
    SideEffect {
        view.useController = !overlay
    }
    SideEffect(syncShown) {
        sync.animate().cancel()
        if (syncShown) {
            sync.visibility = View.VISIBLE
            sync.animate().alpha(1f).setDuration(CONTROLS_FADE_MS)
        } else {
            sync.animate().alpha(0f).setDuration(CONTROLS_FADE_MS).withEndAction { sync.visibility = View.GONE }
        }
    }
    LaunchedEffect(overlay) {
        if (!overlay) {
            withFrameNanos {}
            view.requestFocus()
        }
    }

    NavigationBackHandler(
        state = rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = controller || syncing,
        onBackCompleted = {
            view.hideController()
            syncing = false
        }
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(if (playing) Modifier.keepScreenOn() else Modifier)
    ) {
        AndroidView(factory = { view }, modifier = Modifier.fillMaxSize())
        if (syncing) {
            SubtitleSync(
                delayMs = subtitleDelay,
                onShift = viewModel::shiftSubtitles,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(insets.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            )
        }
        next?.let { upcoming ->
            NextVideo(
                name = upcoming.fileName,
                onPlay = {
                    viewModel.stop(player)
                    player.stop()
                    onNext(upcoming)
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .windowInsetsPadding(insets.only(WindowInsetsSides.Bottom + WindowInsetsSides.End))
            )
        }
        frameRateNotice?.let { notice ->
            FrameRateNotice(
                onPlay = { notice.complete(Unit) },
                modifier = Modifier
                    .align(Alignment.Center)
                    .windowInsetsPadding(insets)
            )
        }
    }
}

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ControlButton(@DrawableRes icon: Int, @StringRes label: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val description = stringResource(label)
    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Below),
        tooltip = { PlainTooltip { Text(text = description) } },
        state = rememberTooltipState()
    ) {
        FilledTonalIconButton(onClick = onClick, shapes = IconButtonDefaults.shapes(), modifier = modifier) {
            Icon(painter = painterResource(icon), contentDescription = description)
        }
    }
}

@Composable
private fun SubtitleSync(delayMs: Long, onShift: (later: Boolean) -> Unit, modifier: Modifier = Modifier) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    HorizontalFloatingToolbar(expanded = true, modifier = modifier) {
        ControlButton(icon = R.drawable.ic_remove, label = R.string.subtitle_sync_earlier, onClick = { onShift(false) })
        Column(
            modifier = Modifier.padding(horizontal = ContentMargin),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(text = stringResource(R.string.subtitle_sync), style = MaterialTheme.typography.labelLarge)
            Text(
                text = stringResource(R.string.subtitle_sync_value, delayMs / 1000f),
                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = TABULAR_FIGURES)
            )
        }
        ControlButton(
            icon = R.drawable.ic_add,
            label = R.string.subtitle_sync_later,
            onClick = { onShift(true) },
            modifier = Modifier.focusRequester(focus)
        )
    }
}

@Composable
private fun NextVideo(name: String, onPlay: () -> Unit, modifier: Modifier = Modifier) {
    val focus = remember { FocusRequester() }
    var remaining by remember { mutableIntStateOf(NEXT_COUNTDOWN_SECONDS) }
    val play by rememberUpdatedState(onPlay)
    LaunchedEffect(Unit) {
        focus.requestFocus()
        while (remaining > 0) {
            delay(1.seconds)
            remaining--
        }
        play()
    }
    Card(modifier = modifier) {
        Column(modifier = Modifier.padding(ContentMargin), verticalArrangement = Arrangement.spacedBy(SmallSpacing)) {
            Text(text = stringResource(R.string.next_video), style = MaterialTheme.typography.labelLarge)
            Text(text = name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                text = pluralStringResource(R.plurals.next_video_in, remaining, remaining),
                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = TABULAR_FIGURES),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(onClick = onPlay, shapes = ButtonDefaults.shapes(), modifier = Modifier.focusRequester(focus)) {
                Text(text = stringResource(R.string.play))
            }
        }
    }
}

@Composable
private fun FrameRateNotice(onPlay: () -> Unit, modifier: Modifier = Modifier) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Card(modifier = modifier) {
        Column(modifier = Modifier.padding(ContentMargin), verticalArrangement = Arrangement.spacedBy(SmallSpacing)) {
            Text(text = stringResource(R.string.refresh_rate_changing), style = MaterialTheme.typography.titleMedium)
            Button(onClick = onPlay, shapes = ButtonDefaults.shapes(), modifier = Modifier.focusRequester(focus)) {
                Text(text = stringResource(R.string.play))
            }
        }
    }
}
