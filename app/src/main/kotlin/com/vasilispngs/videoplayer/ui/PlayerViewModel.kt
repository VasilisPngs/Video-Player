package com.vasilispngs.videoplayer.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import com.vasilispngs.videoplayer.data.ErrorCode
import com.vasilispngs.videoplayer.data.Kind
import com.vasilispngs.videoplayer.data.Library
import com.vasilispngs.videoplayer.data.Playback
import com.vasilispngs.videoplayer.data.PlaybackDao
import com.vasilispngs.videoplayer.data.errorCode
import com.vasilispngs.videoplayer.data.fileName
import com.vasilispngs.videoplayer.data.parent
import com.vasilispngs.videoplayer.player.SubtitleDelay
import com.vasilispngs.videoplayer.player.audio
import com.vasilispngs.videoplayer.player.externalSubtitles
import com.vasilispngs.videoplayer.player.selectAudio
import com.vasilispngs.videoplayer.player.selectText
import com.vasilispngs.videoplayer.player.text
import com.vasilispngs.videoplayer.player.trackKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private const val FINISHED_FRACTION = 0.95
private const val SUBTITLE_DELAY_STEP_MS = 100L

data class StartResult(val pausedOnResume: Boolean, val detectFrameRate: Boolean)

class PlayerViewModel(
    val uri: Uri,
    private val library: Library,
    private val playback: PlaybackDao,
    private val appScope: CoroutineScope
) : ViewModel() {
    private val delayMs = MutableStateFlow(0L)
    private val failed = MutableStateFlow<ErrorCode?>(null)
    private var memory: Playback? = null
    private var prepared = false
    private var autoplay = true

    val delay = SubtitleDelay()

    val subtitleDelayMs: StateFlow<Long> = delayMs.asStateFlow()

    val failure: StateFlow<ErrorCode?> = failed.asStateFlow()

    var next: Uri? = null
        private set

    private var source = viewModelScope.async { load() }

    fun prepareRetry() {
        failed.value = null
        autoplay = true
        if (memory == null) source = viewModelScope.async { load() }
    }

    suspend fun start(player: Player, matchFrameRate: suspend (Float) -> Unit): StartResult {
        if (memory == null && failed.value != null) {
            failed.value = null
            source = viewModelScope.async { load() }
        }
        val item = try {
            source.await()
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            failed.value = exception.errorCode()
            return StartResult(pausedOnResume = false, detectFrameRate = false)
        }
        val saved = checkNotNull(memory)
        player.setMediaItem(item, saved.positionMs)
        prepared = true
        player.prepare()
        val initialTracks = player.tracks()
        restoreTracks(player, saved, initialTracks)
        val videoGroups = initialTracks.groups.filter { it.type == C.TRACK_TYPE_VIDEO }
        val videoGroup = videoGroups.firstOrNull(Tracks.Group::isSelected) ?: videoGroups.firstOrNull()
        val headerRate = videoGroup?.let { group ->
            val trackIndex = (0 until group.length).firstOrNull(group::isTrackSelected) ?: 0
            group.getTrackFormat(trackIndex).frameRate
        } ?: Format.NO_VALUE.toFloat()
        if (headerRate > 0f) {
            matchFrameRate(headerRate)
        }
        player.playWhenReady = autoplay
        return StartResult(pausedOnResume = !autoplay, detectFrameRate = videoGroup != null && headerRate <= 0f)
    }

    fun selectAudio(player: Player, group: Tracks.Group) {
        player.selectAudio(group)
        val base = (if (prepared) snapshot(player) else null) ?: memory ?: return
        val updated = base.copy(audioTrack = group.trackKey())
        memory = updated
        appScope.launch { playback.save(updated) }
    }

    fun selectText(player: Player, group: Tracks.Group?) {
        player.selectText(group)
        val base = (if (prepared) snapshot(player) else null) ?: memory ?: return
        val updated = base.copy(textChosen = true, textTrack = group?.trackKey())
        memory = updated
        appScope.launch { playback.save(updated) }
    }

    fun checkpoint(player: Player) {
        if (!prepared || player.playbackState == Player.STATE_IDLE || player.playbackState == Player.STATE_ENDED) return
        val update = snapshot(player) ?: return
        memory = update
        appScope.launch { playback.save(update) }
    }

    fun stop(player: Player) {
        autoplay = false
        if (!prepared) return
        prepared = false
        val update = snapshot(player) ?: return
        memory = update
        appScope.launch { playback.save(update) }
    }

    private fun restoreTracks(player: Player, saved: Playback, tracks: Tracks) {
        saved.audioTrack?.let { key ->
            tracks.audio.firstOrNull { it.trackKey() == key }?.let(player::selectAudio)
        }
        if (saved.textChosen) {
            if (saved.textTrack == null) {
                player.selectText(null)
            } else {
                tracks.text.firstOrNull { it.trackKey() == saved.textTrack }?.let(player::selectText)
            }
        }
    }

    private fun snapshot(player: Player): Playback? {
        if (player.playbackState == Player.STATE_IDLE) return null
        val saved = memory ?: return null
        val duration = player.duration.takeIf { it != C.TIME_UNSET } ?: saved.durationMs
        val position = player.currentPosition
        val finished = player.playbackState == Player.STATE_ENDED || (duration > 0 && position >= duration * FINISHED_FRACTION)
        return saved.copy(
            positionMs = if (finished) 0 else position,
            durationMs = duration,
            subtitleDelayMs = delayMs.value,
            updatedAt = System.currentTimeMillis(),
            watched = finished || (saved.watched && position == 0L)
        )
    }

    fun shiftSubtitles(later: Boolean) {
        delayMs.value += if (later) SUBTITLE_DELAY_STEP_MS else -SUBTITLE_DELAY_STEP_MS
        delay.us = delayMs.value * 1000
    }

    fun resetSubtitles() {
        delayMs.value = 0L
        delay.us = 0L
    }

    private suspend fun load(): MediaItem {
        val siblings = library.list(uri.parent)
        val size = siblings.firstOrNull { it.uri == uri }?.size ?: library.size(uri)
        val videos = siblings.filter { it.kind == Kind.Video }
        val index = videos.indexOfFirst { it.uri == uri }
        next = if (index >= 0) videos.getOrNull(index + 1)?.uri else null
        val saved = playback.find(uri.toString(), size) ?: Playback(uri.toString(), size)
        memory = saved
        delayMs.value = saved.subtitleDelayMs
        delay.us = saved.subtitleDelayMs * 1000
        return MediaItem.Builder()
            .setUri(uri)
            .setMediaMetadata(MediaMetadata.Builder().setTitle(uri.fileName).build())
            .setSubtitleConfigurations(library.externalSubtitles(uri.fileName, siblings))
            .build()
    }
}

private suspend fun Player.tracks(): Tracks = callbackFlow {
    fun publish() {
        if (!currentTracks.isEmpty || playbackState == Player.STATE_ENDED || playerError != null) {
            val _ = trySend(currentTracks)
        }
    }
    val listener = object : Player.Listener {
        override fun onTracksChanged(tracks: Tracks) = publish()
        override fun onPlaybackStateChanged(playbackState: Int) = publish()
        override fun onPlayerError(error: PlaybackException) = publish()
    }
    addListener(listener)
    publish()
    awaitClose { removeListener(listener) }
}.first()
