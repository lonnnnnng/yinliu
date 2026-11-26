package com.lonnnnnng.musicplayer

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import androidx.core.view.WindowCompat
import com.lonnnnnng.musicplayer.model.AppThemeMode
import com.lonnnnnng.musicplayer.persistence.AppSettings
import com.lonnnnnng.musicplayer.persistence.AppSettingsStore
import com.lonnnnnng.musicplayer.ui.MusicAppColors
import com.lonnnnnng.musicplayer.ui.MusicPlayerApp
import com.lonnnnnng.musicplayer.ui.MusicAppTheme
import com.lonnnnnng.musicplayer.playback.PlaybackDiagnostics

class MainActivity : ComponentActivity() {
    private var externalSourceUri by mutableStateOf<Uri?>(null)
    private var externalAudioUri by mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        PlaybackDiagnostics.initialize(applicationContext)
        PlaybackDiagnostics.event("activity_created")
        (application as MusicApplication).playbackSession.attachUi()
        WindowCompat.setDecorFitsSystemWindows(window, false)
        applySystemBarPalette()
        intent?.toExternalImport()?.let(::applyExternalImport)
        setContent {
            val settingsStore = remember { AppSettingsStore(applicationContext) }
            val appSettings by settingsStore.settings.collectAsState(initial = AppSettings())
            MusicAppTheme(themeMode = AppThemeMode.fromValue(appSettings.theme)) {
                MusicPlayerApp(
                    externalSourceUri = externalSourceUri,
                    onExternalSourceUriConsumed = { externalSourceUri = null },
                    externalAudioUri = externalAudioUri,
                    onExternalAudioUriConsumed = { externalAudioUri = null },
                )
            }
        }
    }

    override fun onDestroy() {
        PlaybackDiagnostics.event("activity_destroyed", "finishing" to isFinishing,
            "changing_configuration" to isChangingConfigurations)
        super.onDestroy()
        if (!isChangingConfigurations) (application as MusicApplication).playbackSession.detachUi()
    }

    private fun applySystemBarPalette() {
        window.statusBarColor = AppStatusBarColor.toArgb()
        window.navigationBarColor = AppNavigationBarColor.toArgb()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            window.navigationBarDividerColor = AppNavigationBarColor.toArgb()
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = true
            isAppearanceLightNavigationBars = true
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.toExternalImport()?.let(::applyExternalImport)
    }

    private fun applyExternalImport(import: ExternalImport) {
        when (import) {
            is ExternalImport.Source -> externalSourceUri = import.uri
            is ExternalImport.Audio -> externalAudioUri = import.uri
        }
    }

    private fun Intent.toExternalImport(): ExternalImport? {
        val uri = when (action) {
            Intent.ACTION_VIEW -> data
            Intent.ACTION_SEND -> streamUri() ?: data
            Intent.ACTION_SEND_MULTIPLE -> streamUris().firstOrNull() ?: data
            else -> null
        } ?: return null
        val type = type.orEmpty().lowercase()
        return when {
            type.startsWith("audio/") -> ExternalImport.Audio(uri)
            type in sourceMimeTypes -> ExternalImport.Source(uri)
            uri.hasAudioExtension() -> ExternalImport.Audio(uri)
            uri.lastPathSegment.orEmpty().endsWith(".js", ignoreCase = true) -> ExternalImport.Source(uri)
            uri.lastPathSegment.orEmpty().endsWith(".mjs", ignoreCase = true) -> ExternalImport.Source(uri)
            else -> null
        }
    }

    private fun Uri.hasAudioExtension(): Boolean {
        val segment = lastPathSegment.orEmpty()
        return audioExtensions.any { extension ->
            segment.endsWith(extension, ignoreCase = true)
        }
    }

    private fun Intent.streamUri(): Uri? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            getParcelableExtra(Intent.EXTRA_STREAM) as? Uri
        }
    }

    private fun Intent.streamUris(): List<Uri> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)
        }.orEmpty()
    }

    private sealed interface ExternalImport {
        data class Source(val uri: Uri) : ExternalImport
        data class Audio(val uri: Uri) : ExternalImport
    }

    private companion object {
        val AppStatusBarColor get() = MusicAppColors.Background
        val AppNavigationBarColor get() = MusicAppColors.Background
        val sourceMimeTypes = setOf(
            "text/javascript",
            "application/javascript",
            "application/x-javascript",
            "text/plain",
        )
        val audioExtensions = setOf(
            ".mp3",
            ".flac",
            ".m4a",
            ".aac",
            ".ogg",
            ".wav",
            ".opus",
        )
    }
}
