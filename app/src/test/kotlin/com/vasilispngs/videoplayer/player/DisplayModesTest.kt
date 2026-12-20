package com.vasilispngs.videoplayer.player

import android.hardware.display.DisplayManager
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DisplayModesTest {
    @Test
    fun `switches a 60 Hz television to the exact rate of a film`() {
        assertEquals(23.976f, refreshRateFor(60f, TELEVISION, 23.976f))
        assertEquals(24f, refreshRateFor(60f, TELEVISION, 24f))
        assertEquals(25f, refreshRateFor(60f, TELEVISION, 25f))
        assertEquals(29.97f, refreshRateFor(60f, TELEVISION, 29.97f))
    }

    @Test
    fun `keeps a refresh rate that already shows every frame evenly`() {
        assertNull(refreshRateFor(60f, TELEVISION, 30f))
        assertNull(refreshRateFor(120f, TELEVISION + 120f, 24f))
        assertNull(refreshRateFor(50f, TELEVISION, 25f))
    }

    @Test
    fun `uses the nearest rate when the exact one is missing`() {
        assertEquals(24f, refreshRateFor(60f, listOf(60f, 50f, 24f), 23.976f))
    }

    @Test
    fun `uses a multiple of the frame rate when the rate itself is missing`() {
        assertEquals(50f, refreshRateFor(60f, listOf(60f, 50f), 25f))
    }

    @Test
    fun `stays put when no refresh rate fits or the frame rate is unknown`() {
        assertNull(refreshRateFor(60f, listOf(60f), 24f))
        assertNull(refreshRateFor(60f, TELEVISION, -1f))
    }

    @Test
    fun `does not switch when the system disables matching content frame rate`() {
        assertNull(
            refreshRateSwitchFor(
                current = 60f,
                available = TELEVISION,
                seamless = floatArrayOf(23.976f, 24f),
                frameRate = 23.976f,
                preference = DisplayManager.MATCH_CONTENT_FRAMERATE_NEVER
            )
        )
    }

    @Test
    fun `switches only seamlessly when the system allows seamless changes only`() {
        assertNull(
            refreshRateSwitchFor(
                current = 60f,
                available = TELEVISION,
                seamless = floatArrayOf(59.94f),
                frameRate = 23.976f,
                preference = DisplayManager.MATCH_CONTENT_FRAMERATE_SEAMLESSS_ONLY
            )
        )
        assertEquals(
            RefreshRateSwitch(23.976f, seamless = true),
            refreshRateSwitchFor(
                current = 60f,
                available = TELEVISION,
                seamless = floatArrayOf(23.976f),
                frameRate = 23.976f,
                preference = DisplayManager.MATCH_CONTENT_FRAMERATE_SEAMLESSS_ONLY
            )
        )
    }

    @Test
    fun `allows a non-seamless switch only when the system preference is always and prefers a seamless match`() {
        assertEquals(
            RefreshRateSwitch(23.976f, seamless = false),
            refreshRateSwitchFor(
                current = 60f,
                available = TELEVISION,
                seamless = floatArrayOf(59.94f),
                frameRate = 23.976f,
                preference = DisplayManager.MATCH_CONTENT_FRAMERATE_ALWAYS
            )
        )
        assertEquals(
            RefreshRateSwitch(48f, seamless = true),
            refreshRateSwitchFor(
                current = 60f,
                available = listOf(60f, 48f, 24f),
                seamless = floatArrayOf(48f),
                frameRate = 24f,
                preference = DisplayManager.MATCH_CONTENT_FRAMERATE_ALWAYS
            )
        )
        assertEquals(
            RefreshRateSwitch(23.976f, seamless = false),
            refreshRateSwitchFor(
                current = 60f,
                available = listOf(60f, 24f, 23.976f),
                seamless = floatArrayOf(24f),
                frameRate = 23.976f,
                preference = DisplayManager.MATCH_CONTENT_FRAMERATE_ALWAYS
            )
        )
    }

    @Test
    fun `estimates 23_976 fps from millisecond-quantized frame deltas`() {
        val deltas = List(17) { 42_000L } + List(7) { 41_000L }
        val estimated = checkNotNull(estimateFrameRate(deltas))
        assertEquals(23.976f, refreshRateFor(60f, TELEVISION, estimated))
    }

    @Test
    fun `shows the notice through the switch and two seconds after it`() = runTest {
        val events = mutableListOf<String>()

        switchWithNotice({ events += "${if (it == null) "hide" else "show"} $currentTime" }) { true.also { events += "switch $currentTime" } }

        assertEquals(listOf("show 0", "switch 0", "hide 2000"), events)
    }

    @Test
    fun `plays at once when the notice is dismissed`() = runTest {
        val events = mutableListOf<String>()

        switchWithNotice({ notice ->
            notice?.complete(Unit)
            events += "${if (notice == null) "hide" else "show"} $currentTime"
        }) { true.also { events += "switch $currentTime" } }

        assertEquals(listOf("show 0", "switch 0", "hide 0"), events)
    }

    @Test
    fun `plays at once when the television keeps its mode`() = runTest {
        val events = mutableListOf<String>()

        switchWithNotice({ events += "${if (it == null) "hide" else "show"} $currentTime" }) { false.also { events += "switch $currentTime" } }

        assertEquals(listOf("show 0", "switch 0", "hide 0"), events)
    }

    @Test
    fun `cancels a slow switch when the notice is dismissed`() = runTest {
        val events = mutableListOf<String>()
        var notice: CompletableDeferred<Unit>? = null

        val job = launch {
            switchWithNotice({
                notice = it
                events += "${if (it == null) "hide" else "show"} $currentTime"
            }) {
                events += "switch $currentTime"
                delay(5_000)
                true
            }
        }
        delay(500)
        checkNotNull(notice).complete(Unit)
        job.join()

        assertEquals(listOf("show 0", "switch 0", "hide 500"), events)
    }

    private fun refreshRateFor(current: Float, available: List<Float>, frameRate: Float): Float? =
        refreshRateSwitchFor(current, available, floatArrayOf(), frameRate, DisplayManager.MATCH_CONTENT_FRAMERATE_ALWAYS)?.rate

    private companion object {
        val TELEVISION = listOf(60f, 59.94f, 50f, 30f, 29.97f, 25f, 24f, 23.976f)
    }
}
