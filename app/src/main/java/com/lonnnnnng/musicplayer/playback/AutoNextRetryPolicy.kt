package com.lonnnnnng.musicplayer.playback

// long 2026-09-06: 自动下一曲解析失败多源于网络抖动或音源瞬时故障,按短退避重试同一首即可恢复,避免锁屏连续播放中断(参考 biu 项目 PlaybackRetryPolicy)。
internal object AutoNextRetryPolicy {
    const val MAX_ATTEMPTS = 3

    fun delayMs(attempt: Int): Long = when (attempt.coerceAtLeast(0)) {
        0 -> 0L
        1 -> 500L
        else -> 1_500L
    }
}
