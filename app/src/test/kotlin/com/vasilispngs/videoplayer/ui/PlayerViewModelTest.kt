@file:OptIn(UnstableApi::class)

package com.vasilispngs.videoplayer.ui

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.TrackGroup
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import com.vasilispngs.videoplayer.data.Library
import com.vasilispngs.videoplayer.data.Playback
import com.vasilispngs.videoplayer.data.PlaybackDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.lang.reflect.Proxy

@kotlin.OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class PlayerViewModelTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `checkpoint persists progress while keeping playback active for later saves`() = runTest(dispatcher) {
        val video = temp.newFile("episode.mkv").apply { writeBytes(ByteArray(32)) }
        val dao = FakePlaybackDao()
        val viewModel = PlayerViewModel(
            uri = Uri.fromFile(video),
            library = Library(RuntimeEnvironment.getApplication()),
            playback = dao,
            appScope = this
        )
        var positionMs = 30_000L
        val audioGroup = Tracks.Group(
            TrackGroup(Format.Builder().setSampleMimeType(MimeTypes.AUDIO_AAC).build()),
            false,
            intArrayOf(C.FORMAT_HANDLED),
            booleanArrayOf(true)
        )
        val player = fakePlayer(
            position = { positionMs },
            duration = { 600_000L },
            state = { Player.STATE_READY },
            tracks = Tracks(listOf(audioGroup))
        )

        viewModel.start(player) {}
        viewModel.checkpoint(player)
        advanceUntilIdle()
        assertEquals(30_000L, dao.lastSaved?.positionMs)

        positionMs = 95_000L
        viewModel.stop(player)
        advanceUntilIdle()
        assertEquals(95_000L, dao.lastSaved?.positionMs)
    }

    private class FakePlaybackDao : PlaybackDao {
        private val rows = MutableStateFlow<List<Playback>>(emptyList())
        var lastSaved: Playback? = null

        override fun inProgress(): Flow<List<Playback>> = rows

        override suspend fun find(uri: String, size: Long): Playback? =
            rows.value.firstOrNull { it.uri == uri && it.size == size }

        override suspend fun save(playback: Playback) {
            lastSaved = playback
            rows.value = rows.value.filterNot { it.uri == playback.uri && it.size == playback.size } + playback
        }

        override suspend fun forget(uri: String) {
            rows.value = rows.value.filterNot { it.uri == uri }
        }
    }

    private fun fakePlayer(position: () -> Long, duration: () -> Long, state: () -> Int, tracks: Tracks): Player =
        Proxy.newProxyInstance(Player::class.java.classLoader, arrayOf(Player::class.java)) { _, method, _ ->
            when (method.name) {
                "getCurrentPosition" -> position()
                "getDuration" -> duration()
                "getPlaybackState" -> state()
                "getCurrentTracks" -> tracks
                "getPlayerError" -> null
                else -> when (method.returnType) {
                    java.lang.Boolean.TYPE -> false
                    java.lang.Integer.TYPE -> 0
                    java.lang.Long.TYPE -> 0L
                    java.lang.Float.TYPE -> 0f
                    java.lang.Double.TYPE -> 0.0
                    else -> null
                }
            }
        } as Player
}
