@file:OptIn(UnstableApi::class)

package com.vasilispngs.videoplayer.ui

import android.hardware.display.DisplayManager
import android.net.Uri
import android.os.SystemClock
import android.text.format.DateUtils
import android.view.accessibility.CaptioningManager
import androidx.annotation.DrawableRes
import androidx.annotation.OptIn
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.CapturedAnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scrim
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.keepScreenOn
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInputModeManager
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
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.text.SubtitleStyle
import androidx.media3.common.util.ExperimentalApi
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.session.MediaSession
import androidx.media3.ui.DefaultTrackNameProvider
import androidx.media3.ui.PlayerControlView
import androidx.media3.ui.SubtitleView
import androidx.media3.ui.compose.ContentFrame
import androidx.media3.ui.compose.SURFACE_TYPE_SURFACE_VIEW
import androidx.media3.ui.compose.material3.indicator.ProgressSlider
import androidx.media3.ui.compose.state.PlayPauseButtonState
import androidx.media3.ui.compose.state.SeekBackButtonState
import androidx.media3.ui.compose.state.SeekForwardButtonState
import androidx.media3.ui.compose.state.rememberCuesState
import androidx.media3.ui.compose.state.rememberErrorState
import androidx.media3.ui.compose.state.rememberPlayPauseButtonState
import androidx.media3.ui.compose.state.rememberProgressStateWithTickInterval
import androidx.media3.ui.compose.state.rememberSeekBackButtonState
import androidx.media3.ui.compose.state.rememberSeekForwardButtonState
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.vasilispngs.videoplayer.R
import com.vasilispngs.videoplayer.data.ErrorCode
import com.vasilispngs.videoplayer.data.fileName
import com.vasilispngs.videoplayer.player.audio
import com.vasilispngs.videoplayer.player.buildPlayer
import com.vasilispngs.videoplayer.player.detectFrameRate
import com.vasilispngs.videoplayer.player.matchFrameRate
import com.vasilispngs.videoplayer.player.text
import com.vasilispngs.videoplayer.ui.theme.VideoPlayerTheme
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private const val NEXT_COUNTDOWN_SECONDS = 10
private const val PROGRESS_TICK_MS = 1_000L
private const val CHECKPOINT_INTERVAL_MS = 15_000L
private const val SEEK_STREAK_WINDOW_MS = 1_000L
private const val BASE_SEEK_STEP_MS = 10_000L

private fun seekStepMs(streak: Int): Long = when {
    streak <= 3 -> BASE_SEEK_STEP_MS
    streak <= 7 -> 30_000L
    streak <= 12 -> 60_000L
    else -> 300_000L
}

private enum class Menu { Audio, Subtitles }

@Composable
fun PlayerScreen(viewModel: PlayerViewModel, onExit: () -> Unit, onNext: (Uri) -> Unit) {
    val context = LocalContext.current
    val window = LocalWindow.current
    val displayManager = remember(context) { context.getSystemService(DisplayManager::class.java) }
    val scope = rememberCoroutineScope()
    var player by remember { mutableStateOf<Player?>(null) }
    var frameRateNotice by remember { mutableStateOf<CompletableDeferred<Unit>?>(null) }
    var pausedOnResume by remember { mutableStateOf(false) }
    var attempt by remember(viewModel) { mutableIntStateOf(0) }
    val failure by viewModel.failure.collectAsStateWithLifecycle()
    val onRetry: () -> Unit = { attempt++ }

    DisposableEffect(window) {
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    LifecycleStartEffect(viewModel, attempt) {
        if (attempt > 0) viewModel.prepareRetry()
        val exo = buildPlayer(context, viewModel.delay)
        val session = MediaSession.Builder(context, exo).setId(viewModel.uri.toString()).build()
        pausedOnResume = false
        player = exo
        val start = scope.launch {
            val result = viewModel.start(exo) { frameRate ->
                window?.matchFrameRate(displayManager, frameRate) { frameRateNotice = it }
            }
            pausedOnResume = result.pausedOnResume
            if (result.detectFrameRate) {
                val measured = exo.detectFrameRate()
                var resumeAfterSwitch = false
                window?.matchFrameRate(displayManager, measured) { notice ->
                    if (notice != null) {
                        resumeAfterSwitch = exo.playWhenReady
                        if (!exo.isReleased) exo.playWhenReady = false
                    } else if (resumeAfterSwitch) {
                        resumeAfterSwitch = false
                        if (!exo.isReleased) exo.playWhenReady = true
                    }
                    frameRateNotice = notice
                }
            }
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
            frameRateNotice = null
            viewModel.stop(exo)
            viewModel.delay.onChanged = null
            session.release()
            exo.release()
            pausedOnResume = false
            player = null
        }
    }

    VideoPlayerTheme(darkTheme = true) {
        val insets = overlayInsets()
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.scrim) {
            player?.let {
                PlayerContent(
                    player = it,
                    viewModel = viewModel,
                    failure = failure,
                    frameRateNotice = frameRateNotice,
                    pausedOnResume = pausedOnResume,
                    onRetry = onRetry,
                    onExit = onExit,
                    onNext = onNext
                )
            } ?: failure?.let {
                PlaybackError(code = it, insets = insets, onRetry = onRetry, onBack = onExit)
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

@kotlin.OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PlayerContent(
    player: Player,
    viewModel: PlayerViewModel,
    failure: ErrorCode?,
    frameRateNotice: CompletableDeferred<Unit>?,
    pausedOnResume: Boolean,
    onRetry: () -> Unit,
    onExit: () -> Unit,
    onNext: (Uri) -> Unit
) {
    val subtitleDelay by viewModel.subtitleDelayMs.collectAsStateWithLifecycle()
    val playPause = rememberPlayPauseButtonState(player)
    val seekBack = rememberSeekBackButtonState(player)
    val seekForward = rememberSeekForwardButtonState(player)
    val error = rememberErrorState(player).error
    val playbackError = failure ?: error?.let { ErrorCode.Named(it.errorCodeName) }
    val exit by rememberUpdatedState(onExit)
    val insets = overlayInsets()
    val television = isTelevision()
    val inputModeManager = LocalInputModeManager.current
    var controls by remember { mutableStateOf(false) }
    var focusControls by remember { mutableStateOf(false) }
    var scrubbing by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf<Menu?>(null) }
    var syncing by remember { mutableStateOf(false) }
    var next by remember { mutableStateOf<Uri?>(null) }
    var tracks by remember(player) { mutableStateOf(player.currentTracks) }
    var interactions by remember { mutableIntStateOf(0) }
    var rootFocused by remember { mutableStateOf(false) }
    var lastSeekKey by remember { mutableStateOf<Key?>(null) }
    var lastSeekAt by remember { mutableLongStateOf(0L) }
    var seekStreak by remember { mutableIntStateOf(0) }
    var seekEvent by remember { mutableIntStateOf(0) }
    var seekFeedback by remember { mutableStateOf<Pair<Long, Int>?>(null) }
    val root = remember { FocusRequester() }
    val playFocus = remember { FocusRequester() }
    val playing = !playPause.showPlay
    val fade = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    val hide = {
        root.requestFocus()
        controls = false
        syncing = false
        scrubbing = false
        seekFeedback = null
    }

    val hasError by rememberUpdatedState(playbackError != null)
    val switching = frameRateNotice != null
    val isSwitching by rememberUpdatedState(switching)
    val isSyncing by rememberUpdatedState(syncing)
    val hasNext by rememberUpdatedState(next != null)
    val controlsVisible by rememberUpdatedState(controls)

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onTracksChanged(currentTracks: Tracks) {
                tracks = currentTracks
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST && !isSwitching && !hasError && !hasNext && !isSyncing) {
                    controls = true
                    interactions++
                }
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

    LaunchedEffect(switching) { if (!switching) root.requestFocus() }

    LaunchedEffect(pausedOnResume) {
        if (pausedOnResume && playbackError == null && next == null) {
            controls = true
            if (inputModeManager.inputMode == InputMode.Keyboard) focusControls = true
        }
    }

    LaunchedEffect(playbackError != null, next != null) {
        if (playbackError != null || next != null) {
            controls = false
            syncing = false
            scrubbing = false
            seekFeedback = null
            menu = null
        }
    }

    LaunchedEffect(seekFeedback) {
        if (seekFeedback != null) {
            delay(SEEK_STREAK_WINDOW_MS)
            seekFeedback = null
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
            .pointerInput(player, television) {
                detectTapGestures(
                    onTap = {
                        if (controlsVisible || isSyncing) {
                            hide()
                        } else if (!hasError && !hasNext) {
                            controls = true
                            interactions++
                        }
                    },
                    onDoubleTap = if (television) {
                        null
                    } else {
                        { offset ->
                            if (!hasError && !hasNext && !isSyncing && !isSwitching) {
                                val forward = offset.x >= size.width / 2f
                                if (forward && seekForward.isEnabled) {
                                    seekForward.onClick()
                                    seekFeedback = BASE_SEEK_STEP_MS to ++seekEvent
                                    if (controlsVisible) interactions++
                                } else if (!forward && seekBack.isEnabled) {
                                    seekBack.onClick()
                                    seekFeedback = -BASE_SEEK_STEP_MS to ++seekEvent
                                    if (controlsVisible) interactions++
                                }
                            }
                        }
                    }
                )
            }
            .onFocusChanged { rootFocused = it.isFocused }
            .focusRequester(root)
            .focusable()
            .onKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                interactions++
                if (!rootFocused || hasError) return@onKeyEvent false
                when (event.key) {
                    Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                        Util.handlePlayPauseButtonAction(player)
                        controls = !player.playWhenReady
                    }
                    Key.DirectionLeft, Key.DirectionRight, Key.MediaRewind, Key.MediaFastForward -> {
                        val now = SystemClock.elapsedRealtime()
                        seekStreak = if (event.key == lastSeekKey && now - lastSeekAt <= SEEK_STREAK_WINDOW_MS) {
                            seekStreak + 1
                        } else {
                            1
                        }
                        lastSeekKey = event.key
                        lastSeekAt = now
                        val step = seekStepMs(seekStreak)
                        val forward = event.key == Key.DirectionRight || event.key == Key.MediaFastForward
                        val delta = if (forward) step else -step
                        if (step == BASE_SEEK_STEP_MS) {
                            if (forward) {
                                if (seekForward.isEnabled) {
                                    seekForward.onClick()
                                    seekFeedback = delta to ++seekEvent
                                }
                            } else if (seekBack.isEnabled) {
                                seekBack.onClick()
                                seekFeedback = delta to ++seekEvent
                            }
                        } else if (player.isCommandAvailable(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)) {
                            val duration = player.duration
                            val raw = player.currentPosition + delta
                            val target = if (duration != C.TIME_UNSET && duration > 0L) raw.coerceIn(0L, duration) else raw.coerceAtLeast(0L)
                            player.seekTo(target)
                            seekFeedback = delta to ++seekEvent
                        }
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
        AnimatedVisibility(
            visible = playPause.showBuffering && playbackError == null,
            modifier = Modifier.align(Alignment.Center),
            enter = fadeIn(fade),
            exit = fadeOut(fade)
        ) {
            LoadingIndicator()
        }
        AnimatedVisibility(
            visible = controls,
            modifier = Modifier.matchParentSize(),
            enter = fadeIn(fade),
            exit = fadeOut(fade)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Controls(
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
                    insets = insets,
                    onBack = onExit,
                    onAudio = { menu = Menu.Audio },
                    onSubtitles = { menu = Menu.Subtitles }
                )
            }
        }
        CapturedAnimatedVisibility(
            visible = seekFeedback != null && !syncing,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(insets.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
            enter = fadeIn(fade),
            exit = fadeOut(fade)
        ) {
            seekFeedback?.let { (delta, _) -> SeekStepBadge(deltaMs = delta) }
        }
        CapturedAnimatedVisibility(
            visible = syncing,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(insets.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
            enter = fadeIn(fade),
            exit = fadeOut(fade)
        ) {
            SubtitleSync(
                delayMs = subtitleDelay,
                onShift = viewModel::shiftSubtitles,
                onReset = viewModel::resetSubtitles,
                onClose = hide
            )
        }
        CapturedAnimatedVisibility(
            visible = next != null,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .windowInsetsPadding(insets.only(WindowInsetsSides.Bottom + WindowInsetsSides.End)),
            enter = fadeIn(fade),
            exit = fadeOut(fade)
        ) {
            next?.let { upcoming ->
                NextVideo(
                    name = upcoming.fileName,
                    onPlay = {
                        viewModel.stop(player)
                        player.stop()
                        onNext(upcoming)
                    },
                    onCancel = {
                        next = null
                        exit()
                    }
                )
            }
        }
        CapturedAnimatedVisibility(
            visible = frameRateNotice != null,
            modifier = Modifier
                .align(Alignment.Center)
                .windowInsetsPadding(insets),
            enter = fadeIn(fade),
            exit = fadeOut(fade)
        ) {
            frameRateNotice?.let { notice ->
                FrameRateNotice(onPlay = { notice.complete(Unit) })
            }
        }
        CapturedAnimatedVisibility(
            visible = playbackError != null,
            modifier = Modifier.matchParentSize(),
            enter = fadeIn(fade),
            exit = fadeOut(fade)
        ) {
            playbackError?.let {
                PlaybackError(code = it, insets = insets, onRetry = onRetry, onBack = onExit)
            }
        }
    }

    when (menu) {
        Menu.Audio -> OptionDialog<Tracks.Group?>(
            title = stringResource(R.string.audio),
            options = tracks.audio,
            current = tracks.audio.firstOrNull(Tracks.Group::isSelected),
            onDismiss = { menu = null },
            onSelect = { group ->
                menu = null
                group?.let { viewModel.selectAudio(player, it) }
            },
            label = { group -> group?.let { trackName(it) }.orEmpty() }
        )
        Menu.Subtitles -> {
            val current = tracks.text.firstOrNull(Tracks.Group::isSelected)
            OptionDialog<Tracks.Group?>(
                title = stringResource(R.string.subtitles),
                options = listOf(null) + tracks.text,
                current = current,
                onDismiss = { menu = null },
                onSelect = {
                    menu = null
                    viewModel.selectText(player, it)
                },
                label = { group -> group?.let { trackName(it) } ?: stringResource(R.string.subtitles_off) },
                extraButton = {
                    TextButton(
                        onClick = {
                            menu = null
                            controls = false
                            syncing = true
                        },
                        enabled = current != null,
                        shapes = ButtonDefaults.shapes()
                    ) {
                        Text(text = stringResource(R.string.subtitle_sync))
                    }
                }
            )
        }
        null -> Unit
    }
}

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BoxScope.Controls(
    player: Player,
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
    insets: WindowInsets,
    onBack: () -> Unit,
    onAudio: () -> Unit,
    onSubtitles: () -> Unit
) {
    LaunchedEffect(focusControls) {
        if (focusControls) {
            playFocus.requestFocus()
            onControlsFocused()
        }
    }
    Scrim(contentDescription = null, modifier = Modifier.matchParentSize(), onClick = null)
    BarAction(
        icon = R.drawable.ic_arrow_back,
        label = stringResource(R.string.back),
        onClick = onBack,
        modifier = Modifier
            .align(Alignment.TopStart)
            .windowInsetsPadding(insets.only(WindowInsetsSides.Top + WindowInsetsSides.Start))
    )
    Column(
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .windowInsetsPadding(insets.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)),
        verticalArrangement = Arrangement.spacedBy(ContentMargin)
    ) {
        Text(text = title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        PlaybackProgress(player = player, onInteract = onInteract, onScrubbingChange = onScrubbingChange)
        Layout(
            modifier = Modifier.fillMaxWidth(),
            content = {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(ContentMargin),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ControlButton(
                        icon = R.drawable.ic_replay_10,
                        label = R.string.rewind,
                        onClick = {
                            onInteract()
                            seekBack.onClick()
                        },
                        enabled = seekBack.isEnabled
                    )
                    val playDescription = stringResource(if (playPause.showPlay) R.string.play else R.string.pause)
                    ActionTooltip(label = playDescription) {
                        FilledIconButton(
                            onClick = {
                                onInteract()
                                playPause.onClick()
                            },
                            shapes = IconButtonDefaults.shapes(IconButtonDefaults.mediumRoundShape, IconButtonDefaults.mediumPressedShape),
                            modifier = Modifier
                                .size(IconButtonDefaults.mediumContainerSize())
                                .focusRequester(playFocus),
                            enabled = playPause.isEnabled
                        ) {
                            Icon(
                                painter = painterResource(if (playPause.showPlay) R.drawable.ic_play else R.drawable.ic_pause),
                                contentDescription = playDescription,
                                modifier = Modifier.size(IconButtonDefaults.mediumIconSize)
                            )
                        }
                    }
                    ControlButton(
                        icon = R.drawable.ic_forward_10,
                        label = R.string.fast_forward,
                        onClick = {
                            onInteract()
                            seekForward.onClick()
                        },
                        enabled = seekForward.isEnabled
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(SmallSpacing)) {
                    ControlButton(
                        icon = R.drawable.ic_audiotrack,
                        label = R.string.audio,
                        onClick = {
                            onInteract()
                            onAudio()
                        },
                        enabled = hasMultipleAudio
                    )
                    ControlButton(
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
        ) { measurables, constraints ->
            val loose = constraints.copy(minWidth = 0)
            val center = measurables[0].measure(loose)
            val trailing = measurables[1].measure(loose)
            val width = constraints.maxWidth
            val height = maxOf(center.height, trailing.height)
            val gap = SmallSpacing.roundToPx()
            val trailingX = (width - trailing.width).coerceAtLeast(0)
            val centerX = minOf((width - center.width) / 2, trailingX - gap - center.width).coerceAtLeast(0)
            layout(width, height) {
                center.placeRelative(centerX, (height - center.height) / 2)
                trailing.placeRelative(trailingX, (height - trailing.height) / 2)
            }
        }
    }
}

@OptIn(ExperimentalApi::class)
@Composable
private fun PlaybackProgress(
    player: Player,
    onInteract: () -> Unit,
    onScrubbingChange: (Boolean) -> Unit
) {
    val progress = rememberProgressStateWithTickInterval(player, PROGRESS_TICK_MS)
    if (progress.durationMs <= 0) return
    var scrubbingFraction by remember(player) { mutableStateOf<Float?>(null) }
    val positionMs = scrubbingFraction?.let { (it * progress.durationMs).toLong() } ?: progress.currentPositionMs
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(ContentMargin)) {
        Text(text = elapsed(positionMs), style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = TABULAR_FIGURES))
        ProgressSlider(
            player = player,
            modifier = Modifier.weight(1f),
            onValueChange = { fraction ->
                scrubbingFraction = fraction
                onScrubbingChange(true)
                onInteract()
            },
            onValueChangeFinished = {
                scrubbingFraction = null
                onScrubbingChange(false)
                onInteract()
            }
        )
        Text(text = elapsed(progress.durationMs), style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = TABULAR_FIGURES))
    }
}

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ControlButton(
    @DrawableRes icon: Int,
    @StringRes label: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tooltipPosition: TooltipAnchorPosition = TooltipAnchorPosition.Above
) {
    val description = stringResource(label)
    ActionTooltip(label = description, position = tooltipPosition) {
        FilledTonalIconButton(onClick = onClick, shapes = IconButtonDefaults.shapes(), modifier = modifier, enabled = enabled) {
            Icon(painter = painterResource(icon), contentDescription = description)
        }
    }
}

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SubtitleSync(
    delayMs: Long,
    onShift: (later: Boolean) -> Unit,
    onReset: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    HorizontalFloatingToolbar(expanded = true, modifier = modifier) {
        ControlButton(
            icon = R.drawable.ic_remove,
            label = R.string.subtitle_sync_earlier,
            onClick = { onShift(false) },
            tooltipPosition = TooltipAnchorPosition.Below
        )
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
            modifier = Modifier.focusRequester(focus),
            tooltipPosition = TooltipAnchorPosition.Below
        )
        ControlButton(
            icon = R.drawable.ic_restart_alt,
            label = R.string.subtitle_sync_reset,
            onClick = {
                focus.requestFocus()
                onReset()
            },
            enabled = delayMs != 0L,
            tooltipPosition = TooltipAnchorPosition.Below
        )
        ControlButton(
            icon = R.drawable.ic_close,
            label = R.string.close,
            onClick = onClose,
            tooltipPosition = TooltipAnchorPosition.Below
        )
    }
}

@Composable
private fun NextVideo(name: String, onPlay: () -> Unit, onCancel: () -> Unit, modifier: Modifier = Modifier) {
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
            Row(
                horizontalArrangement = Arrangement.spacedBy(SmallSpacing),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(onClick = onPlay, shapes = ButtonDefaults.shapes(), modifier = Modifier.focusRequester(focus)) {
                    Text(text = stringResource(R.string.play))
                }
                TextButton(onClick = onCancel, shapes = ButtonDefaults.shapes()) {
                    Text(text = stringResource(R.string.cancel))
                }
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

@Composable
private fun SeekStepBadge(deltaMs: Long, modifier: Modifier = Modifier) {
    val seconds = (deltaMs / 1_000L).toInt()
    val label = if (seconds % 60 == 0) {
        stringResource(R.string.seek_minutes, seconds / 60)
    } else {
        stringResource(R.string.seek_seconds, seconds)
    }
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.full,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = TABULAR_FIGURES),
            modifier = Modifier.padding(horizontal = ContentMargin, vertical = SmallSpacing)
        )
    }
}

@Composable
internal fun PlaybackError(code: ErrorCode, insets: WindowInsets, onRetry: () -> Unit, onBack: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Box(modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(insets.asPaddingValues())
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .heightIn(min = maxHeight),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                EmptyState(
                    symbol = R.drawable.ic_warning,
                    title = stringResource(R.string.playback_failed).withCode(code)
                )
                Button(
                    onClick = onRetry,
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.focusRequester(focus)
                ) {
                    Text(text = stringResource(R.string.try_again))
                }
            }
        }
        BarAction(
            icon = R.drawable.ic_arrow_back,
            label = stringResource(R.string.back),
            onClick = onBack,
            modifier = Modifier
                .align(Alignment.TopStart)
                .windowInsetsPadding(insets.only(WindowInsetsSides.Top + WindowInsetsSides.Start))
        )
    }
}

@Composable
private fun Subtitles(player: Player) {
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
private fun trackName(group: Tracks.Group): String {
    val resources = LocalResources.current
    val provider = remember(resources) { DefaultTrackNameProvider(resources) }
    val format = group.getTrackFormat(0)
    val name = provider.getTrackName(format)
    return format.label?.takeIf { it.isNotBlank() && it !in name }?.let { resources.getString(R.string.track_label, name, it) } ?: name
}

private fun elapsed(milliseconds: Long): String = DateUtils.formatElapsedTime(milliseconds.coerceAtLeast(0) / 1000)
