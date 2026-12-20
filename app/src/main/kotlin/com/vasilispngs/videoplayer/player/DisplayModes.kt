package com.vasilispngs.videoplayer.player

import android.hardware.display.DisplayManager
import android.media.MediaFormat
import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.Window
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.video.VideoFrameMetadataListener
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
private const val FRAME_RATE_SAMPLES = 24
private const val MIN_FRAME_DELTA_US = 4_000L
private const val MAX_FRAME_DELTA_US = 200_000L
private const val MICROS_PER_SECOND = 1_000_000f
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
    if (preference == DisplayManager.MATCH_CONTENT_FRAMERATE_NEVER || frameRate <= 0f) return null
    val seamlessRates = available.filter { rate -> rate == current || seamless.any { it == rate } }
    val allowNonSeamless = preference == DisplayManager.MATCH_CONTENT_FRAMERATE_ALWAYS
    for (limit in floatArrayOf(EXACT_MISMATCH, NEAR_MISMATCH)) {
        val seamlessMatches = seamlessRates.filter { mismatch(it, frameRate) < limit }
        if (current in seamlessMatches) return null
        seamlessMatches.minOrNull()?.let { return RefreshRateSwitch(it, seamless = true) }
        if (allowNonSeamless) {
            val allMatches = available.filter { mismatch(it, frameRate) < limit }
            if (current in allMatches) return null
            allMatches.minOrNull()?.let { return RefreshRateSwitch(it, seamless = false) }
        }
    }
    return null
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

internal fun estimateFrameRate(deltasUs: List<Long>): Float? {
    val valid = deltasUs.filter { it in MIN_FRAME_DELTA_US..MAX_FRAME_DELTA_US }
    if (valid.isEmpty()) return null
    val total = valid.sum()
    return if (total > 0L) valid.size * MICROS_PER_SECOND / total else null
}

@OptIn(UnstableApi::class)
internal suspend fun ExoPlayer.detectFrameRate(): Float = callbackFlow {
    var previousPtsUs = C.TIME_UNSET
    val deltas = ArrayList<Long>(FRAME_RATE_SAMPLES)
    val listener = VideoFrameMetadataListener { presentationTimeUs, _, format, mediaFormat ->
        val reported = format.frameRate.takeIf { it > 0f }
            ?: mediaFormat?.frameRate()
        if (reported != null) {
            val _ = trySend(reported)
            return@VideoFrameMetadataListener
        }
        if (previousPtsUs != C.TIME_UNSET) {
            val delta = presentationTimeUs - previousPtsUs
            if (delta in MIN_FRAME_DELTA_US..MAX_FRAME_DELTA_US) {
                deltas += delta
                if (deltas.size >= FRAME_RATE_SAMPLES) {
                    estimateFrameRate(deltas)?.let { val _ = trySend(it) }
                }
            } else {
                deltas.clear()
            }
        }
        previousPtsUs = presentationTimeUs
    }
    addVideoFrameMetadataListener(listener)
    awaitClose { removeVideoFrameMetadataListener(listener) }
}.first()

private fun MediaFormat.frameRate(): Float? {
    if (!containsKey(MediaFormat.KEY_FRAME_RATE)) return null
    val rate = runCatching { getFloat(MediaFormat.KEY_FRAME_RATE) }.getOrNull()
        ?: runCatching { getInteger(MediaFormat.KEY_FRAME_RATE).toFloat() }.getOrNull()
    return rate?.takeIf { it > 0f }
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
