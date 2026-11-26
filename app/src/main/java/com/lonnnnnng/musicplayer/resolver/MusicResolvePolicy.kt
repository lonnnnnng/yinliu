package com.lonnnnnng.musicplayer.resolver

object MusicResolvePolicy {
    const val TOTAL_TIMEOUT_MS = 60_000L
    const val SOURCE_ATTEMPT_TIMEOUT_MS = 15_000L
    const val FAILURE_COOLDOWN_MS = 5 * 60_000L
}

class MusicResolveTimeoutException(timeoutMs: Long) : IllegalStateException("音源解析已超过 ${timeoutMs / 1000} 秒总时限")
