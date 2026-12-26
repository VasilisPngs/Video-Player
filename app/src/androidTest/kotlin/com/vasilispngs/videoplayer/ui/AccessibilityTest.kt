@file:OptIn(UnstableApi::class)

package com.vasilispngs.videoplayer.ui

import android.graphics.Bitmap
import android.os.Looper
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.annotation.OptIn
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.tryPerformAccessibilityChecks
import androidx.core.net.toUri
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.common.util.UnstableApi
import androidx.test.platform.app.InstrumentationRegistry
import com.vasilispngs.videoplayer.R
import com.vasilispngs.videoplayer.data.Entry
import com.vasilispngs.videoplayer.data.ErrorCode
import com.vasilispngs.videoplayer.data.Kind
import com.vasilispngs.videoplayer.data.Playback
import com.vasilispngs.videoplayer.data.ThemeMode
import com.vasilispngs.videoplayer.data.Thumbnails
import com.vasilispngs.videoplayer.data.Volume
import com.vasilispngs.videoplayer.ui.theme.VideoPlayerTheme
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.io.File

class AccessibilityTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var dark by mutableStateOf(false)

    private val thumbnails = Thumbnails(InstrumentationRegistry.getInstrumentation().targetContext)

    @Before
    fun enableAccessibilityChecks() {
        compose.enableAccessibilityChecks()
    }

    @Test
    fun home() {
        showHome(
            volumes = listOf(Volume("SanDisk", "file:///storage/usb".toUri())),
            inProgress = listOf(Playback(uri = "file:///storage/usb/Movie.mkv", size = SIZE, positionMs = POSITION, durationMs = DURATION)),
            allFiles = false
        )
        checkLightAndDark("home")
    }

    @Test
    fun emptyHome() {
        showHome(volumes = emptyList(), inProgress = emptyList(), allFiles = true)
        checkLightAndDark("empty_home")
    }

    @Test
    fun settings() {
        show {
            SettingsContent(
                themeMode = ThemeMode.System,
                listState = rememberLazyListState(),
                barState = rememberTopAppBarState(),
                focus = remember { FocusRequester() },
                onSubtitles = {},
                onThemeMode = {}
            )
        }
        checkLightAndDark("settings")
        compose.onNodeWithText(string(R.string.theme)).performClick()
        checkLightAndDark("settings_theme")
    }

    @Test
    fun appUpdateAvailable() {
        show {
            val snackbarHostState = remember { SnackbarHostState() }
            LaunchedEffect(Unit) {
                snackbarHostState.showSnackbar(
                    message = string(R.string.self_update_available),
                    actionLabel = string(R.string.self_update_action),
                    duration = SnackbarDuration.Indefinite
                )
            }
            HomeContent(
                volumes = listOf(Volume("SanDisk", "file:///storage/usb".toUri())),
                inProgress = emptyList(),
                allFiles = true,
                onAllFiles = {},
                thumbnails = thumbnails,
                listState = rememberLazyListState(),
                barState = rememberTopAppBarState(),
                focus = remember { FocusRequester() },
                onOpen = {},
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
            )
        }
        compose.onNodeWithText(string(R.string.self_update_action)).assertIsDisplayed()
        checkLightAndDark("app_update_available")
    }

    @Test
    fun folder() {
        showFolder(
            Listing.Loaded(
                listOf(
                    Entry("Season 1", "file:///storage/usb/Season%201".toUri(), Kind.Folder, 0),
                    Entry("Movie.mkv", "file:///storage/usb/Movie.mkv".toUri(), Kind.Video, SIZE),
                    Entry("Watched.mkv", "file:///storage/usb/Watched.mkv".toUri(), Kind.Video, SIZE),
                    Entry("Movie.el.srt", "file:///storage/usb/Movie.el.srt".toUri(), Kind.File, 1)
                )
            ),
            progress = mapOf(
                ("file:///storage/usb/Movie.mkv" to SIZE) to Playback(
                    uri = "file:///storage/usb/Movie.mkv",
                    size = SIZE,
                    positionMs = POSITION,
                    durationMs = DURATION
                ),
                ("file:///storage/usb/Watched.mkv" to SIZE) to Playback(
                    uri = "file:///storage/usb/Watched.mkv",
                    size = SIZE,
                    durationMs = DURATION,
                    watched = true
                )
            )
        )
        checkLightAndDark("folder")
    }

    @Test
    fun emptyFolder() {
        showFolder(Listing.Loaded(emptyList()))
        checkLightAndDark("empty_folder")
    }

    @Test
    fun loadingFolder() {
        showFolder(Listing.Loading)
        checkLightAndDark("loading_folder")
    }

    @Test
    fun failedFolder() {
        showFolder(Listing.Failed(ErrorCode.Named("STATUS_ACCESS_DENIED")))
        compose.onNodeWithText(string(R.string.try_again)).assertIsDisplayed()
        checkLightAndDark("failed_folder")
    }

    @Test
    fun playerControls() {
        compose.setContent {
            val player = remember { PreviewPlayer() }
            val playFocus = remember { FocusRequester() }
            VideoPlayerTheme(darkTheme = true) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.scrim,
                    contentColor = MaterialTheme.colorScheme.onSurface
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        PlayerTopControls(
                            player = player,
                            insets = WindowInsets.safeDrawing,
                            audioEnabled = true,
                            subtitlesEnabled = true,
                            onExit = {},
                            onAudio = {},
                            onSubtitles = {},
                            modifier = Modifier.align(Alignment.TopCenter)
                        )
                        PlayerCenterControls(
                            player = player,
                            insets = WindowInsets.safeDrawing,
                            playFocus = playFocus,
                            onInteraction = {},
                            modifier = Modifier.align(Alignment.Center)
                        )
                        PlayerBottomControls(
                            player = player,
                            title = "Movie.mkv",
                            insets = WindowInsets.safeDrawing,
                            onScrubStart = {},
                            onScrubEnd = {},
                            modifier = Modifier.align(Alignment.BottomCenter)
                        )
                    }
                }
            }
        }
        compose.onNodeWithText("Movie.mkv").assertIsDisplayed()
        compose.onRoot().tryPerformAccessibilityChecks()
        screenshot("player_controls_dark")
    }

    @Test
    fun playbackError() {
        show {
            Surface {
                PlaybackError(
                    code = ErrorCode.Named("ERROR_CODE_IO_FILE_NOT_FOUND"),
                    insets = WindowInsets.safeDrawing,
                    onRetry = {},
                    onBack = {}
                )
            }
        }
        compose.onNodeWithText(string(R.string.try_again)).assertIsDisplayed()
        checkLightAndDark("playback_error")
    }

    @Test
    fun subtitleSync() {
        show {
            Surface(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing),
                    contentAlignment = Alignment.TopCenter
                ) {
                    SubtitleSync(delayMs = 500L, onShift = {}, onReset = {}, onClose = {})
                }
            }
        }
        checkLightAndDark("subtitle_sync")
    }

    private fun showHome(volumes: List<Volume>, inProgress: List<Playback>, allFiles: Boolean) = show {
        HomeContent(
            volumes = volumes,
            inProgress = inProgress,
            allFiles = allFiles,
            onAllFiles = {},
            thumbnails = thumbnails,
            listState = rememberLazyListState(),
            barState = rememberTopAppBarState(),
            focus = remember { FocusRequester() },
            onOpen = {}
        )
    }

    private fun showFolder(listing: Listing, progress: Map<Pair<String, Long>, Playback> = emptyMap()) = show {
        FolderContent(
            title = "SanDisk",
            listing = listing,
            thumbnails = thumbnails,
            onOpen = {},
            onBack = {},
            progress = progress
        )
    }

    private fun show(content: @Composable () -> Unit) {
        compose.setContent {
            VideoPlayerTheme(darkTheme = dark) { content() }
        }
    }

    private fun checkLightAndDark(name: String) {
        dark = false
        compose.onRoot().tryPerformAccessibilityChecks()
        screenshot("${name}_light")
        dark = true
        compose.onRoot().tryPerformAccessibilityChecks()
        screenshot("${name}_dark")
    }

    private fun screenshot(name: String) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val dir = File(
            InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")
                ?: "/sdcard/Android/media/${instrumentation.targetContext.packageName}/additional_test_output"
        )
        check(dir.exists() || dir.mkdirs())
        compose.waitForIdle()
        SystemClock.sleep(100)
        val bitmap = instrumentation.uiAutomation.takeScreenshot() ?: return
        try {
            check(File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) })
        } finally {
            bitmap.recycle()
        }
    }

    private fun string(@StringRes id: Int): String = compose.activity.getString(id)

    private class PreviewPlayer : SimpleBasePlayer(Looper.getMainLooper()) {
        override fun getState(): State = State.Builder()
            .setAvailableCommands(
                Player.Commands.Builder()
                    .addAll(
                        Player.COMMAND_PLAY_PAUSE,
                        Player.COMMAND_SEEK_BACK,
                        Player.COMMAND_SEEK_FORWARD,
                        Player.COMMAND_GET_TIMELINE,
                        Player.COMMAND_GET_CURRENT_MEDIA_ITEM,
                        Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM
                    )
                    .build()
            )
            .setPlayWhenReady(true, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
            .setPlaybackState(Player.STATE_READY)
            .setSeekBackIncrementMs(SEEK_INCREMENT_MS)
            .setSeekForwardIncrementMs(SEEK_INCREMENT_MS)
            .setPlaylist(
                listOf(
                    MediaItemData.Builder("preview")
                        .setDurationUs(DURATION * 1_000L)
                        .setIsSeekable(true)
                        .build()
                )
            )
            .setContentPositionMs(POSITION)
            .build()
    }

    private companion object {
        const val SIZE = 4_000_000_000L
        const val POSITION = 1_800_000L
        const val DURATION = 7_200_000L
        const val SEEK_INCREMENT_MS = 10_000L
    }
}
