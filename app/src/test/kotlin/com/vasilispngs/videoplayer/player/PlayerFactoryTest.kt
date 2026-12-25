@file:OptIn(UnstableApi::class)

package com.vasilispngs.videoplayer.player

import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.BaseRenderer
import androidx.media3.exoplayer.RendererCapabilities
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.audio.MediaCodecAudioRenderer
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo
import androidx.media3.exoplayer.video.VideoRendererEventListener
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class PlayerFactoryTest {
    @Test
    fun `prioritizes Android 17 in-process audio decoders without reordering video decoders`() {
        val aacOutOfProcess = codecInfo("c2.android.aac.decoder", MimeTypes.AUDIO_AAC)
        val aacInproc = codecInfo("c2.android.inproc.aac.decoder", MimeTypes.AUDIO_AAC)
        val opusOutOfProcess = codecInfo("c2.android.opus.decoder", MimeTypes.AUDIO_OPUS)
        val opusInproc = codecInfo("c2.android.inproc.opus.decoder", MimeTypes.AUDIO_OPUS)
        val hwHevc = codecInfo("c2.qti.hevc.decoder", MimeTypes.VIDEO_H265, hardware = true)
        val swHevc = codecInfo("c2.android.hevc.decoder", MimeTypes.VIDEO_H265)

        assertEquals(
            listOf(aacInproc, aacOutOfProcess),
            prioritizeInprocAudioDecoders(listOf(aacOutOfProcess, aacInproc))
        )
        assertEquals(
            listOf(opusInproc, opusOutOfProcess),
            prioritizeInprocAudioDecoders(listOf(opusOutOfProcess, opusInproc))
        )
        assertEquals(
            listOf(hwHevc, swHevc),
            prioritizeInprocAudioDecoders(listOf(hwHevc, swHevc))
        )
    }

    @Test
    fun `filtered preferred FFmpeg renderer accepts only TrueHD and DTS tracks`() {
        val filtered = FilteredAudioRenderer(FakeAudioRenderer()) { it.sampleMimeType in PREFERRED_FFMPEG_AUDIO_MIMES }
        val capabilities = filtered.capabilities

        for (mime in listOf(MimeTypes.AUDIO_TRUEHD, MimeTypes.AUDIO_DTS, MimeTypes.AUDIO_DTS_HD, MimeTypes.AUDIO_DTS_EXPRESS)) {
            val support = capabilities.supportsFormat(Format.Builder().setSampleMimeType(mime).build())
            assertEquals(C.FORMAT_HANDLED, RendererCapabilities.getFormatSupport(support))
        }
        for (mime in listOf(MimeTypes.AUDIO_AC3, MimeTypes.AUDIO_E_AC3, MimeTypes.AUDIO_E_AC3_JOC, MimeTypes.AUDIO_ALAC, MimeTypes.AUDIO_AAC)) {
            val support = capabilities.supportsFormat(Format.Builder().setSampleMimeType(mime).build())
            assertEquals(C.FORMAT_UNSUPPORTED_SUBTYPE, RendererCapabilities.getFormatSupport(support))
        }
        val videoSupport = capabilities.supportsFormat(Format.Builder().setSampleMimeType(MimeTypes.VIDEO_H265).build())
        assertEquals(C.FORMAT_UNSUPPORTED_TYPE, RendererCapabilities.getFormatSupport(videoSupport))
    }

    @Test
    fun `orders preferred TrueHD and DTS FFmpeg renderer before MediaCodec and fallback FFmpeg after`() {
        val factory = PlayerRenderersFactory(RuntimeEnvironment.getApplication(), SubtitleDelay())
        val renderers = factory.createRenderers(
            Handler(Looper.getMainLooper()),
            object : VideoRendererEventListener {},
            object : AudioRendererEventListener {},
            {},
            {}
        )
        val audioRenderers = renderers.filter { it.trackType == C.TRACK_TYPE_AUDIO }
        val mediaCodecIndex = audioRenderers.indexOfFirst { it is MediaCodecAudioRenderer }
        assertTrue(mediaCodecIndex >= 0)
        if (audioRenderers.size > 1) {
            assertEquals(3, audioRenderers.size)
            assertTrue(audioRenderers[0] is FilteredAudioRenderer)
            assertEquals(1, mediaCodecIndex)
            assertEquals("FfmpegAudioRenderer", audioRenderers[2].name)
        }
    }

    private fun codecInfo(name: String, mimeType: String, hardware: Boolean = false): MediaCodecInfo =
        MediaCodecInfo.newInstance(name, mimeType, mimeType, null, hardware, !hardware, hardware)

    private class FakeAudioRenderer : BaseRenderer(C.TRACK_TYPE_AUDIO) {
        override fun getName(): String = "FakeAudioRenderer"

        override fun supportsFormat(format: Format): Int =
            RendererCapabilities.create(if (MimeTypes.isAudio(format.sampleMimeType)) C.FORMAT_HANDLED else C.FORMAT_UNSUPPORTED_TYPE)

        override fun render(positionUs: Long, elapsedRealtimeUs: Long) = Unit

        override fun isReady(): Boolean = true

        override fun isEnded(): Boolean = false
    }
}
