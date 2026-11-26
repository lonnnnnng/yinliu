package com.lonnnnnng.musicplayer

import android.app.Application
import com.lonnnnnng.musicplayer.playback.PlaybackSession

class MusicApplication : Application() {
    val appUpdates by lazy { com.lonnnnnng.musicplayer.update.AppUpdateManager(this) }

    // long: Activity 与服务获取同一会话，返回退出或重建界面不再销毁队列消费者。
    val playbackSession: PlaybackSession by lazy { PlaybackSession(this) }
}
