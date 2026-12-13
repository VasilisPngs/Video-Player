package com.vasilispngs.videoplayer.player

import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.Window
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.seconds

private const val EXACT_MISMATCH = 0.0002f
private const val NEAR_MISMATCH = 0.002f
private val SWITCH_TIMEOUT = 5.seconds
private val SWITCH_SETTLE = 2.seconds

internal data class RefreshRateSwitch(val rate: Float, val seamless: Boolean)

internal fun refreshRateSwitchFor(
    current: Float,
    available: List<Float>,
    seamless: FloatArray,
    frameRate: Float,
    preference: Int
): RefreshRateSwitch? {
    if (preference == DisplayManager.MATCH_CONTENT_FRAMERATE_NEVER) return null
    val seamlessRates = available.filter { rate -> rate == current || seamless.any { it == rate } }
    refreshRateFor(current, seamlessRates, frameRate)?.let { return RefreshRateSwitch(it, seamless = true) }
    if (preference != DisplayManager.MATCH_CONTENT_FRAMERATE_ALWAYS) return null
    return refreshRateFor(current, available, frameRate)?.let { RefreshRateSwitch(it, seamless = false) }
}

internal fun refreshRateFor(current: Float, available: List<Float>, frameRate: Float): Float? {
    if (frameRate <= 0f) return null
    for (limit in floatArrayOf(EXACT_MISMATCH, NEAR_MISMATCH)) {
        val matching = available.filter { mismatch(it, frameRate) < limit }
        if (current in matching) return null
        matching.minOrNull()?.let { return it }
    }
    return null
}

private fun mismatch(refreshRate: Float, frameRate: Float): Float {
    val ratio = refreshRate / frameRate
    val multiple = ratio.roundToInt()
    return if (multiple < 1) Float.MAX_VALUE else abs(ratio - multiple) / multiple
}

suspend fun Window.matchFrameRate(displayManager: DisplayManager, frameRate: Float, onNotice: (CompletableDeferred<Unit>?) -> Unit) {
    val display = decorView.display ?: return
    val current = display.mode
    val candidates = display.supportedModes.filter { it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight }
    val plan = refreshRateSwitchFor(
        current = current.refreshRate,
        available = candidates.map(Display.Mode::getRefreshRate),
        seamless = current.alternativeRefreshRates,
        frameRate = frameRate,
        preference = displayManager.matchContentFrameRateUserPreference
    ) ?: return
    val target = candidates.first { it.refreshRate == plan.rate }
    if (plan.seamless) {
        switchTo(displayManager, display, target)
    } else {
        switchWithNotice(onNotice) { switchTo(displayManager, display, target) }
    }
}

internal suspend fun switchWithNotice(onNotice: (CompletableDeferred<Unit>?) -> Unit, switch: suspend () -> Boolean) {
    val skip = CompletableDeferred<Unit>()
    onNotice(skip)
    try {
        val switched = coroutineScope {
            val pending = async(start = CoroutineStart.UNDISPATCHED) { switch() }
            select<Boolean> {
                pending.onAwait { it }
                skip.onAwait {
                    pending.cancel()
                    false
                }
            }
        }
        if (switched) withTimeoutOrNull(SWITCH_SETTLE) { skip.await() }
    } finally {
        onNotice(null)
    }
}

private suspend fun Window.switchTo(displayManager: DisplayManager, display: Display, target: Display.Mode): Boolean =
    coroutineScope {
        val switched = async(start = CoroutineStart.UNDISPATCHED) {
            callbackFlow {
                val listener = object : DisplayManager.DisplayListener {
                    override fun onDisplayAdded(displayId: Int) = Unit

                    override fun onDisplayRemoved(displayId: Int) = Unit

                    override fun onDisplayChanged(displayId: Int) {
                        if (displayId == display.displayId) trySend(Unit)
                    }
                }
                displayManager.registerDisplayListener(listener, Handler(Looper.getMainLooper()))
                awaitClose { displayManager.unregisterDisplayListener(listener) }
            }.first { display.mode.modeId == target.modeId }
        }
        attributes = attributes.apply { preferredDisplayModeId = target.modeId }
        val done = withTimeoutOrNull(SWITCH_TIMEOUT) { switched.await() } != null
        if (!done) switched.cancel()
        done
    }

fun Window.resetDisplayMode() {
    if (attributes.preferredDisplayModeId != 0) attributes = attributes.apply { preferredDisplayModeId = 0 }
}
