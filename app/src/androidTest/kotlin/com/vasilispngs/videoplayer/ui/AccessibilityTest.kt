package com.vasilispngs.videoplayer.ui

import androidx.activity.ComponentActivity
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.tryPerformAccessibilityChecks
import androidx.core.net.toUri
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
        checkLightAndDark()
    }

    @Test
    fun emptyHome() {
        showHome(volumes = emptyList(), inProgress = emptyList(), allFiles = true)
        checkLightAndDark()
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
        checkLightAndDark()
        compose.onNodeWithText(string(R.string.theme)).performClick()
        checkLightAndDark()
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
                focusOnOpen = true,
                onOpen = {},
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
            )
        }
        compose.onNodeWithText(string(R.string.self_update_action)).assertIsDisplayed()
        checkLightAndDark()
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
        checkLightAndDark()
    }

    @Test
    fun emptyFolder() {
        showFolder(Listing.Loaded(emptyList()))
        checkLightAndDark()
    }

    @Test
    fun loadingFolder() {
        showFolder(Listing.Loading)
        checkLightAndDark()
    }

    @Test
    fun failedFolder() {
        showFolder(Listing.Failed(ErrorCode.Named("STATUS_ACCESS_DENIED")))
        compose.onNodeWithText(string(R.string.try_again)).assertIsDisplayed()
        checkLightAndDark()
    }

    @Test
    fun playbackError() {
        show {
            Surface {
                PlaybackError(
                    code = ErrorCode.Named("ERROR_CODE_IO_FILE_NOT_FOUND"),
                    insets = WindowInsets(0),
                    onRetry = {},
                    onBack = {}
                )
            }
        }
        compose.onNodeWithText(string(R.string.try_again)).assertIsDisplayed()
        checkLightAndDark()
    }

    @Test
    fun subtitleSync() {
        show {
            Surface {
                SubtitleSync(delayMs = 500L, onShift = {}, onReset = {}, onClose = {})
            }
        }
        checkLightAndDark()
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
            focusOnOpen = true,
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

    private fun checkLightAndDark() {
        dark = false
        compose.onRoot().tryPerformAccessibilityChecks()
        dark = true
        compose.onRoot().tryPerformAccessibilityChecks()
    }

    private fun string(@StringRes id: Int): String = compose.activity.getString(id)

    private companion object {
        const val SIZE = 4_000_000_000L
        const val POSITION = 1_800_000L
        const val DURATION = 7_200_000L
    }
}
