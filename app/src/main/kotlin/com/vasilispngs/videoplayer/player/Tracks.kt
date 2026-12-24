package com.vasilispngs.videoplayer.player

import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks

internal val Tracks.audio: List<Tracks.Group>
    get() = groups.filter { it.type == C.TRACK_TYPE_AUDIO && it.isSupported }

internal val Tracks.text: List<Tracks.Group>
    get() = groups.filter { it.type == C.TRACK_TYPE_TEXT && it.isSupported }

internal fun Player.selectAudio(group: Tracks.Group) {
    trackSelectionParameters = trackSelectionParameters.buildUpon().setOverrideForType(group.override()).build()
}

internal fun Player.selectText(group: Tracks.Group?) {
    trackSelectionParameters = trackSelectionParameters.buildUpon().apply {
        setTrackTypeDisabled(C.TRACK_TYPE_TEXT, group == null)
        if (group == null) clearOverridesOfType(C.TRACK_TYPE_TEXT) else setOverrideForType(group.override())
    }.build()
}

internal fun Tracks.Group.trackKey(): String {
    val format = getTrackFormat(0)
    return listOf(
        format.id.orEmpty(),
        format.language.orEmpty(),
        format.label.orEmpty(),
        format.sampleMimeType.orEmpty(),
        format.channelCount.toString(),
        format.roleFlags.toString()
    ).joinToString("\u0000")
}

private fun Tracks.Group.override() =
    TrackSelectionOverride(mediaTrackGroup, (0 until length).firstOrNull(::isTrackSupported) ?: 0)
