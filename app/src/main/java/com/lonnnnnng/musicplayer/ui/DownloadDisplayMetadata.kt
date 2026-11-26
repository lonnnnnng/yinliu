package com.lonnnnnng.musicplayer.ui

import com.lonnnnnng.musicplayer.model.MusicItem
import java.io.File
import java.net.URI
import java.util.Locale

internal fun MusicItem.downloadDisplayText(): String? {
    val formatLabel = downloadFormatLabel()
    val sizeLabel = downloadByteSizeLabel()
    return listOfNotNull(formatLabel, sizeLabel)
        .takeIf { it.isNotEmpty() }
        ?.joinToString(" · ")
}

private fun MusicItem.downloadFormatLabel(): String? {
    val mimeLabel = sourceExtra["downloadMimeType"]
        ?.toAudioFormatLabel()
        ?: sourceExtra["mimeType"]?.toAudioFormatLabel()
    if (mimeLabel != null) return mimeLabel

    val extension = listOfNotNull(
        sourceExtra["downloadPath"],
        sourceExtra["uri"],
        id,
    ).firstNotNullOfOrNull { value ->
        value.substringBefore("?")
            .substringBefore("#")
            .substringAfterLast("/", "")
            .substringAfterLast(".", "")
            .lowercase()
            .takeIf { it in supportedAudioExtensions }
    }
    if (extension != null) return extension.uppercase()

    return sourceExtra["downloadQuality"]
        ?.lowercase()
        ?.takeIf { it.contains("flac") }
        ?.let { "FLAC" }
}

private fun MusicItem.downloadByteSizeLabel(): String? {
    val storedSize = sourceExtra["downloadByteSize"]
        ?.toLongOrNull()
        ?.takeIf { it > 0L }
        ?: sourceExtra["byteSize"]
            ?.toLongOrNull()
            ?.takeIf { it > 0L }
    return (storedSize ?: localFileByteSize())
        ?.takeIf { it > 0L }
        ?.toHumanDownloadBytes()
}

private fun MusicItem.localFileByteSize(): Long? {
    val uri = sourceExtra["uri"]?.takeIf { it.startsWith("file:") } ?: return null
    return runCatching { File(URI(uri)).takeIf { it.isFile }?.length() }
        .getOrNull()
}

private fun String.toAudioFormatLabel(): String? {
    return when (substringBefore(";").trim().lowercase()) {
        "audio/mpeg", "audio/mp3" -> "MP3"
        "audio/flac", "audio/x-flac" -> "FLAC"
        "audio/wav", "audio/wave", "audio/x-wav" -> "WAV"
        "audio/aac", "audio/aacp" -> "AAC"
        "audio/ogg", "application/ogg" -> "OGG"
        "audio/mp4", "audio/x-m4a" -> "M4A"
        else -> null
    }
}

private fun Long.toHumanDownloadBytes(): String {
    val units = listOf("B", "KB", "MB", "GB")
    var value = toDouble().coerceAtLeast(0.0)
    var unitIndex = 0
    while (value >= 1024.0 && unitIndex < units.lastIndex) {
        value /= 1024.0
        unitIndex += 1
    }
    return if (unitIndex == 0) {
        "${value.toLong()} ${units[unitIndex]}"
    } else {
        String.format(Locale.US, "%.1f %s", value, units[unitIndex])
    }
}

private val supportedAudioExtensions = setOf("mp3", "flac", "wav", "aac", "ogg", "m4a")
