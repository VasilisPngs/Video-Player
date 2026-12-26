@file:OptIn(UnstableApi::class, ExperimentalApi::class)

package com.vasilispngs.videoplayer.ui

import android.hardware.display.DisplayManager
import android.net.Uri
import android.os.SystemClock
import android.view.accessibility.CaptioningManager
import androidx.annotation.DrawableRes
import androidx.annotation.OptIn
import androidx.annotation.StringRes
import androidx.compose.animation.CapturedAnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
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
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.text.Cue
import androidx.media3.common.text.SubtitleStyle
import androidx.media3.common.util.ExperimentalApi
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.session.MediaSession
import androidx.media3.ui.DefaultTrackNameProvider
import androidx.media3.ui.PlayerControlView
import androidx.media3.ui.SubtitleView
import androidx.media3.ui.compose.SURFACE_TYPE_SURFACE_VIEW
import androidx.media3.ui.compose.material3.Player as MediaPlayer
import androidx.media3.ui.compose.material3.PlayerDefaults
import androidx.media3.ui.compose.material3.buttons.PlayPauseButton
import androidx.media3.ui.compose.material3.buttons.SeekBackButton
import androidx.media3.ui.compose.material3.buttons.SeekForwardButton
import androidx.media3.ui.compose.material3.indicator.BufferingIndicator
import androidx.media3.ui.compose.material3.indicator.ProgressSlider
import androidx.media3.ui.compose.state.SHOW_REPLAY_ON_ENDED
import androidx.media3.ui.compose.state.SHOW_RETRY_ON_ERROR
import androidx.media3.ui.compose.state.rememberCuesState
import androidx.media3.ui.compose.state.rememberErrorState
import androidx.media3.ui.compose.state.rememberPlayPauseButtonState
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private const val NEXT_COUNTDOWN_SECONDS = 10
private const val CHECKPOINT_INTERVAL_MS = 15_000L
private const val SEEK_STREAK_WINDOW_MS = 1_000L
private const val STEP_SEEK_SETTLE_MS = 350L
private const val BASE_SEEK_STEP_MS = 10_000L
private const val MAX_SUBTITLE_BOTTOM_PADDING_FRACTION = 0.5f

private fun seekStepMs(streak: Int): Long = when {
    streak <= 3 -> BASE_SEEK_STEP_MS
    streak <= 7 -> 30_000L
    streak <= 12 -> 60_000L
    else -> 300_000L
}

internal fun stepSeekTarget(
    currentPositionMs: Long,
    pendingTargetMs: Long?,
    deltaMs: Long,
    durationMs: Long
): Long {
    val raw = (pendingTargetMs ?: currentPositionMs) + deltaMs
    return if (durationMs != C.TIME_UNSET && durationMs > 0L) raw.coerceIn(0L, durationMs) else raw.coerceAtLeast(0L)
}

internal fun PlaybackException.isAudioOutputFailure(): Boolean =
    errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED ||
        errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED ||
        errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_OFFLOAD_INIT_FAILED ||
        errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_OFFLOAD_WRITE_FAILED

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
    var forceSoftwareAudio by remember(viewModel) { mutableStateOf(false) }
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

    LifecycleStartEffect(viewModel, attempt, forceSoftwareAudio) {
        if (attempt > 0 || forceSoftwareAudio) viewModel.prepareRetry()
        val exo = buildPlayer(context, viewModel.delay, forceSoftwareAudio)
        val audioFallback = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                if (!forceSoftwareAudio && error.isAudioOutputFailure()) forceSoftwareAudio = true
            }
        }
        exo.addListener(audioFallback)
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
            exo.removeListener(audioFallback)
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
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.scrim,
            contentColor = MaterialTheme.colorScheme.onSurface
        ) {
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

@kotlin.OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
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
    val scope = rememberCoroutineScope()
    val exoPlayer = player as? ExoPlayer
    val playPause = rememberPlayPauseButtonState(player)
    val error = rememberErrorState(player).error
    val playbackError = failure ?: error?.let { ErrorCode.Named(it.errorCodeName) }
    val exit by rememberUpdatedState(onExit)
    val insets = overlayInsets()
    val television = isTelevision()
    val inputModeManager = LocalInputModeManager.current
    var controls by remember { mutableStateOf(false) }
    var focusControls by remember { mutableStateOf(false) }
    var scrubbing by remember { mutableStateOf(false) }
    var stepSeeking by remember { mutableStateOf(false) }
    var pendingSeekTarget by remember(player) { mutableStateOf<Long?>(null) }
    var stepSeekSettle by remember(player) { mutableStateOf<Job?>(null) }
    var menu by remember { mutableStateOf<Menu?>(null) }
    var syncing by remember { mutableStateOf(false) }
    var next by remember { mutableStateOf<Uri?>(null) }
    var tracks by remember(player) { mutableStateOf(player.currentTracks) }
    var interactions by remember { mutableIntStateOf(0) }
    var rootFocused by remember { mutableStateOf(false) }
    var lastSeekKey by remember { mutableStateOf<Key?>(null) }
    var lastSeekAt by remember { mutableLongStateOf(0L) }
    var seekStreak by remember { mutableIntStateOf(0) }
    var bottomControlsTop by remember { mutableFloatStateOf(Float.POSITIVE_INFINITY) }
    var subtitlesTop by remember { mutableFloatStateOf(0f) }
    var subtitlesBottom by remember { mutableFloatStateOf(0f) }
    val root = remember { FocusRequester() }
    val playFocus = remember { FocusRequester() }
    val playing = !playPause.showPlay
    val fade = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    val subtitleFrameHeight = subtitlesBottom - subtitlesTop
    val targetSubtitleBottomPadding = if (controls && bottomControlsTop.isFinite() && subtitleFrameHeight > 0f) {
        val overlap = (subtitlesBottom - bottomControlsTop).coerceAtLeast(0f)
        maxOf(
            SubtitleView.DEFAULT_BOTTOM_PADDING_FRACTION,
            (overlap / subtitleFrameHeight).coerceAtMost(MAX_SUBTITLE_BOTTOM_PADDING_FRACTION)
        )
    } else {
        SubtitleView.DEFAULT_BOTTOM_PADDING_FRACTION
    }
    val subtitleBottomPadding = animateFloatAsState(
        targetValue = targetSubtitleBottomPadding,
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "subtitleBottomPadding"
    )
    val finishStepSeek: () -> Unit = {
        stepSeekSettle?.cancel()
        stepSeekSettle = null
        pendingSeekTarget = null
        if (stepSeeking) {
            stepSeeking = false
            if (exoPlayer != null && !exoPlayer.isReleased) {
                if (!scrubbing) exoPlayer.setScrubbingModeEnabled(false)
                exoPlayer.setSeekParameters(SeekParameters.CLOSEST_SYNC)
            }
        }
    }
    val stepSeek: (Long) -> Unit = { delta ->
        if (player.isCommandAvailable(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)) {
            val target = stepSeekTarget(player.currentPosition, pendingSeekTarget, delta, player.duration)
            pendingSeekTarget = target
            if (exoPlayer != null && !exoPlayer.isReleased) {
                exoPlayer.setSeekParameters(if (delta < 0L) SeekParameters.PREVIOUS_SYNC else SeekParameters.NEXT_SYNC)
                if (!scrubbing) {
                    stepSeeking = true
                    exoPlayer.setScrubbingModeEnabled(true)
                }
            }
            player.seekTo(target)
            stepSeekSettle?.cancel()
            stepSeekSettle = scope.launch {
                delay(STEP_SEEK_SETTLE_MS)
                finishStepSeek()
            }
        }
    }
    val hide = {
        root.requestFocus()
        controls = false
        syncing = false
        scrubbing = false
    }

    val hasError by rememberUpdatedState(playbackError != null)
    val switching = frameRateNotice != null
    val isSwitching by rememberUpdatedState(switching)
    val isSyncing by rememberUpdatedState(syncing)
    val hasNext by rememberUpdatedState(next != null)
    val controlsVisible by rememberUpdatedState(controls)
    val currentStepSeek by rememberUpdatedState(stepSeek)
    val currentFinishStepSeek by rememberUpdatedState(finishStepSeek)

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
        onDispose {
            currentFinishStepSeek()
            player.removeListener(listener)
        }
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
            finishStepSeek()
            controls = false
            syncing = false
            scrubbing = false
            menu = null
        }
    }

    LaunchedEffect(controls, interactions, playing, menu, scrubbing, stepSeeking) {
        if (controls && playing && menu == null && !scrubbing && !stepSeeking) {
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
                                val delta = if (forward) player.seekForwardIncrement else -player.seekBackIncrement
                                currentStepSeek(delta)
                                if (controlsVisible) interactions++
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
                        finishStepSeek()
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
                        stepSeek(if (forward) step else -step)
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
        MediaPlayer(
            player = player,
            modifier = Modifier.fillMaxSize(),
            surfaceType = SURFACE_TYPE_SURFACE_VIEW,
            subtitles = {
                Subtitles(
                    player = player,
                    bottomPaddingFraction = { subtitleBottomPadding.value },
                    onBoundsPositioned = { top, bottom ->
                        subtitlesTop = top
                        subtitlesBottom = bottom
                    }
                )
            },
            artwork = null,
            showControls = controls,
            topControls = {
                PlayerTopControls(
                    player = player,
                    insets = insets,
                    audioEnabled = tracks.audio.size > 1,
                    subtitlesEnabled = tracks.text.isNotEmpty(),
                    onExit = onExit,
                    onAudio = {
                        interactions++
                        menu = Menu.Audio
                    },
                    onSubtitles = {
                        interactions++
                        menu = Menu.Subtitles
                    }
                )
            },
            centerControls = {
                LaunchedEffect(focusControls) {
                    if (focusControls) {
                        playFocus.requestFocus()
                        focusControls = false
                    }
                }
                PlayerCenterControls(
                    player = player,
                    insets = insets,
                    playFocus = playFocus,
                    onInteraction = { interactions++ },
                    onPlayPause = finishStepSeek,
                    onStepSeek = stepSeek
                )
            },
            bottomControls = {
                PlayerBottomControls(
                    player = player,
                    title = viewModel.uri.fileName,
                    insets = insets,
                    onScrubStart = {
                        scrubbing = true
                        stepSeekSettle?.cancel()
                        stepSeekSettle = null
                        pendingSeekTarget = null
                        stepSeeking = false
                        if (exoPlayer != null && !exoPlayer.isReleased) {
                            exoPlayer.setSeekParameters(SeekParameters.CLOSEST_SYNC)
                        }
                        interactions++
                    },
                    onScrubEnd = {
                        scrubbing = false
                        interactions++
                    },
                    modifier = Modifier.onGloballyPositioned { bottomControlsTop = it.positionInRoot().y }
                )
            },
            errorOverlay = null
        )
        BufferingIndicator(
            player = if (playbackError == null && !controls) player else null,
            modifier = Modifier.align(Alignment.Center)
        ) {
            LoadingIndicator()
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
            onSelect = { group -> group?.let { viewModel.selectAudio(player, it) } },
            label = { group -> group?.let { trackName(it) }.orEmpty() }
        )
        Menu.Subtitles -> {
            val current = tracks.text.firstOrNull(Tracks.Group::isSelected)
            OptionDialog<Tracks.Group?>(
                title = stringResource(R.string.subtitles),
                options = listOf(null) + tracks.text,
                current = current,
                onDismiss = { menu = null },
                onSelect = { viewModel.selectText(player, it) },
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
private fun OverlayAction(
    @DrawableRes icon: Int,
    @StringRes label: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val description = stringResource(label)
    ActionTooltip(label = description, position = TooltipAnchorPosition.Below) {
        FilledTonalIconButton(onClick = onClick, shapes = IconButtonDefaults.shapes(), modifier = modifier, enabled = enabled) {
            Icon(painter = painterResource(icon), contentDescription = description)
        }
    }
}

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
        BarAction(
            icon = R.drawable.ic_remove,
            label = stringResource(R.string.subtitle_sync_earlier),
            onClick = { onShift(false) },
            tooltipBelow = true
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
        BarAction(
            icon = R.drawable.ic_add,
            label = stringResource(R.string.subtitle_sync_later),
            onClick = { onShift(true) },
            modifier = Modifier.focusRequester(focus),
            tooltipBelow = true
        )
        BarAction(
            icon = R.drawable.ic_restart_alt,
            label = stringResource(R.string.subtitle_sync_reset),
            onClick = {
                focus.requestFocus()
                onReset()
            },
            enabled = delayMs != 0L,
            tooltipBelow = true
        )
        BarAction(
            icon = R.drawable.ic_close,
            label = stringResource(R.string.close),
            onClick = onClose,
            tooltipBelow = true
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
internal fun PlaybackError(code: ErrorCode, insets: WindowInsets, onRetry: () -> Unit, onBack: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Box(modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(insets.asPaddingValues())
        ) {
            EmptyState(
                symbol = R.drawable.ic_warning,
                title = stringResource(R.string.playback_failed).withCode(code),
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .heightIn(min = maxHeight)
            ) {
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
internal fun PlayerTopControls(
    player: Player?,
    insets: WindowInsets,
    audioEnabled: Boolean,
    subtitlesEnabled: Boolean,
    onExit: () -> Unit,
    onAudio: () -> Unit,
    onSubtitles: () -> Unit,
    modifier: Modifier = Modifier
) {
    PlayerDefaults.TopControls(
        player = player,
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(insets.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
    ) {
        OverlayAction(
            icon = R.drawable.ic_arrow_back,
            label = R.string.back,
            onClick = onExit,
            modifier = Modifier.align(Alignment.CenterStart)
        )
        Row(
            modifier = Modifier.align(Alignment.CenterEnd),
            horizontalArrangement = Arrangement.spacedBy(SmallSpacing)
        ) {
            OverlayAction(
                icon = R.drawable.ic_audiotrack,
                label = R.string.audio,
                onClick = onAudio,
                enabled = audioEnabled
            )
            OverlayAction(
                icon = R.drawable.ic_subtitles,
                label = R.string.subtitles,
                onClick = onSubtitles,
                enabled = subtitlesEnabled
            )
        }
    }
}

@kotlin.OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PlayerCenterControls(
    player: Player?,
    insets: WindowInsets,
    playFocus: FocusRequester,
    onInteraction: () -> Unit,
    modifier: Modifier = Modifier,
    onPlayPause: () -> Unit = {},
    onStepSeek: ((Long) -> Unit)? = null
) {
    PlayerDefaults.CenterControls(
        player = player,
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(insets.only(WindowInsetsSides.Horizontal)),
        backSecondary = {},
        forwardSecondary = {},
        back = {
            SeekBackButton(
                player = player,
                painter = { painterResource(R.drawable.ic_replay_10) },
                colors = IconButtonDefaults.filledTonalIconButtonColors(),
                onClick = {
                    onInteraction()
                    if (onStepSeek != null) {
                        onStepSeek(-(player?.seekBackIncrement ?: BASE_SEEK_STEP_MS))
                    } else {
                        this.onClick()
                    }
                }
            )
        },
        central = {
            PlayPauseButton(
                player = player,
                modifier = Modifier
                    .size(IconButtonDefaults.mediumContainerSize())
                    .focusRequester(playFocus),
                displayMode = SHOW_REPLAY_ON_ENDED or SHOW_RETRY_ON_ERROR,
                painter = {
                    painterResource(
                        when {
                            showReplay || showRetry -> R.drawable.ic_restart_alt
                            showPlay -> R.drawable.ic_play
                            else -> R.drawable.ic_pause
                        }
                    )
                },
                iconSize = IconButtonDefaults.mediumIconSize,
                shape = IconButtonDefaults.mediumRoundShape,
                colors = IconButtonDefaults.filledIconButtonColors(),
                onClick = {
                    onInteraction()
                    onPlayPause()
                    this.onClick()
                }
            )
        },
        forward = {
            SeekForwardButton(
                player = player,
                painter = { painterResource(R.drawable.ic_forward_10) },
                colors = IconButtonDefaults.filledTonalIconButtonColors(),
                onClick = {
                    onInteraction()
                    if (onStepSeek != null) {
                        onStepSeek(player?.seekForwardIncrement ?: BASE_SEEK_STEP_MS)
                    } else {
                        this.onClick()
                    }
                }
            )
        }
    )
}

@Composable
internal fun PlayerBottomControls(
    player: Player?,
    title: String,
    insets: WindowInsets,
    onScrubStart: () -> Unit,
    onScrubEnd: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    val bottomScheme = remember(scheme) { scheme.copy(background = scheme.scrim) }
    MaterialTheme(colorScheme = bottomScheme) {
        PlayerDefaults.BottomControls(
            player = player,
            modifier = modifier
                .fillMaxWidth()
                .padding(top = ContentMargin)
                .windowInsetsPadding(insets.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)),
            above = {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            progressSlider = {
                ProgressSlider(
                    player = player,
                    onValueChange = { onScrubStart() },
                    onValueChangeFinished = onScrubEnd
                )
            }
        )
    }
}

@Composable
private fun Subtitles(
    player: Player,
    bottomPaddingFraction: () -> Float,
    onBoundsPositioned: (top: Float, bottom: Float) -> Unit
) {
    val context = LocalContext.current
    val view = remember(context) { SubtitleView(context) }
    val captioning: CaptioningManager? = remember(context) { context.getSystemService(CaptioningManager::class.java) }
    var style by remember(captioning) { mutableStateOf(captioning?.userStyle) }
    var scale by remember(captioning) { mutableFloatStateOf(captioning?.fontScale ?: 1f) }
    var appliedBottomPadding by remember(view) { mutableFloatStateOf(SubtitleView.DEFAULT_BOTTOM_PADDING_FRACTION) }
    var appliedCues by remember(view) { mutableStateOf<List<Cue>?>(null) }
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
    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { coordinates ->
                val top = coordinates.positionInRoot().y
                onBoundsPositioned(top, top + coordinates.size.height)
            }
    ) {
        AndroidView(
            factory = { view },
            modifier = Modifier.fillMaxSize(),
            update = {
                val fraction = bottomPaddingFraction()
                if (appliedBottomPadding != fraction) {
                    it.setBottomPaddingFraction(fraction)
                    appliedBottomPadding = fraction
                }
                if (appliedCues !== cues) {
                    it.setCues(cues)
                    appliedCues = cues
                }
            }
        )
    }
}

@Composable
private fun trackName(group: Tracks.Group): String {
    val resources = LocalResources.current
    val provider = remember(resources) { DefaultTrackNameProvider(resources) }
    val format = group.getTrackFormat(0)
    val name = provider.getTrackName(format)
    return format.label?.takeIf { it.isNotBlank() && it !in name }?.let { resources.getString(R.string.track_label, name, it) } ?: name
}
