package com.vasilispngs.videoplayer.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.media.MediaMetadataRetriever
import android.media.MediaMetadataRetriever.BitmapParams
import android.net.Uri
import android.util.LruCache
import android.util.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.net.toFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds

private const val MEMORY_BYTES = 8 shl 20
private const val DISK_BYTES = 64L shl 20
private const val RGB565_BYTES_PER_PIXEL = 2
private const val ARGB8888_BYTES_PER_PIXEL = 4
private const val QUALITY = 90
private const val PARTIAL_SUFFIX = ".partial"

class Thumbnails internal constructor(
    private val folder: File,
    private val maxDiskBytes: Long = DISK_BYTES,
    private val extract: (File, Size) -> Bitmap? = ::extractFrame,
    private val decode: (File) -> Bitmap? = ::decodeStored,
    private val nowMillis: () -> Long = System::currentTimeMillis
) {
    constructor(context: Context) : this(File(context.cacheDir, "frames"))

    private val memory = object : LruCache<String, ImageBitmap>(MEMORY_BYTES) {
        override fun sizeOf(key: String, value: ImageBitmap): Int {
            val bytesPerPixel = if (value.config == ImageBitmapConfig.Rgb565) RGB565_BYTES_PER_PIXEL else ARGB8888_BYTES_PER_PIXEL
            return (value.width * value.height * bytesPerPixel).coerceAtLeast(1)
        }
    }
    private val failed = ConcurrentHashMap.newKeySet<String>()
    private val frames = Dispatchers.IO.limitedParallelism(1)

    fun cached(video: Uri, size: Size): ImageBitmap? = memory[memoryKey(video, size)]

    fun trimMemory() {
        memory.evictAll()
    }

    suspend fun load(video: Uri, size: Size): ImageBitmap? = withContext(Dispatchers.IO) {
        val file = video.toFile().takeIf(File::isFile) ?: return@withContext null
        val diskKey = UUID.nameUUIDFromBytes("${file.path}|${file.length()}|${file.lastModified()}|$size".encodeToByteArray()).toString()
        if (diskKey in failed) return@withContext null
        val stored = File(folder, diskKey)
        val bitmap = read(stored) ?: withContext(frames) {
            if (diskKey in failed) return@withContext null
            read(stored) ?: extract(file, size).also { extracted ->
                if (extracted != null) {
                    store(extracted, stored)
                } else {
                    failed.add(diskKey)
                }
            }
        }
        bitmap?.asImageBitmap()?.also { memory.put(memoryKey(video, size), it) }
    }

    private fun read(stored: File): Bitmap? {
        if (!stored.exists()) return null
        if (stored.length() == 0L) {
            stored.delete()
            return null
        }
        return decode(stored)?.also {
            stored.setLastModified(nowMillis())
        } ?: run {
            stored.delete()
            null
        }
    }

    private fun store(bitmap: Bitmap, stored: File) {
        val partial = File(folder, "${stored.name}$PARTIAL_SUFFIX")
        try {
            folder.mkdirs()
            partial.outputStream().use { bitmap.compress(Bitmap.CompressFormat.WEBP_LOSSY, QUALITY, it) }
            if (partial.renameTo(stored)) {
                stored.setLastModified(nowMillis())
                trimDiskCache()
            } else {
                partial.delete()
            }
        } catch (_: IOException) {
            partial.delete()
        }
    }

    private fun trimDiskCache() {
        val entries = folder.listFiles() ?: return
        val files = mutableListOf<File>()
        for (file in entries) {
            if (!file.isFile) continue
            if (file.name.endsWith(PARTIAL_SUFFIX)) {
                file.delete()
            } else {
                files += file
            }
        }
        var total = files.sumOf(File::length)
        if (total <= maxDiskBytes) return
        for (file in files.sortedBy(File::lastModified)) {
            val length = file.length()
            if (file.delete()) total -= length
            if (total <= maxDiskBytes) break
        }
    }

    private fun memoryKey(video: Uri, size: Size) = "$video|$size"
}

private fun decodeStored(stored: File): Bitmap? = try {
    ImageDecoder.decodeBitmap(ImageDecoder.createSource(stored))
} catch (_: IOException) {
    null
}

private fun extractFrame(video: File, size: Size): Bitmap? = try {
    MediaMetadataRetriever().use { retriever ->
        retriever.setDataSource(video.path)
        val turned = retriever.number(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION) % 180 != 0
        val width = retriever.number(if (turned) MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT else MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
        val height = retriever.number(if (turned) MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH else MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
        if (width <= 0 || height <= 0) return null
        val scale = maxOf(size.width.toFloat() / width, size.height.toFloat() / height)
        val middle = (retriever.number(MediaMetadataRetriever.METADATA_KEY_DURATION).milliseconds / 2).inWholeMicroseconds
        val params = BitmapParams().apply { preferredConfig = Bitmap.Config.RGB_565 }
        if (scale >= 1f) {
            retriever.getFrameAtTime(middle, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, params)
        } else {
            retriever.getScaledFrameAtTime(
                middle,
                MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                (width * scale).roundToInt(),
                (height * scale).roundToInt(),
                params
            )
        }
    }
} catch (_: RuntimeException) {
    null
}

private fun MediaMetadataRetriever.number(key: Int): Int = extractMetadata(key)?.toIntOrNull() ?: 0
