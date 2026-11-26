package com.lonnnnnng.musicplayer.resolver

import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext

// long: 一轮播放使用同一配置快照，保存设置不会改变正在执行的重试次数或提前缩短预算。
internal class ResolveSettingsContext(val settings: MusicResolveSettings) : AbstractCoroutineContextElement(Key) {
    companion object Key : CoroutineContext.Key<ResolveSettingsContext>
}
