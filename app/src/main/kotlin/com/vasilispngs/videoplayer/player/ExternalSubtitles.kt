package com.vasilispngs.videoplayer.player

import androidx.media3.common.C
import androidx.media3.common.MediaItem.SubtitleConfiguration
import androidx.media3.common.MimeTypes
import com.vasilispngs.videoplayer.data.Entry
import com.vasilispngs.videoplayer.data.Kind
import com.vasilispngs.videoplayer.data.Library
import java.io.IOException
import java.util.Locale

private val SUBTITLE_TYPES = mapOf(
    "srt" to MimeTypes.APPLICATION_SUBRIP,
    "ass" to MimeTypes.TEXT_SSA,
    "ssa" to MimeTypes.TEXT_SSA,
    "vtt" to MimeTypes.TEXT_VTT
)
private val SUBTITLE_SEPARATORS = setOf('.', '_', '-', ' ')
private val SUBTITLE_DIRS = setOf("subs", "subtitles")
internal const val GREEK = "el"
private const val ENGLISH = "en"
private val GREEK_TAGS = setOf("el", "gr", "gre", "ell", "greek")
private val ENGLISH_TAGS = setOf("en", "eng", "english")
private const val FORCED_TAG = "forced"
private const val SAMPLE_BYTES = 64 * 1024

private class SubtitleCandidate(val entry: Entry, val id: String, val label: String)

suspend fun Library.externalSubtitles(video: String, siblings: List<Entry>): List<SubtitleConfiguration> {
    val base = video.substringBeforeLast('.')
    val candidates = buildList {
        siblings.subtitlesOf(video).forEach { entry ->
            add(SubtitleCandidate(entry, entry.name, entry.name))
        }
        val singleVideo = siblings.count { it.kind == Kind.Video } <= 1
        siblings.filter { it.kind == Kind.Folder && it.name.lowercase(Locale.ROOT) in SUBTITLE_DIRS }.forEach { dir ->
            val children = try {
                list(dir.uri)
            } catch (_: IOException) {
                emptyList()
            }
            val direct = if (singleVideo) {
                children.filter { it.kind == Kind.File && it.extension in SUBTITLE_TYPES }
            } else {
                children.subtitlesOf(video)
            }
            direct.forEach { entry ->
                val relative = "${dir.name}/${entry.name}"
                add(SubtitleCandidate(entry, relative, entry.name))
            }
            children.filter { it.kind == Kind.Folder && it.name.equals(base, ignoreCase = true) }.forEach { subDir ->
                val nested = try {
                    list(subDir.uri)
                } catch (_: IOException) {
                    emptyList()
                }
                nested.filter { it.kind == Kind.File && it.extension in SUBTITLE_TYPES }.forEach { entry ->
                    val relative = "${dir.name}/${subDir.name}/${entry.name}"
                    add(SubtitleCandidate(entry, relative, entry.name))
                }
            }
        }
    }
    return candidates.map { candidate ->
        val entry = candidate.entry
        val stem = entry.name.substringBeforeLast('.')
        val tagSource = if (stem.belongsTo(base)) stem.substring(base.length) else stem
        val tags = tagSource.lowercase(Locale.ROOT)
            .split('.', '_', '-', ' ')
            .filter(String::isNotEmpty)
        val language = when {
            tags.any { it in GREEK_TAGS } -> GREEK
            tags.any { it in ENGLISH_TAGS } -> ENGLISH
            try { isGreek(head(entry.uri, SAMPLE_BYTES)) } catch (_: IOException) { false } -> GREEK
            else -> null
        }
        SubtitleConfiguration.Builder(entry.uri)
            .setId(candidate.id)
            .setLabel(candidate.label)
            .setMimeType(SUBTITLE_TYPES.getValue(entry.extension))
            .setLanguage(language)
            .setSelectionFlags(if (FORCED_TAG in tags) C.SELECTION_FLAG_FORCED else 0)
            .build()
    }
}

private fun List<Entry>.subtitlesOf(video: String): List<Entry> {
    val base = video.substringBeforeLast('.')
    val longer = filter { it.kind == Kind.Video }.map { it.name.substringBeforeLast('.') }.filter { it.length > base.length }
    return filter { entry ->
        val stem = entry.name.substringBeforeLast('.')
        entry.kind == Kind.File && entry.extension in SUBTITLE_TYPES && stem.belongsTo(base) && longer.none(stem::belongsTo)
    }
}

private val Entry.extension: String
    get() = name.substringAfterLast('.', "").lowercase(Locale.ROOT)

private fun String.belongsTo(base: String) =
    startsWith(base, ignoreCase = true) && (length == base.length || this[base.length] in SUBTITLE_SEPARATORS)

internal fun isGreek(bytes: ByteArray): Boolean {
    val charset = SubtitleCharsetDetector.detect(bytes, 0, bytes.size) ?: Charsets.UTF_8
    val letters = String(bytes, charset).filter(Char::isLetter)
    return letters.count { Character.UnicodeScript.of(it.code) == Character.UnicodeScript.GREEK } * 2 > letters.length
}
