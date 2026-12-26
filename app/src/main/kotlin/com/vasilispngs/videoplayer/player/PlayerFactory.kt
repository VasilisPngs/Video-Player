@file:OptIn(UnstableApi::class)

package com.vasilispngs.videoplayer.player

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.decoder.DecoderInputBuffer
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.FormatHolder
import androidx.media3.exoplayer.ForwardingRenderer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.RendererCapabilities
import androidx.media3.exoplayer.RendererConfiguration
import androidx.media3.exoplayer.ScrubbingModeParameters
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.SampleStream
import androidx.media3.exoplayer.text.TextOutput
import androidx.media3.exoplayer.text.TextRenderer
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.video.VideoRendererEventListener
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.text.CharsetDetector
import androidx.media3.extractor.text.DefaultSubtitleParserFactory
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import com.sigpwned.chardet4j.Chardet
import java.nio.charset.Charset
import kotlin.jvm.optionals.getOrNull

private const val SEEK_INCREMENT_MS = 10_000L
private const val LOCAL_MIN_BUFFER_MS = 5_000
private const val LOCAL_MAX_BUFFER_MS = 15_000
private const val LOCAL_BUFFER_FOR_PLAYBACK_MS = 1_000
private const val LOCAL_BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS = 2_000
private const val REWIND_WINDOW_US = 300_000_000L
private const val MAX_REWIND_CACHE_BYTES = 16L * 1024 * 1024
private const val FFMPEG_AUDIO_RENDERER = "androidx.media3.decoder.ffmpeg.FfmpegAudioRenderer"

private val INPROC_AUDIO_DECODERS = setOf(
    "c2.android.inproc.opus.decoder",
    "c2.android.inproc.aac.decoder",
    "c2.android.inproc.flac.decoder",
    "c2.android.inproc.mp3.decoder"
)

internal val PREFERRED_FFMPEG_AUDIO_MIMES = setOf(
    MimeTypes.AUDIO_TRUEHD,
    MimeTypes.AUDIO_DTS,
    MimeTypes.AUDIO_DTS_HD,
    MimeTypes.AUDIO_DTS_EXPRESS
)

class SubtitleDelay {
    @Volatile
    var us: Long = 0
        set(value) {
            field = value
            onChanged?.invoke()
        }

    @Volatile
    internal var onChanged: (() -> Unit)? = null
}

internal val PLAYER_SCRUBBING_PARAMETERS: ScrubbingModeParameters = ScrubbingModeParameters.Builder()
    .setAllowSkippingMediaCodecFlush(false)
    .build()

internal fun buildPlayer(
    context: Context,
    delay: SubtitleDelay,
    forceSoftwareAudio: Boolean = false
): ExoPlayer {
    val extractors = DefaultExtractorsFactory()
        .setConstantBitrateSeekingEnabled(true)
        .setTsExtractorFlags(DefaultTsPayloadReaderFactory.FLAG_ENABLE_HDMV_DTS_AUDIO_STREAMS)
    val mediaSources = DefaultMediaSourceFactory(context, extractors).setSubtitleParserFactory(DefaultSubtitleParserFactory(SubtitleCharsetDetector))
    val tracks = DefaultTrackSelector(
        context,
        DefaultTrackSelector.Parameters.Builder()
            .setPreferredTextLanguage(GREEK)
            .setAllowInvalidateSelectionsOnRendererCapabilitiesChange(true)
            .build()
    )
    val loadControl = DefaultLoadControl.Builder()
        .setBufferDurationsMsForLocalPlayback(
            LOCAL_MIN_BUFFER_MS,
            LOCAL_MAX_BUFFER_MS,
            LOCAL_BUFFER_FOR_PLAYBACK_MS,
            LOCAL_BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS
        )
        .build()
    val renderers = PlayerRenderersFactory(context, delay, forceSoftwareAudio)
    val player = ExoPlayer.Builder(context, renderers, mediaSources)
        .setTrackSelector(tracks)
        .setLoadControl(loadControl)
        .setSeekParameters(SeekParameters.CLOSEST_SYNC)
        .setScrubbingModeParameters(PLAYER_SCRUBBING_PARAMETERS)
        .setSeekBackIncrementMs(SEEK_INCREMENT_MS)
        .setSeekForwardIncrementMs(SEEK_INCREMENT_MS)
        .setAudioAttributes(
            AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),
            true
        )
        .setHandleAudioBecomingNoisy(true)
        .setVideoChangeFrameRateStrategy(C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_OFF)
        .build()
    delay.onChanged = {
        val looper = player.applicationLooper
        val notify = {
            if (!player.isReleased && player.playbackState != Player.STATE_IDLE) {
                renderers.textRenderer?.let { val _ = player.createMessage(it).setType(Renderer.MSG_CUSTOM_BASE).send() }
            }
        }
        if (Thread.currentThread() === looper.thread) notify() else Handler(looper).post(notify)
    }
    return player
}

internal object InprocPreferredMediaCodecSelector : MediaCodecSelector {
    override fun getDecoderInfos(
        mimeType: String,
        requiresSecureDecoder: Boolean,
        requiresTunnelingDecoder: Boolean
    ): List<MediaCodecInfo> = prioritizeInprocAudioDecoders(
        MediaCodecUtil.getDecoderInfos(mimeType, requiresSecureDecoder, requiresTunnelingDecoder)
    )
}

internal fun prioritizeInprocAudioDecoders(decoders: List<MediaCodecInfo>): List<MediaCodecInfo> =
    decoders.sortedByDescending { it.name in INPROC_AUDIO_DECODERS }

internal fun preferFfmpegAudio(
    format: Format,
    sinkSupportsFormat: Boolean,
    forceSoftwareAudio: Boolean = false
): Boolean = when {
    !MimeTypes.isAudio(format.sampleMimeType) -> false
    forceSoftwareAudio -> format.sampleMimeType != MimeTypes.AUDIO_RAW
    else -> format.sampleMimeType in PREFERRED_FFMPEG_AUDIO_MIMES && !sinkSupportsFormat
}

internal class PlayerRenderersFactory(
    context: Context,
    private val delay: SubtitleDelay,
    private val forceSoftwareAudio: Boolean = false
) : DefaultRenderersFactory(context) {
    var textRenderer: DelayedTextRenderer? = null
        private set

    init {
        setExtensionRendererMode(EXTENSION_RENDERER_MODE_ON)
        setEnableDecoderFallback(true)
        setEnableAudioFloatOutput(true)
        setMediaCodecSelector(InprocPreferredMediaCodecSelector)
    }

    override fun buildVideoRenderers(
        context: Context,
        extensionRendererMode: Int,
        mediaCodecSelector: MediaCodecSelector,
        enableDecoderFallback: Boolean,
        eventHandler: Handler,
        eventListener: VideoRendererEventListener,
        allowedVideoJoiningTimeMs: Long,
        out: ArrayList<Renderer>
    ) {
        super.buildVideoRenderers(
            context,
            EXTENSION_RENDERER_MODE_OFF,
            mediaCodecSelector,
            enableDecoderFallback,
            eventHandler,
            eventListener,
            allowedVideoJoiningTimeMs,
            out
        )
    }

    override fun buildAudioRenderers(
        context: Context,
        extensionRendererMode: Int,
        mediaCodecSelector: MediaCodecSelector,
        enableDecoderFallback: Boolean,
        audioSink: AudioSink,
        eventHandler: Handler,
        eventListener: AudioRendererEventListener,
        out: ArrayList<Renderer>
    ) {
        val start = out.size
        super.buildAudioRenderers(
            context,
            EXTENSION_RENDERER_MODE_ON,
            mediaCodecSelector,
            enableDecoderFallback,
            audioSink,
            eventHandler,
            eventListener,
            out
        )
        createFfmpegAudioRenderer(eventHandler, eventListener, audioSink)?.let { preferred ->
            out.add(
                start,
                FilteredAudioRenderer(preferred) { format ->
                    preferFfmpegAudio(
                        format = format,
                        sinkSupportsFormat = !forceSoftwareAudio &&
                            format.sampleMimeType in PREFERRED_FFMPEG_AUDIO_MIMES &&
                            audioSink.supportsFormat(format),
                        forceSoftwareAudio = forceSoftwareAudio
                    )
                }
            )
        }
    }

    override fun buildTextRenderers(
        context: Context,
        output: TextOutput,
        outputLooper: Looper,
        extensionRendererMode: Int,
        out: ArrayList<Renderer>
    ) {
        out.add(DelayedTextRenderer(TextRenderer(output, outputLooper), delay).also { textRenderer = it })
    }
}

private fun createFfmpegAudioRenderer(
    eventHandler: Handler,
    eventListener: AudioRendererEventListener,
    audioSink: AudioSink
): Renderer? = try {
    Class.forName(FFMPEG_AUDIO_RENDERER)
        .getConstructor(Handler::class.java, AudioRendererEventListener::class.java, AudioSink::class.java)
        .newInstance(eventHandler, eventListener, audioSink) as Renderer
} catch (_: ClassNotFoundException) {
    null
}

internal class FilteredAudioRenderer(
    private val delegate: Renderer,
    private val accept: (Format) -> Boolean
) : ForwardingRenderer(delegate) {
    private val filteredCapabilities = object : RendererCapabilities {
        private val base = delegate.capabilities

        override fun getName(): String = base.name

        override fun getTrackType(): Int = base.trackType

        override fun supportsFormat(format: Format): Int = when {
            !MimeTypes.isAudio(format.sampleMimeType) -> RendererCapabilities.create(C.FORMAT_UNSUPPORTED_TYPE)
            accept(format) -> base.supportsFormat(format)
            else -> RendererCapabilities.create(C.FORMAT_UNSUPPORTED_SUBTYPE)
        }

        override fun supportsMixedMimeTypeAdaptation(): Int = base.supportsMixedMimeTypeAdaptation()

        override fun setListener(listener: RendererCapabilities.Listener) {
            base.setListener { listener.onRendererCapabilitiesChanged(this@FilteredAudioRenderer) }
        }

        override fun clearListener() = base.clearListener()
    }

    override fun getCapabilities(): RendererCapabilities = filteredCapabilities
}

internal class DelayedTextRenderer(
    private val text: TextRenderer,
    private val delay: SubtitleDelay
) : ForwardingRenderer(text) {
    private var originalStream: SampleStream? = null
    private var rewindStream: RewindableSampleStream? = null
    private var timeline: Timeline = Timeline.EMPTY
    private val period = Timeline.Period()
    private var periodId: MediaSource.MediaPeriodId? = null
    private var streamOffsetUs: Long = 0
    private var appliedDelayUs: Long = 0

    override fun getStream(): SampleStream? = originalStream

    override fun setTimeline(timeline: Timeline) {
        this.timeline = timeline
        super.setTimeline(timeline)
        if (isCurrentStreamFinal) updateFinalStreamEnd()
    }

    override fun enable(
        configuration: RendererConfiguration,
        formats: Array<Format>,
        stream: SampleStream,
        positionUs: Long,
        joining: Boolean,
        mayRenderStartOfStream: Boolean,
        startPositionUs: Long,
        offsetUs: Long,
        mediaPeriodId: MediaSource.MediaPeriodId
    ) {
        val currentDelayUs = delay.us
        appliedDelayUs = currentDelayUs
        originalStream = stream
        streamOffsetUs = offsetUs
        periodId = mediaPeriodId
        val wrapped = RewindableSampleStream(stream, formats.firstOrNull()).also { rewindStream = it }
        super.enable(
            configuration,
            formats,
            wrapped,
            positionUs - currentDelayUs,
            joining,
            mayRenderStartOfStream,
            startPositionUs - currentDelayUs,
            offsetUs,
            mediaPeriodId
        )
    }

    override fun replaceStream(
        formats: Array<Format>,
        stream: SampleStream,
        startPositionUs: Long,
        offsetUs: Long,
        mediaPeriodId: MediaSource.MediaPeriodId
    ) {
        val currentDelayUs = delay.us
        appliedDelayUs = currentDelayUs
        val wrapped = if (stream === originalStream) {
            checkNotNull(rewindStream)
        } else {
            originalStream = stream
            RewindableSampleStream(stream, formats.firstOrNull()).also { rewindStream = it }
        }
        streamOffsetUs = offsetUs
        periodId = mediaPeriodId
        super.replaceStream(formats, wrapped, startPositionUs - currentDelayUs, offsetUs, mediaPeriodId)
    }

    override fun setCurrentStreamFinal() {
        super.setCurrentStreamFinal()
        updateFinalStreamEnd()
    }

    override fun resetPosition(positionUs: Long, sampleStreamIsResetToKeyFrame: Boolean) {
        val currentDelayUs = delay.us
        appliedDelayUs = currentDelayUs
        rewindStream?.clear()
        super.resetPosition(positionUs - currentDelayUs, sampleStreamIsResetToKeyFrame)
    }

    override fun handleMessage(messageType: Int, payload: Any?) {
        if (messageType != Renderer.MSG_CUSTOM_BASE) super.handleMessage(messageType, payload)
    }

    override fun getDurationToProgressUs(positionUs: Long, elapsedRealtimeUs: Long): Long =
        super.getDurationToProgressUs(positionUs - delay.us, elapsedRealtimeUs)

    override fun render(positionUs: Long, elapsedRealtimeUs: Long) {
        val currentDelayUs = delay.us
        val shifted = positionUs - currentDelayUs
        if (currentDelayUs != appliedDelayUs) {
            val movedBackward = currentDelayUs > appliedDelayUs
            appliedDelayUs = currentDelayUs
            if (movedBackward || isEnded) {
                val wasFinal = isCurrentStreamFinal
                rewindStream?.rewind()
                super.resetPosition(shifted, true)
                if (wasFinal) {
                    super.setCurrentStreamFinal()
                    updateFinalStreamEnd()
                }
            } else if (isCurrentStreamFinal) {
                updateFinalStreamEnd()
            }
        }
        val stream = rewindStream
        do {
            val before = stream?.position ?: 0
            super.render(shifted, elapsedRealtimeUs)
        } while (!isEnded && (stream?.position ?: 0) > before)
        stream?.discardBefore(shifted - streamOffsetUs - REWIND_WINDOW_US)
    }

    override fun disable() {
        originalStream = null
        rewindStream = null
        periodId = null
        super.disable()
    }

    override fun reset() {
        originalStream = null
        rewindStream = null
        periodId = null
        super.reset()
    }

    private fun updateFinalStreamEnd() {
        val id = periodId
        val durationUs = if (!timeline.isEmpty && id != null && timeline.getIndexOfPeriod(id.periodUid) != C.INDEX_UNSET) {
            timeline.getPeriodByUid(id.periodUid, period).durationUs
        } else {
            C.TIME_UNSET
        }
        val finalEndUs = if (durationUs != C.TIME_UNSET) streamOffsetUs + durationUs - appliedDelayUs else C.TIME_UNSET
        text.setFinalStreamEndPositionUs(finalEndUs)
    }
}

private class RewindableSampleStream(
    private val upstream: SampleStream,
    initialFormat: Format?
) : SampleStream {
    private class Sample(val format: Format?, val timeUs: Long, val flags: Int, val data: ByteArray)

    private val scratch = DecoderInputBuffer(DecoderInputBuffer.BUFFER_REPLACEMENT_MODE_NORMAL)
    private val samples = ArrayDeque<Sample>()
    private var cachedBytes = 0L
    private var currentFormat: Format? = initialFormat
    private var emittedFormat: Format? = initialFormat
    private var ended = false
    var position = 0
        private set

    fun rewind() {
        position = 0
    }

    fun clear() {
        samples.clear()
        cachedBytes = 0L
        position = 0
        ended = false
    }

    fun discardBefore(minTimeUs: Long) {
        while (position > 0 && samples.isNotEmpty() && (samples.first().timeUs < minTimeUs || cachedBytes > MAX_REWIND_CACHE_BYTES)) {
            cachedBytes -= samples.removeFirst().data.size
            position--
        }
    }

    override fun isReady(): Boolean = position < samples.size || ended || upstream.isReady

    override fun maybeThrowError() = upstream.maybeThrowError()

    override fun readData(formatHolder: FormatHolder, buffer: DecoderInputBuffer, readFlags: Int): Int {
        if (position < samples.size) return readCached(formatHolder, buffer, readFlags)
        if (ended) {
            buffer.setFlags(C.BUFFER_FLAG_END_OF_STREAM)
            return C.RESULT_BUFFER_READ
        }
        if (readFlags and SampleStream.FLAG_REQUIRE_FORMAT != 0) {
            val result = upstream.readData(formatHolder, buffer, readFlags)
            if (result == C.RESULT_FORMAT_READ) {
                currentFormat = formatHolder.format
                emittedFormat = currentFormat
            }
            return result
        }
        scratch.clear()
        return when (val result = upstream.readData(formatHolder, scratch, 0)) {
            C.RESULT_NOTHING_READ -> C.RESULT_NOTHING_READ
            C.RESULT_FORMAT_READ -> {
                currentFormat = formatHolder.format
                emittedFormat = currentFormat
                C.RESULT_FORMAT_READ
            }
            C.RESULT_BUFFER_READ -> {
                if (scratch.isEndOfStream) {
                    ended = true
                    buffer.setFlags(C.BUFFER_FLAG_END_OF_STREAM)
                    C.RESULT_BUFFER_READ
                } else {
                    scratch.flip()
                    val bytes = scratch.data?.let { ByteArray(it.remaining()).also(it::get) } ?: ByteArray(0)
                    val flags = if (scratch.isKeyFrame) C.BUFFER_FLAG_KEY_FRAME else 0
                    samples.addLast(Sample(currentFormat, scratch.timeUs, flags, bytes))
                    cachedBytes += bytes.size
                    while (position > 0 && samples.isNotEmpty() && cachedBytes > MAX_REWIND_CACHE_BYTES) {
                        cachedBytes -= samples.removeFirst().data.size
                        position--
                    }
                    readCached(formatHolder, buffer, readFlags)
                }
            }
            else -> result
        }
    }

    override fun skipData(positionUs: Long): Int = 0

    private fun readCached(formatHolder: FormatHolder, buffer: DecoderInputBuffer, readFlags: Int): Int {
        val sample = samples[position]
        if (readFlags and SampleStream.FLAG_REQUIRE_FORMAT != 0 || sample.format !== emittedFormat) {
            formatHolder.format = sample.format
            emittedFormat = sample.format
            return C.RESULT_FORMAT_READ
        }
        buffer.timeUs = sample.timeUs
        buffer.setFlags(sample.flags)
        if (readFlags and SampleStream.FLAG_OMIT_SAMPLE_DATA == 0) {
            buffer.ensureSpaceForWrite(sample.data.size)
            buffer.data?.put(sample.data)
        }
        if (readFlags and SampleStream.FLAG_PEEK == 0) position++
        return C.RESULT_BUFFER_READ
    }
}

internal object SubtitleCharsetDetector : CharsetDetector {
    override fun detect(data: ByteArray, offset: Int, length: Int): Charset? =
        Chardet.detectCharsetName(data, offset, length, null).getOrNull()?.let { runCatching { Charset.forName(it) }.getOrNull() }
}
