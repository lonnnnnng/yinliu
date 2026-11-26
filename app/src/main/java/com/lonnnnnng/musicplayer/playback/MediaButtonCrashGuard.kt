package com.lonnnnnng.musicplayer.playback

import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.KeyEvent
import androidx.media3.common.Player
import androidx.media3.session.MediaSession
import androidx.media3.session.legacy.MediaSessionCompat
import java.util.concurrent.atomic.AtomicBoolean

private const val MEDIA_BUTTON_GUARD_TAG = "MediaButtonCrashGuard"
private val hasLoggedEmptyPackageCrash = AtomicBoolean(false)

/**
 * Shields Media3's legacy media-button callback from MIUI/Android 11 controller
 * info events that sometimes contain an empty package name.
 */
internal object MediaButtonCrashGuard {
    fun install(mediaSession: MediaSession, player: Player): Boolean {
        return runCatching {
            val sessionImpl = mediaSession.hiddenMethod("getImpl") ?: return false
            val legacyStub = sessionImpl.hiddenMethod("getMediaSessionLegacyStub")
                ?: sessionImpl.hiddenField("sessionLegacyStub")
                ?: return false
            val sessionCompat = legacyStub.hiddenMethod("getSessionCompat") as? MediaSessionCompat
                ?: legacyStub.hiddenField("sessionCompat") as? MediaSessionCompat
                ?: return false
            val delegate = legacyStub as? MediaSessionCompat.Callback ?: return false
            sessionCompat.setCallback(
                GuardedMediaSessionCallback(
                    delegate = delegate,
                    fallback = MediaButtonFallbackController(player),
                ),
                Handler(Looper.getMainLooper()),
            )
            true
        }.onFailure { error ->
            Log.w(MEDIA_BUTTON_GUARD_TAG, "Unable to install media button crash guard.", error)
        }.getOrDefault(false)
    }

    private fun Any.hiddenMethod(name: String): Any? {
        var type: Class<*>? = javaClass
        while (type != null) {
            val method = runCatching { type.getDeclaredMethod(name) }.getOrNull()
            if (method != null) {
                method.isAccessible = true
                return method.invoke(this)
            }
            type = type.superclass
        }
        return null
    }

    private fun Any.hiddenField(name: String): Any? {
        var type: Class<*>? = javaClass
        while (type != null) {
            val field = runCatching { type.getDeclaredField(name) }.getOrNull()
            if (field != null) {
                field.isAccessible = true
                return field.get(this)
            }
            type = type.superclass
        }
        return null
    }
}

private class GuardedMediaSessionCallback(
    private val delegate: MediaSessionCompat.Callback,
    private val fallback: MediaButtonFallbackController,
) : MediaSessionCompat.Callback() {
    override fun onMediaButtonEvent(mediaButtonEvent: Intent): Boolean {
        return runBooleanDelegate(
            fallback = { fallback.handleMediaButtonIntent(mediaButtonEvent) },
            delegate = { delegate.onMediaButtonEvent(mediaButtonEvent) },
        )
    }

    override fun onPrepare() {
        runDelegate(fallback = { fallback.prepare() }) { delegate.onPrepare() }
    }

    override fun onPlay() {
        runDelegate(fallback = { fallback.play() }) { delegate.onPlay() }
    }

    override fun onPause() {
        runDelegate(fallback = { fallback.pause() }) { delegate.onPause() }
    }

    override fun onStop() {
        runDelegate(fallback = { fallback.stop() }) { delegate.onStop() }
    }

    override fun onSkipToNext() {
        runDelegate(fallback = { fallback.next() }) { delegate.onSkipToNext() }
    }

    override fun onSkipToPrevious() {
        runDelegate(fallback = { fallback.previous() }) { delegate.onSkipToPrevious() }
    }

    override fun onFastForward() {
        runDelegate(fallback = { fallback.seekForward() }) { delegate.onFastForward() }
    }

    override fun onRewind() {
        runDelegate(fallback = { fallback.seekBack() }) { delegate.onRewind() }
    }

    override fun onSeekTo(pos: Long) {
        runDelegate(fallback = { fallback.seekTo(pos) }) { delegate.onSeekTo(pos) }
    }

    override fun onSetPlaybackSpeed(speed: Float) {
        runDelegate(fallback = { fallback.setPlaybackSpeed(speed) }) {
            delegate.onSetPlaybackSpeed(speed)
        }
    }

    private fun runDelegate(
        fallback: () -> Unit,
        delegate: () -> Unit,
    ) {
        runBooleanDelegate(
            fallback = {
                fallback()
                true
            },
            delegate = {
                delegate()
                true
            },
        )
    }

    private fun runBooleanDelegate(
        fallback: () -> Boolean,
        delegate: () -> Boolean,
    ): Boolean {
        return try {
            delegate()
        } catch (error: RuntimeException) {
            if (!error.isEmptyControllerPackageNameCrash()) {
                throw error
            }
            logEmptyPackageFallback(error)
            fallback()
        }
    }

    private fun logEmptyPackageFallback(error: RuntimeException) {
        val message = "Media button controller package was empty; using direct playback fallback."
        if (hasLoggedEmptyPackageCrash.compareAndSet(false, true)) {
            Log.w(MEDIA_BUTTON_GUARD_TAG, message, error)
        } else {
            Log.w(MEDIA_BUTTON_GUARD_TAG, message)
        }
    }
}

private class MediaButtonFallbackController(
    private val player: Player,
) {
    fun handleMediaButtonIntent(intent: Intent?): Boolean {
        val event = intent?.mediaButtonKeyEvent() ?: return false
        val command = mediaButtonFallbackCommand(
            action = event.action,
            repeatCount = event.repeatCount,
            keyCode = event.keyCode,
        ) ?: return false
        dispatch(command)
        return true
    }

    fun prepare() {
        player.prepare()
    }

    fun play() {
        player.play()
    }

    fun pause() {
        player.pause()
    }

    fun stop() {
        player.stop()
    }

    fun previous() {
        player.seekToPrevious()
    }

    fun next() {
        player.seekToNext()
    }

    fun seekBack() {
        player.seekBack()
    }

    fun seekForward() {
        player.seekForward()
    }

    fun seekTo(positionMs: Long) {
        player.seekTo(positionMs.coerceAtLeast(0))
    }

    fun setPlaybackSpeed(speed: Float) {
        player.setPlaybackSpeed(speed)
    }

    private fun dispatch(command: MediaButtonFallbackCommand) {
        when (command) {
            MediaButtonFallbackCommand.PLAY -> play()
            MediaButtonFallbackCommand.PAUSE -> pause()
            MediaButtonFallbackCommand.TOGGLE_PLAY_PAUSE -> if (player.isPlaying) pause() else play()
            MediaButtonFallbackCommand.PREVIOUS -> previous()
            MediaButtonFallbackCommand.NEXT -> next()
            MediaButtonFallbackCommand.STOP -> stop()
            MediaButtonFallbackCommand.SEEK_BACK -> seekBack()
            MediaButtonFallbackCommand.SEEK_FORWARD -> seekForward()
        }
    }
}

internal enum class MediaButtonFallbackCommand {
    PLAY,
    PAUSE,
    TOGGLE_PLAY_PAUSE,
    PREVIOUS,
    NEXT,
    STOP,
    SEEK_BACK,
    SEEK_FORWARD,
}

internal fun mediaButtonFallbackCommand(
    action: Int,
    repeatCount: Int,
    keyCode: Int,
): MediaButtonFallbackCommand? {
    if (action != KeyEvent.ACTION_DOWN || repeatCount > 0) return null
    return when (keyCode) {
        KeyEvent.KEYCODE_MEDIA_PLAY -> MediaButtonFallbackCommand.PLAY
        KeyEvent.KEYCODE_MEDIA_PAUSE -> MediaButtonFallbackCommand.PAUSE
        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
        KeyEvent.KEYCODE_HEADSETHOOK,
        -> MediaButtonFallbackCommand.TOGGLE_PLAY_PAUSE
        KeyEvent.KEYCODE_MEDIA_PREVIOUS -> MediaButtonFallbackCommand.PREVIOUS
        KeyEvent.KEYCODE_MEDIA_NEXT -> MediaButtonFallbackCommand.NEXT
        KeyEvent.KEYCODE_MEDIA_STOP -> MediaButtonFallbackCommand.STOP
        KeyEvent.KEYCODE_MEDIA_REWIND -> MediaButtonFallbackCommand.SEEK_BACK
        KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> MediaButtonFallbackCommand.SEEK_FORWARD
        else -> null
    }
}

internal fun Throwable.isEmptyControllerPackageNameCrash(): Boolean {
    return generateSequence(this) { it.cause }.any { error ->
        error is IllegalArgumentException &&
            error.message?.contains("packageName should be nonempty", ignoreCase = true) == true
    }
}

private fun Intent.mediaButtonKeyEvent(): KeyEvent? {
    return if (Build.VERSION.SDK_INT >= 33) {
        getParcelableExtra(Intent.EXTRA_KEY_EVENT, KeyEvent::class.java)
    } else {
        @Suppress("DEPRECATION")
        getParcelableExtra(Intent.EXTRA_KEY_EVENT)
    }
}
