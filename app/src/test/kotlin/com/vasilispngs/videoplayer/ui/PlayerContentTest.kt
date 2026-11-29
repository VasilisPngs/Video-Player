package com.vasilispngs.videoplayer.ui

import android.net.Uri
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import androidx.activity.ComponentActivity
import androidx.annotation.OptIn
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.common.TrackGroup
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.vasilispngs.videoplayer.R
import com.vasilispngs.videoplayer.data.Library
import com.vasilispngs.videoplayer.data.Playback
import com.vasilispngs.videoplayer.data.PlaybackDao
import com.vasilispngs.videoplayer.ui.theme.VideoPlayerTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

@OptIn(UnstableApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w960dp-h540dp-television")
class PlayerContentTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val folder = TemporaryFolder()

    private val context = RuntimeEnvironment.getApplication()
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val playback = object : PlaybackDao {
        override fun inProgress(): Flow<List<Playback>> = emptyFlow()

        override suspend fun find(uri: String, size: Long): Playback? = null

        override suspend fun save(playback: Playback) = Unit

        override suspend fun forget(uri: String) = Unit
    }
    private var exited = false

    @After
    fun cancelAppScope() {
        appScope.cancel()
    }

    @Test
    fun `the remote opens Media3's controls with the subtitle sync and Back closes them before leaving`() {
        show(subtitles = true)

        press(KeyEvent.KEYCODE_DPAD_CENTER)

        assertEquals(View.VISIBLE, syncButton().visibility)

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        idle()

        assertEquals(View.GONE, syncButton().visibility)
        assertFalse(exited)
    }

    @Test
    fun `reaches the subtitle sync from Media3's controls with the remote and opens it`() {
        show(subtitles = true)

        assertTrue(focused() is PlayerView)

        press(KeyEvent.KEYCODE_DPAD_CENTER)

        assertTrue(focused() is ImageButton)

        navigate(View.FOCUS_UP)

        assertTrue(syncButton().isFocused)

        compose.runOnUiThread { assertTrue(syncButton().performClick()) }
        idle()

        compose.onNodeWithText(string(R.string.subtitle_sync)).assertIsDisplayed()
        assertEquals(View.GONE, syncButton().visibility)

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        idle()

        compose.onNodeWithText(string(R.string.subtitle_sync)).assertDoesNotExist()
        assertTrue(focused() is PlayerView)
        assertFalse(exited)
    }

    @Test
    fun `offers no subtitle sync while the subtitles are off`() {
        show(subtitles = false)

        press(KeyEvent.KEYCODE_DPAD_CENTER)

        assertEquals(View.GONE, syncButton().visibility)
    }

    private fun show(subtitles: Boolean) {
        val video = folder.newFile("Movie.mkv")
        val viewModel = PlayerViewModel(Uri.fromFile(video), Library(context), playback, appScope)
        val player = ReadyPlayer(subtitles)
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        compose.setContent {
            val input = LocalInputModeManager.current
            LaunchedEffect(Unit) { input.requestInputMode(InputMode.Keyboard) }
            VideoPlayerTheme(darkTheme = true) {
                PlayerContent(player = player, viewModel = viewModel, frameRateNotice = null, onExit = { exited = true }, onNext = {})
            }
        }
        idle()
    }

    private fun press(keyCode: Int) {
        compose.runOnUiThread {
            compose.activity.window.decorView.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
            compose.activity.window.decorView.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
        }
        idle()
    }

    private fun navigate(direction: Int) {
        compose.runOnUiThread {
            val focused = checkNotNull(focused())
            focused.focusSearch(direction)?.takeIf { it !== focused }?.requestFocus(direction)
        }
        idle()
    }

    private fun idle() {
        compose.waitForIdle()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        compose.waitForIdle()
    }

    private fun syncButton(): View {
        val description = string(R.string.subtitle_sync)
        return generateSequence(listOf<View>(compose.activity.window.decorView)) { level ->
            level.flatMap { view -> (view as? ViewGroup)?.let { group -> List(group.childCount, group::getChildAt) }.orEmpty() }.takeIf { it.isNotEmpty() }
        }.flatten().single { it.contentDescription == description }
    }

    private fun focused(): View? = compose.activity.window.decorView.findFocus()

    private fun string(id: Int): String = compose.activity.getString(id)

    private class ReadyPlayer(subtitles: Boolean) : SimpleBasePlayer(Looper.getMainLooper()) {
        private val tracks = Tracks(
            listOf(
                Tracks.Group(
                    TrackGroup("t", Format.Builder().setSampleMimeType(MimeTypes.APPLICATION_SUBRIP).setLanguage("el").build()),
                    false,
                    intArrayOf(C.FORMAT_HANDLED),
                    booleanArrayOf(subtitles)
                )
            )
        )

        override fun getState(): State = State.Builder()
            .setAvailableCommands(Player.Commands.Builder().addAllCommands().build())
            .setPlaylist(
                listOf(
                    MediaItemData.Builder("movie")
                        .setMediaItem(MediaItem.Builder().setUri("file:///movie.mkv").build())
                        .setDurationUs(7_200_000_000L)
                        .setTracks(tracks)
                        .build()
                )
            )
            .setPlaybackState(Player.STATE_READY)
            .setPlayWhenReady(false, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
            .build()

        override fun handleSetVideoOutput(videoOutput: Any): ListenableFuture<*> = Futures.immediateVoidFuture()

        override fun handleClearVideoOutput(videoOutput: Any?): ListenableFuture<*> = Futures.immediateVoidFuture()
    }
}
