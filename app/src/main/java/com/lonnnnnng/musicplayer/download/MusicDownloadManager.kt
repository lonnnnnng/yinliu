package com.lonnnnnng.musicplayer.download

import android.content.Context
import android.os.Environment
import com.lonnnnnng.musicplayer.model.MusicItem
import com.lonnnnnng.musicplayer.model.Quality
import com.lonnnnnng.musicplayer.model.SourceId
import com.lonnnnnng.musicplayer.resolver.MusicResolver
import java.io.File
import java.net.URI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

data class MusicDownloadResult(
    val music: MusicItem,
    val quality: Quality,
    val relativePath: String,
    val absolutePath: String,
    val sourceUrl: String,
    val mimeType: String?,
    val byteSize: Long,
    val fromCache: Boolean,
    val toggled: Boolean,
) {
    fun toLocalMusicItem(): MusicItem {
        return music.copy(
            id = absolutePath,
            source = SourceId("local"),
            qualities = setOf(quality),
            sourceExtra = music.sourceExtra + buildMap {
                put("uri", File(absolutePath).toURI().toString())
                put("downloadMusicId", music.id)
                put("downloadSource", music.source.value)
                put("downloadQuality", quality.lxName)
                put("downloadPath", relativePath)
                put("sourceUrl", sourceUrl)
                put("downloadByteSize", byteSize.toString())
                mimeType
                    ?.takeIf { it.isNotBlank() }
                    ?.let { put("downloadMimeType", it) }
            },
        )
    }
}

class MusicDownloadManager(
    private val downloadRoot: File,
    private val resolver: MusicResolver,
    private val client: OkHttpClient = OkHttpClient.Builder().build(),
) {
    constructor(
        context: Context,
        resolver: MusicResolver,
    ) : this(
        downloadRoot = context.applicationContext.getExternalFilesDir(Environment.DIRECTORY_MUSIC)
            ?: File(context.applicationContext.filesDir, musicDirectoryName),
        resolver = resolver,
    )

    suspend fun downloadResolvedMusic(
        music: MusicItem,
        preferredQuality: Quality,
        refresh: Boolean = false,
        allowToggleSource: Boolean = true,
        maxBytes: Long = defaultMaxMusicBytes,
        directoryName: String = musicDirectoryName,
        replaceExisting: Boolean = false,
    ): MusicDownloadResult {
        val resolved = resolver.resolve(
            music = music,
            preferredQuality = preferredQuality,
            refresh = refresh,
            allowToggleSource = allowToggleSource,
        )
        return downloadUrl(
            music = resolved.music,
            url = resolved.url,
            quality = resolved.quality,
            fromCache = resolved.fromCache,
            toggled = resolved.toggled,
            maxBytes = maxBytes,
            directoryName = directoryName,
            replaceExisting = replaceExisting,
        )
    }

    suspend fun downloadDirectMusic(
        music: MusicItem,
        url: String,
        quality: Quality = Quality.K320,
        maxBytes: Long = defaultMaxMusicBytes,
        directoryName: String = musicDirectoryName,
        replaceExisting: Boolean = false,
    ): MusicDownloadResult {
        return downloadUrl(
            music = music,
            url = url,
            quality = quality,
            fromCache = false,
            toggled = false,
            maxBytes = maxBytes,
            directoryName = directoryName,
            replaceExisting = replaceExisting,
        )
    }

    suspend fun deleteDownloadedMusicFile(music: MusicItem): Boolean = withContext(Dispatchers.IO) {
        val target = music.downloadedFileCandidate() ?: return@withContext false
        if (!target.exists()) return@withContext false
        target.delete()
    }

    private suspend fun downloadUrl(
        music: MusicItem,
        url: String,
        quality: Quality,
        fromCache: Boolean,
        toggled: Boolean,
        maxBytes: Long,
        directoryName: String,
        replaceExisting: Boolean,
    ): MusicDownloadResult = withContext(Dispatchers.IO) {
        require(url.startsWith("http://") || url.startsWith("https://")) {
            "Download URL must use http or https"
        }
        require(maxBytes > 0L) { "Music max bytes must be positive" }

        val request = Request.Builder().url(url).get().build()
        client.newCall(request).execute().use { response ->
            require(response.isSuccessful) { "Music download failed: HTTP ${response.code}" }
            val body = response.body ?: error("Music download response is empty")
            val contentLength = body.contentLength()
            require(contentLength <= maxBytes || contentLength == -1L) {
                "Music file is too large: $contentLength bytes"
            }

            val mimeType = body.contentType()?.toString()
            val extension = pickExtension(mimeType, url)
            downloadRoot.mkdirs()
            require(downloadRoot.isDirectory) { "Cannot create music download directory" }

            val targetDirectory = File(downloadRoot, directoryName)
            targetDirectory.mkdirs()
            require(targetDirectory.isDirectory) { "Cannot create music download directory" }

            val fileName = buildFileName(music, quality, extension)
            val target = if (replaceExisting) File(targetDirectory, fileName) else targetDirectory.uniqueChild(fileName)
            val temp = File(targetDirectory, "${target.name}.tmp")
            var totalBytes = 0L

            if (temp.exists()) temp.delete()
            body.byteStream().use { input ->
                temp.outputStream().use { output ->
                    val buffer = ByteArray(defaultBufferSize)
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        totalBytes += read
                        require(totalBytes <= maxBytes) { "Music file is too large: $totalBytes bytes" }
                        output.write(buffer, 0, read)
                    }
                }
            }

            if (target.exists() && !target.delete()) {
                temp.delete()
                error("Cannot replace existing music download file")
            }
            check(temp.renameTo(target)) { "Cannot move music download file" }

            MusicDownloadResult(
                music = music,
                quality = quality,
                relativePath = "$directoryName/${target.name}",
                absolutePath = target.absolutePath,
                sourceUrl = url,
                mimeType = mimeType,
                byteSize = totalBytes,
                fromCache = fromCache,
                toggled = toggled,
            )
        }
    }

    private fun MusicItem.downloadedFileCandidate(): File? {
        if (source.value != "local") return null
        if (sourceExtra["downloadPath"].isNullOrBlank()) return null

        return listOfNotNull(
            sourceExtra["uri"]?.fileFromUri(),
            id.takeIf { it.isNotBlank() }?.let(::File),
            sourceExtra["downloadPath"]
                ?.takeIf { it.isNotBlank() }
                ?.let { File(downloadRoot, it) },
        ).firstOrNull { it.isInsideDownloadRoot() }
    }

    private fun String.fileFromUri(): File? {
        if (!startsWith("file://")) return null
        return runCatching { File(URI(this)) }.getOrNull()
    }

    private fun File.isInsideDownloadRoot(): Boolean {
        val root = downloadRoot.canonicalFile
        val target = canonicalFile
        return target == root || generateSequence(target.parentFile) { it.parentFile }
            .any { it == root }
    }

    private fun File.uniqueChild(fileName: String): File {
        var candidate = File(this, fileName)
        if (!candidate.exists()) return candidate

        val extension = fileName.substringAfterLast('.', missingDelimiterValue = "")
            .takeIf { it.isNotBlank() && it.length < fileName.length }
            ?.let { ".$it" }
            .orEmpty()
        val stem = if (extension.isBlank()) fileName else fileName.removeSuffix(extension)
        var index = 2
        while (candidate.exists()) {
            candidate = File(this, "$stem ($index)$extension")
            index += 1
        }
        return candidate
    }

    companion object {
        const val musicDirectoryName = "music"
        const val audioCacheDirectoryName = "audio-cache"
        const val defaultMaxMusicBytes: Long = 512L * 1024L * 1024L
        private const val defaultBufferSize = 64 * 1024

        private fun buildFileName(
            music: MusicItem,
            quality: Quality,
            extension: String,
        ): String {
            val singer = music.singers.joinToString("、").ifBlank { "Unknown" }
            val baseName = "${music.name} - $singer [${music.source.value}-${quality.lxName}]"
            return baseName.safeFileName() + extension
        }

        private fun pickExtension(
            mimeType: String?,
            remoteUrl: String,
        ): String {
            val normalizedMime = mimeType?.substringBefore(";")?.lowercase()
            return when (normalizedMime) {
                "audio/mpeg", "audio/mp3" -> ".mp3"
                "audio/flac", "audio/x-flac" -> ".flac"
                "audio/wav", "audio/wave", "audio/x-wav" -> ".wav"
                "audio/aac", "audio/aacp" -> ".aac"
                "audio/ogg", "application/ogg" -> ".ogg"
                "audio/mp4", "audio/x-m4a" -> ".m4a"
                else -> remoteUrl.substringBefore("?")
                    .substringBefore("#")
                    .substringAfterLast("/", "")
                    .substringAfterLast(".", "")
                    .lowercase()
                    .takeIf { it in setOf("mp3", "flac", "wav", "aac", "ogg", "m4a") }
                    ?.let { ".$it" }
                    ?: ".mp3"
            }
        }

        private fun String.safeFileName(): String {
            return replace(Regex("""[\\/:*?"<>|\p{Cntrl}]+"""), "_")
                .replace(Regex("""\s+"""), " ")
                .trim(' ', '.', '_')
                .ifBlank { "music" }
                .take(160)
        }
    }
}
