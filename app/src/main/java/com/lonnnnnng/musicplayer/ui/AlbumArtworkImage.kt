package com.lonnnnnng.musicplayer.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import java.util.concurrent.TimeUnit
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.ByteArrayOutputStream
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Response
import java.io.IOException
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File

@Composable
fun AlbumArtworkImage(
    localPath: String,
    remoteUrl: String,
    fallbackLabel: String,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val client = artworkHttpClient
    var visible by remember { mutableStateOf(false) }
    val state by produceState<AlbumArtworkLoadState>(
        initialValue = AlbumArtworkLoadState.Empty,
        localPath,
        remoteUrl,
        visible,
    ) {
        if (!visible) { value = AlbumArtworkLoadState.Empty; return@produceState }
        val local = localPath.takeIf { it.isNotBlank() }
        val remote = remoteUrl.takeIf { it.isNotBlank() }
        if (local == null && remote == null) {
            value = AlbumArtworkLoadState.Empty
            return@produceState
        }

        value = AlbumArtworkLoadState.Loading
        value = withContext(Dispatchers.IO) {
            artworkLoads.withPermit {
                loadAlbumArtworkBitmap(context, local, remote, client)
                    ?.let { AlbumArtworkLoadState.Loaded(it) }
                    ?: AlbumArtworkLoadState.Error
            }
        }
    }

    Box(
        modifier = modifier
            // long: 长列表仅加载可见封面，离开视口后释放视图持有的位图，内存缓存继续有界复用。
            .onGloballyPositioned { coordinates ->
                val bounds = coordinates.boundsInWindow()
                visible = bounds.width > 0f && bounds.height > 0f
            }
            .aspectRatio(1f)
            .clip(MusicAppShapes.Cover)
            .background(MusicAppColors.SurfaceSoft),
        contentAlignment = Alignment.Center,
    ) {
        when (val current = state) {
            AlbumArtworkLoadState.Empty,
            AlbumArtworkLoadState.Error -> ArtworkFallback(fallbackLabel)
            AlbumArtworkLoadState.Loading -> ArtworkSkeleton()
            is AlbumArtworkLoadState.Loaded -> Image(
                bitmap = current.bitmap.asImageBitmap(),
                contentDescription = "专辑封面",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        }
    }
}

@Composable
private fun ArtworkSkeleton() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.Bottom),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.72f)
                .height(8.dp)
                .clip(MusicAppShapes.Pill)
                .background(MusicAppColors.Line.copy(alpha = 0.66f)),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth(0.46f)
                .height(7.dp)
                .clip(MusicAppShapes.Pill)
                .background(MusicAppColors.Line.copy(alpha = 0.50f)),
        )
    }
}

@Composable
private fun ArtworkFallback(label: String) {
    val base = MusicAppColors.SurfaceSoft
    val ink = MusicAppColors.InkMuted
    val accent = MusicAppColors.Primary
    // long: 缺少真实封面时使用统一唱片占位，不把平台缩写伪装成专辑信息。
    Canvas(Modifier.fillMaxSize().background(base)) {
        val center = Offset(size.width * 0.55f, size.height * 0.48f)
        val radius = size.minDimension * 0.36f
        drawCircle(ink.copy(alpha = 0.14f), radius, center)
        for (i in 1..4) drawCircle(ink.copy(alpha = 0.15f), radius * (0.42f + i * 0.13f), center, style = Stroke(size.minDimension * 0.006f))
        drawCircle(accent, radius * 0.23f, center)
        drawCircle(base, radius * 0.055f, center)
    }
}

private sealed interface AlbumArtworkLoadState {
    data object Empty : AlbumArtworkLoadState
    data object Loading : AlbumArtworkLoadState
    data object Error : AlbumArtworkLoadState
    data class Loaded(val bitmap: Bitmap) : AlbumArtworkLoadState
}

// long: 列表、播放条和全屏播放器复用连接与有限内存缓存，滚动不会为每张封面创建网络连接池。
private val artworkHttpClient = OkHttpClient.Builder().callTimeout(12, TimeUnit.SECONDS).build()
private val artworkLoads = Semaphore(4)
private val artworkMemoryCache = object : LruCache<String, Bitmap>(16 * 1024 * 1024) {
    override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
}

@Composable
internal fun rememberPlayerTint(localPath: String, remoteUrl: String): Color {
    val context = LocalContext.current
    val tint by produceState(Color(0xFF252831), localPath, remoteUrl) {
        value = withContext(Dispatchers.IO) {
            artworkLoads.withPermit {
                val bitmap = loadAlbumArtworkBitmap(context, localPath.takeIf { it.isNotBlank() },
                    remoteUrl.takeIf { it.isNotBlank() }, artworkHttpClient)
                if (bitmap == null) return@withPermit Color(0xFF252831)
                // long: 仅封面变化时在后台稀疏采样，压低亮度保证白字对比；复用有界位图缓存，不在旋转帧解码。
                var red = 0L; var green = 0L; var blue = 0L
                for (y in 0 until 8) for (x in 0 until 8) {
                    val pixel = bitmap.getPixel(x * (bitmap.width - 1) / 7, y * (bitmap.height - 1) / 7)
                    red += android.graphics.Color.red(pixel)
                    green += android.graphics.Color.green(pixel)
                    blue += android.graphics.Color.blue(pixel)
                }
                Color((red / 64f / 255f * 0.25f + 0.08f),
                    (green / 64f / 255f * 0.25f + 0.08f), (blue / 64f / 255f * 0.25f + 0.08f))
            }
        }
    }
    return tint
}

private suspend fun loadAlbumArtworkBitmap(
    context: Context,
    localPath: String?,
    remoteUrl: String?,
    client: OkHttpClient,
): Bitmap? {
    val key = "$localPath|$remoteUrl"
    artworkMemoryCache.get(key)?.let { return it }
    val bitmap = localPath?.let { loadLocalAlbumArtwork(context, it) }
        ?: remoteUrl?.let { loadRemoteAlbumArtwork(it, client) }
    if (bitmap != null) artworkMemoryCache.put(key, bitmap)
    return bitmap
}

private fun loadLocalAlbumArtwork(
    context: Context,
    localPath: String,
): Bitmap? {
    return localAlbumArtworkCandidates(context, localPath)
        .firstNotNullOfOrNull { file ->
            runCatching {
                if (file.isFile) {
                    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(file.absolutePath, options)
                    options.inJustDecodeBounds = false
                    options.inSampleSize = artworkSampleSize(options.outWidth, options.outHeight)
                    BitmapFactory.decodeFile(file.absolutePath, options)
                } else null
            }.getOrNull()
        }
}

private fun localAlbumArtworkCandidates(
    context: Context,
    localPath: String,
): List<File> {
    val direct = File(localPath)
    if (direct.isAbsolute) return listOf(direct)
    return listOfNotNull(
        File(context.filesDir, localPath),
        File(context.cacheDir, localPath),
        context.filesDir.parentFile?.let { File(it, localPath) },
    )
}

private suspend fun loadRemoteAlbumArtwork(remoteUrl: String, client: OkHttpClient): Bitmap? {
    if (!remoteUrl.startsWith("http://") && !remoteUrl.startsWith("https://")) return null
    val request = runCatching { Request.Builder().url(remoteUrl).get().build() }.getOrNull() ?: return null
    return suspendCancellableCoroutine { continuation ->
        val call = client.newCall(request)
        // long: 离开视口或切歌立即释放网络与并发名额，慢封面不能阻挡下一首的封面加载。
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, error: IOException) {
                if (continuation.isActive) continuation.resume(null)
            }
            override fun onResponse(call: Call, response: Response) {
                val bitmap = runCatching { response.use(::decodeArtworkResponse) }.getOrNull()
                if (continuation.isActive) continuation.resume(bitmap)
            }
        })
    }
}

private fun decodeArtworkResponse(response: Response): Bitmap? {
    if (!response.isSuccessful) return null
    return response.body?.byteStream()?.use { input ->
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var count = input.read(buffer)
        while (count >= 0) {
            if (output.size() + count > 6 * 1024 * 1024) return@use null
            output.write(buffer, 0, count)
            count = input.read(buffer)
        }
        val bytes = output.toByteArray()
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        options.inJustDecodeBounds = false
        options.inSampleSize = artworkSampleSize(options.outWidth, options.outHeight)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    }
}

private fun artworkSampleSize(width: Int, height: Int): Int {
    var sample = 1
    while (width / sample > 1024 || height / sample > 1024) sample *= 2
    return sample
}
