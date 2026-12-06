@file:OptIn(UnstableApi::class)

package com.vasilispngs.videoplayer.ui

import android.hardware.display.DisplayManager
import android.net.Uri
import androidx.annotation.DrawableRes
import androidx.annotation.OptIn
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.keepScreenOn
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalWindow
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.ui.PlayerControlView
import androidx.media3.ui.compose.ContentFrame
import androidx.media3.ui.compose.SURFACE_TYPE_SURFACE_VIEW
import androidx.media3.ui.compose.state.PlayPauseButtonState
import androidx.media3.ui.compose.state.SeekBackButtonState
import androidx.media3.ui.compose.state.SeekForwardButtonState
import androidx.media3.ui.compose.state.rememberErrorState
import androidx.media3.ui.compose.state.rememberPlayPauseButtonState
import androidx.media3.ui.compose.state.rememberProgressStateWithTickInterval
import androidx.media3.ui.compose.state.rememberSeekBackButtonState
import androidx.media3.ui.compose.state.rememberSeekForwardButtonState
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import androidx.tv.material3.Button
import androidx.tv.material3.Icon
import androidx.tv.material3.IconButton
import androidx.tv.material3.IconButtonDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import com.vasilispngs.videoplayer.R
import com.vasilispngs.videoplayer.data.ErrorCode
import com.vasilispngs.videoplayer.data.fileName
import com.vasilispngs.videoplayer.player.audio
import com.vasilispngs.videoplayer.player.buildPlayer
import com.vasilispngs.videoplayer.player.matchFrameRate
import com.vasilispngs.videoplayer.player.selectAudio
import com.vasilispngs.videoplayer.player.selectText
import com.vasilispngs.videoplayer.player.text
import com.vasilispngs.videoplayer.ui.theme.VideoPlayerTvTheme
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private const val TV_SCRUB_STEP_MS = 10_000L
private val TvControlGap = 16.dp
private val TvSeekBarHeight = 28.dp
private val TvSeekTrackUnfocused = 4.dp
private val TvSeekTrackFocused = 8.dp
private val TvSeekThumbRadius = 10.dp
private val TvOverlayPadding = 16.dp

private enum class TvPlayerMenu { Audio, Subtitles }

@Composable
fun TvPlayerScreen(viewModel: PlayerViewModel, onExit: () -> Unit, onNext: (Uri) -> Unit) {
    val context = LocalContext.current
    val window = LocalWindow.current
    val displayManager = remember(context) { context.getSystemService(DisplayManager::class.java) }
    val scope = rememberCoroutineScope()
    var player by remember { mutableStateOf<ExoPlayer?>(null) }
    var frameRateNotice by remember { mutableStateOf<CompletableDeferred<Unit>?>(null) }
    val failure by viewModel.failure.collectAsStateWithLifecycle()
    val resources = LocalResources.current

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
        val checkpoint = scope.launch {
            while (true) {
                delay(CHECKPOINT_INTERVAL_MS)
                if (exo.isPlaying) viewModel.checkpoint(exo)
            }
        }
        onStopOrDispose {
            start.cancel()
            checkpoint.cancel()
            viewModel.stop(exo)
            viewModel.delay.onChanged = null
            session.release()
            exo.release()
            player = null
        }
    }

    VideoPlayerTvTheme(darkTheme = true) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            colors = SurfaceDefaults.colors(containerColor = MaterialTheme.colorScheme.scrim)
        ) {
            player?.let {
                TvPlayerContent(
                    player = it,
                    viewModel = viewModel,
                    frameRateNotice = frameRateNotice,
                    onExit = onExit,
                    onNext = onNext
                )
            }
            failure?.let {
                TvEmptyState(
                    symbol = R.drawable.ic_warning,
                    title = stringResource(R.string.playback_failed).withCode(it, resources),
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = TvOverscanHorizontal, vertical = TvOverscanVertical)
                )
            }
        }
    }
}

@Composable
private fun TvPlayerContent(
    player: ExoPlayer,
    viewModel: PlayerViewModel,
    frameRateNotice: CompletableDeferred<Unit>?,
    onExit: () -> Unit,
    onNext: (Uri) -> Unit
) {
    val subtitleDelay by viewModel.subtitleDelayMs.collectAsStateWithLifecycle()
    val playPause = rememberPlayPauseButtonState(player)
    val seekBack = rememberSeekBackButtonState(player)
    val seekForward = rememberSeekForwardButtonState(player)
    val error = rememberErrorState(player).error
    val exit by rememberUpdatedState(onExit)
    val resources = LocalResources.current
    var controls by remember { mutableStateOf(false) }
    var focusControls by remember { mutableStateOf(false) }
    var scrubbing by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf<TvPlayerMenu?>(null) }
    var syncing by remember { mutableStateOf(false) }
    var next by remember { mutableStateOf<Uri?>(null) }
    var tracks by remember(player) { mutableStateOf(player.currentTracks) }
    var interactions by remember { mutableIntStateOf(0) }
    var rootFocused by remember { mutableStateOf(false) }
    val root = remember { FocusRequester() }
    val playFocus = remember { FocusRequester() }
    val playing = !playPause.showPlay
    val hide = {
        root.requestFocus()
        controls = false
        syncing = false
        scrubbing = false
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onTracksChanged(currentTracks: Tracks) {
                tracks = currentTracks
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
        onDispose { player.removeListener(listener) }
    }

    val switching = frameRateNotice != null
    LaunchedEffect(switching) { if (!switching) root.requestFocus() }

    LaunchedEffect(error != null, next != null) {
        if (error != null || next != null) {
            controls = false
            syncing = false
            scrubbing = false
            menu = null
        }
    }

    LaunchedEffect(controls, interactions, playing, menu, scrubbing) {
        if (controls && playing && menu == null && !scrubbing) {
            delay(PlayerControlView.DEFAULT_SHOW_TIMEOUT_MS.milliseconds)
            hide()
        }
    }

    NavigationBackHandler(
        state = rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = controls || syncing,
        onBackCompleted = hide
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(if (playing) Modifier.keepScreenOn() else Modifier)
            .onFocusChanged { rootFocused = it.isFocused }
            .focusRequester(root)
            .focusable()
            .onKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                interactions++
                if (!rootFocused) return@onKeyEvent false
                when (event.key) {
                    Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                        Util.handlePlayPauseButtonAction(player)
                        controls = !player.playWhenReady
                    }
                    Key.DirectionLeft, Key.DirectionRight -> {
                        if (event.key == Key.DirectionLeft) seekBack.onClick() else seekForward.onClick()
                        controls = true
                    }
                    Key.DirectionUp, Key.DirectionDown -> {
                        controls = true
                        focusControls = true
                    }
                    else -> return@onKeyEvent false
                }
                true
            }
    ) {
        ContentFrame(
            player = player,
            modifier = Modifier.fillMaxSize(),
            surfaceType = SURFACE_TYPE_SURFACE_VIEW,
            subtitles = { Subtitles(player = player) }
        )
        if (playPause.showBuffering) TvProgressSpinner(modifier = Modifier.align(Alignment.Center))
        AnimatedVisibility(
            visible = controls,
            modifier = Modifier.matchParentSize(),
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                TvPlayerControls(
                    player = player,
                    title = viewModel.uri.fileName,
                    playPause = playPause,
                    seekBack = seekBack,
                    seekForward = seekForward,
                    playFocus = playFocus,
                    focusControls = focusControls,
                    onControlsFocused = { focusControls = false },
                    onInteract = { interactions++ },
                    onScrubbingChange = { scrubbing = it },
                    hasMultipleAudio = tracks.audio.size > 1,
                    hasSubtitles = tracks.text.isNotEmpty(),
                    onAudio = { menu = TvPlayerMenu.Audio },
                    onSubtitles = { menu = TvPlayerMenu.Subtitles }
                )
            }
        }
        if (syncing) {
            TvSubtitleSync(
                delayMs = subtitleDelay,
                onShift = viewModel::shiftSubtitles,
                onClose = { syncing = false },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(horizontal = TvOverscanHorizontal, vertical = TvOverscanVertical)
            )
        }
        next?.let { upcoming ->
            TvNextVideo(
                name = upcoming.fileName,
                onPlay = {
                    viewModel.stop(player)
                    player.stop()
                    onNext(upcoming)
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(horizontal = TvOverscanHorizontal, vertical = TvOverscanVertical)
            )
        }
        frameRateNotice?.let { notice ->
            TvFrameRateNotice(
                onPlay = { notice.complete(Unit) },
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = TvOverscanHorizontal, vertical = TvOverscanVertical)
            )
        }
        error?.let {
            TvEmptyState(
                symbol = R.drawable.ic_warning,
                title = stringResource(R.string.playback_failed).withCode(ErrorCode.Named(it.errorCodeName), resources),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = TvOverscanHorizontal, vertical = TvOverscanVertical)
            )
        }
    }

    when (menu) {
        TvPlayerMenu.Audio -> TvOptionDialog<Tracks.Group?>(
            title = stringResource(R.string.audio),
            options = tracks.audio,
            current = tracks.audio.firstOrNull(Tracks.Group::isSelected),
            onDismiss = { menu = null },
            onSelect = { group ->
                menu = null
                group?.let(player::selectAudio)
            },
            label = { group -> group?.let { trackName(it) }.orEmpty() }
        )
        TvPlayerMenu.Subtitles -> {
            val current = tracks.text.firstOrNull(Tracks.Group::isSelected)
            TvOptionDialog<Tracks.Group?>(
                title = stringResource(R.string.subtitles),
                options = listOf(null) + tracks.text,
                current = current,
                onDismiss = { menu = null },
                onSelect = {
                    menu = null
                    player.selectText(it)
                },
                label = { group -> group?.let { trackName(it) } ?: stringResource(R.string.subtitles_off) },
                extraButton = {
                    OutlinedButton(
                        onClick = {
                            menu = null
                            controls = false
                            syncing = true
                        },
                        enabled = current != null
                    ) {
                        Text(text = stringResource(R.string.subtitle_sync))
                    }
                }
            )
        }
        null -> Unit
    }
}

@Composable
private fun BoxScope.TvPlayerControls(
    player: ExoPlayer,
    title: String,
    playPause: PlayPauseButtonState,
    seekBack: SeekBackButtonState,
    seekForward: SeekForwardButtonState,
    playFocus: FocusRequester,
    focusControls: Boolean,
    onControlsFocused: () -> Unit,
    onInteract: () -> Unit,
    onScrubbingChange: (Boolean) -> Unit,
    hasMultipleAudio: Boolean,
    hasSubtitles: Boolean,
    onAudio: () -> Unit,
    onSubtitles: () -> Unit
) {
    LaunchedEffect(focusControls) {
        if (focusControls) {
            playFocus.requestFocus()
            onControlsFocused()
        }
    }
    Box(
        modifier = Modifier
            .matchParentSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color.Transparent, MaterialTheme.colorScheme.scrim.copy(alpha = 0.85f))
                )
            )
    )
    Column(
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .padding(horizontal = TvOverscanHorizontal, vertical = TvOverscanVertical),
        verticalArrangement = Arrangement.spacedBy(TvControlGap)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        TvSeekBar(player = player, onInteract = onInteract, onScrubbingChange = onScrubbingChange)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(TvControlGap),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TvControlIconButton(
                    icon = R.drawable.ic_replay_10,
                    label = R.string.rewind,
                    onClick = {
                        onInteract()
                        seekBack.onClick()
                    },
                    enabled = seekBack.isEnabled
                )
                IconButton(
                    onClick = {
                        onInteract()
                        playPause.onClick()
                    },
                    enabled = playPause.isEnabled,
                    modifier = Modifier
                        .size(IconButtonDefaults.LargeButtonSize)
                        .focusRequester(playFocus)
                ) {
                    Icon(
                        painter = painterResource(if (playPause.showPlay) R.drawable.ic_play else R.drawable.ic_pause),
                        contentDescription = stringResource(if (playPause.showPlay) R.string.play else R.string.pause),
                        modifier = Modifier.size(IconButtonDefaults.LargeIconSize)
                    )
                }
                TvControlIconButton(
                    icon = R.drawable.ic_forward_10,
                    label = R.string.fast_forward,
                    onClick = {
                        onInteract()
                        seekForward.onClick()
                    },
                    enabled = seekForward.isEnabled
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(TvItemSpacing)) {
                TvControlIconButton(
                    icon = R.drawable.ic_audiotrack,
                    label = R.string.audio,
                    onClick = {
                        onInteract()
                        onAudio()
                    },
                    enabled = hasMultipleAudio
                )
                TvControlIconButton(
                    icon = R.drawable.ic_subtitles,
                    label = R.string.subtitles,
                    onClick = {
                        onInteract()
                        onSubtitles()
                    },
                    enabled = hasSubtitles
                )
            }
        }
    }
}

@Composable
private fun TvSeekBar(
    player: ExoPlayer,
    onInteract: () -> Unit,
    onScrubbingChange: (Boolean) -> Unit
) {
    val progress = rememberProgressStateWithTickInterval(player, PROGRESS_TICK_MS)
    if (progress.durationMs <= 0) return
    var focused by remember { mutableStateOf(false) }
    var scrubPositionMs by remember(player) { mutableStateOf<Long?>(null) }
    val activeColor = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val progressLabel = stringResource(R.string.playback_progress)

    fun finishScrub() {
        val target = scrubPositionMs ?: return
        scrubPositionMs = null
        player.seekTo(target)
        player.setScrubbingModeEnabled(false)
        onScrubbingChange(false)
    }

    DisposableEffect(player) {
        onDispose {
            if (scrubPositionMs != null) {
                player.setScrubbingModeEnabled(false)
                onScrubbingChange(false)
            }
        }
    }

    val displayedPositionMs = scrubPositionMs ?: progress.currentPositionMs
    val fraction = (displayedPositionMs.toFloat() / progress.durationMs).coerceIn(0f, 1f)

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TvControlGap)
    ) {
        Text(
            text = elapsed(displayedPositionMs),
            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = TABULAR_FIGURES)
        )
        Canvas(
            modifier = Modifier
                .weight(1f)
                .height(TvSeekBarHeight)
                .semantics { contentDescription = progressLabel }
                .onFocusChanged {
                    focused = it.isFocused
                    if (!it.isFocused) finishScrub()
                }
                .focusable()
                .onKeyEvent { event ->
                    when (event.key) {
                        Key.DirectionLeft, Key.DirectionRight -> when (event.type) {
                            KeyEventType.KeyDown -> {
                                onInteract()
                                val delta = if (event.key == Key.DirectionLeft) -TV_SCRUB_STEP_MS else TV_SCRUB_STEP_MS
                                if (scrubPositionMs == null) {
                                    player.setScrubbingModeEnabled(true)
                                    onScrubbingChange(true)
                                }
                                val target = ((scrubPositionMs ?: progress.currentPositionMs) + delta).coerceIn(0L, progress.durationMs)
                                scrubPositionMs = target
                                player.seekTo(target)
                                true
                            }
                            KeyEventType.KeyUp -> {
                                finishScrub()
                                onInteract()
                                true
                            }
                            else -> false
                        }
                        Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> if (event.type == KeyEventType.KeyDown) {
                            finishScrub()
                            Util.handlePlayPauseButtonAction(player)
                            onInteract()
                            true
                        } else {
                            false
                        }
                        else -> false
                    }
                }
        ) {
            val y = size.height / 2f
            val stroke = (if (focused) TvSeekTrackFocused else TvSeekTrackUnfocused).toPx()
            drawLine(
                color = trackColor,
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = stroke,
                cap = StrokeCap.Round
            )
            val endX = size.width * fraction
            drawLine(
                color = activeColor,
                start = Offset(0f, y),
                end = Offset(endX, y),
                strokeWidth = stroke,
                cap = StrokeCap.Round
            )
            if (focused) {
                drawCircle(
                    color = activeColor,
                    radius = TvSeekThumbRadius.toPx(),
                    center = Offset(endX, y)
                )
            }
        }
        Text(
            text = elapsed(progress.durationMs),
            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = TABULAR_FIGURES)
        )
    }
}

@Composable
private fun TvControlIconButton(
    @DrawableRes icon: Int,
    @StringRes label: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    IconButton(onClick = onClick, enabled = enabled, modifier = modifier) {
        Icon(painter = painterResource(icon), contentDescription = stringResource(label))
    }
}

@Composable
private fun TvSubtitleSync(
    delayMs: Long,
    onShift: (later: Boolean) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.extraLarge,
        colors = SurfaceDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = TvOverlayPadding, vertical = TvItemSpacing),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TvItemSpacing)
        ) {
            TvControlIconButton(
                icon = R.drawable.ic_remove,
                label = R.string.subtitle_sync_earlier,
                onClick = { onShift(false) }
            )
            Column(
                modifier = Modifier.padding(horizontal = TvItemSpacing),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(text = stringResource(R.string.subtitle_sync), style = MaterialTheme.typography.labelLarge)
                Text(
                    text = stringResource(R.string.subtitle_sync_value, delayMs / 1000f),
                    style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = TABULAR_FIGURES)
                )
            }
            TvControlIconButton(
                icon = R.drawable.ic_add,
                label = R.string.subtitle_sync_later,
                onClick = { onShift(true) },
                modifier = Modifier.focusRequester(focus)
            )
            TvControlIconButton(
                icon = R.drawable.ic_close,
                label = R.string.close,
                onClick = onClose
            )
        }
    }
}

@Composable
private fun TvNextVideo(name: String, onPlay: () -> Unit, modifier: Modifier = Modifier) {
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
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        colors = SurfaceDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(TvOverlayPadding), verticalArrangement = Arrangement.spacedBy(TvItemSpacing)) {
            Text(text = stringResource(R.string.next_video), style = MaterialTheme.typography.labelLarge)
            Text(text = name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                text = pluralStringResource(R.plurals.next_video_in, remaining, remaining),
                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = TABULAR_FIGURES),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(onClick = onPlay, modifier = Modifier.focusRequester(focus)) {
                Text(text = stringResource(R.string.play))
            }
        }
    }
}

@Composable
private fun TvFrameRateNotice(onPlay: () -> Unit, modifier: Modifier = Modifier) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        colors = SurfaceDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(TvOverlayPadding), verticalArrangement = Arrangement.spacedBy(TvItemSpacing)) {
            Text(text = stringResource(R.string.refresh_rate_changing), style = MaterialTheme.typography.titleMedium)
            Button(onClick = onPlay, modifier = Modifier.focusRequester(focus)) {
                Text(text = stringResource(R.string.play))
            }
        }
    }
}
