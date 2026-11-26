package com.lonnnnnng.musicplayer.playback

// long: 同曲重试保留短退避，间隔从设置读取；次数与最终超时由单曲和整轮预算共同限制。
internal object AutoNextRetryPolicy {
    const val DEFAULT_RETRY_DELAY_MS = 500L

    fun delayMs(attempt: Int, baseDelayMs: Long = DEFAULT_RETRY_DELAY_MS): Long = when (attempt.coerceAtLeast(0)) {
        0 -> 0L
        1 -> baseDelayMs.coerceAtLeast(0L)
        else -> baseDelayMs.coerceAtLeast(0L) * 3L
    }
}
