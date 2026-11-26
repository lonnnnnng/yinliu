package com.lonnnnnng.musicplayer.persistence

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.lonnnnnng.musicplayer.model.AppThemeMode
import com.lonnnnnng.musicplayer.model.ContentSourcePreferences
import com.lonnnnnng.musicplayer.model.Quality
import com.lonnnnnng.musicplayer.playback.PlayMode
import com.lonnnnnng.musicplayer.playback.PlaybackSettings
import com.lonnnnnng.musicplayer.resolver.MusicResolveSettings
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable

private val Context.appSettingsDataStore by preferencesDataStore(name = "app_settings")

@Serializable
data class AppSettings(
    val currentApiSource: String? = null,
    val preferredQuality: Quality = Quality.K320,
    val playMode: PlayMode = PlayMode.SEQUENCE,
    val volume: Float = 1f,
    val playbackRate: Float = 1f,
    val cacheSizeMb: Int = 512,
    val savePlayPosition: Boolean = true,
    val handleAudioFocus: Boolean = true,
    val enableAudioOffload: Boolean = false,
    val showNotificationArtwork: Boolean = true,
    val fadePlayback: Boolean = false,
    val sleepTimerMinutes: Int = 0,
    val showTranslatedLyric: Boolean = true,
    val showRomanizedLyric: Boolean = false,
    val enableDesktopLyric: Boolean = false,
    val language: String = "system",
    val theme: String = "system",
    val contentSourcePreferences: ContentSourcePreferences = ContentSourcePreferences(),
    val musicResolveSettings: MusicResolveSettings = MusicResolveSettings(),
) {
    fun toPlaybackSettings(): PlaybackSettings {
        return PlaybackSettings(
            volume = volume,
            playbackRate = playbackRate,
            savePlayPosition = savePlayPosition,
            handleAudioFocus = handleAudioFocus,
            showNotificationArtwork = showNotificationArtwork,
            fadePlayback = fadePlayback,
            sleepTimerMinutes = sleepTimerMinutes,
        ).sanitized()
    }
}

class AppSettingsStore(
    private val dataStore: DataStore<Preferences>,
) {
    constructor(context: Context) : this(context.applicationContext.appSettingsDataStore)

    val settings: Flow<AppSettings> = dataStore.data
        .catch { error ->
            if (error is IOException) {
                emit(emptyPreferences())
            } else {
                throw error
            }
        }
        .map(::toSettings)

    suspend fun save(settings: AppSettings) {
        dataStore.edit { preferences ->
            preferences[currentApiSourceKey] = settings.currentApiSource.orEmpty()
            preferences[preferredQualityKey] = settings.preferredQuality.lxName
            preferences[playModeKey] = settings.playMode.name
            preferences[volumeKey] = settings.volume.coerceIn(
                PlaybackSettings.MIN_VOLUME,
                PlaybackSettings.MAX_VOLUME,
            )
            preferences[playbackRateKey] = settings.playbackRate.coerceIn(
                PlaybackSettings.MIN_PLAYBACK_RATE,
                PlaybackSettings.MAX_PLAYBACK_RATE,
            )
            preferences[cacheSizeMbKey] = settings.cacheSizeMb.coerceAtLeast(0)
            preferences[savePlayPositionKey] = settings.savePlayPosition
            preferences[handleAudioFocusKey] = settings.handleAudioFocus
            preferences[enableAudioOffloadKey] = settings.enableAudioOffload
            preferences[showNotificationArtworkKey] = settings.showNotificationArtwork
            preferences[fadePlaybackKey] = settings.fadePlayback
            preferences[sleepTimerMinutesKey] = settings.sleepTimerMinutes.coerceIn(
                PlaybackSettings.MIN_SLEEP_TIMER_MINUTES,
                PlaybackSettings.MAX_SLEEP_TIMER_MINUTES,
            )
            preferences[showTranslatedLyricKey] = settings.showTranslatedLyric
            preferences[showRomanizedLyricKey] = settings.showRomanizedLyric
            preferences[enableDesktopLyricKey] = settings.enableDesktopLyric
            preferences[languageKey] = settings.language
            preferences[themeKey] = AppThemeMode.fromValue(settings.theme).value
            val contentSourcePreferences = settings.contentSourcePreferences.sanitized()
            preferences[contentSourceOrderKey] = contentSourcePreferences.orderedSourceIds.joinToString(",")
            preferences[contentSourceEnabledKey] = contentSourcePreferences.enabledSourceIds.joinToString(",")
            preferences[contentSourceDefaultKey] = contentSourcePreferences.defaultSourceId
            val musicResolveSettings = settings.musicResolveSettings.sanitized()
            preferences[resolveRequestsPerSourceKey] = musicResolveSettings.requestsPerSource
            preferences[resolveMaxPlaybackRecoveryAttemptsKey] = musicResolveSettings.maxPlaybackRecoveryAttempts
            preferences[resolveAlternateSearchResultLimitKey] = musicResolveSettings.alternateSearchResultLimit
            preferences[resolvePlaybackStartTimeoutSecondsKey] = musicResolveSettings.playbackStartTimeoutSeconds
            preferences[resolveMaxAutoSkipTracksKey] = musicResolveSettings.maxAutoSkipTracks
            preferences[resolveAllowCrossPlatformKey] = musicResolveSettings.allowCrossPlatform
            preferences[resolveAlternateSearchTimeoutSecondsKey] = musicResolveSettings.alternateSearchTimeoutSeconds
            preferences[resolveTrackRetryDelayMillisecondsKey] = musicResolveSettings.trackRetryDelayMilliseconds
            preferences[resolveRequestTimeoutSecondsKey] = musicResolveSettings.requestTimeoutSeconds
            preferences[resolveSourceTimeoutSecondsKey] = musicResolveSettings.sourceTimeoutSeconds
            preferences[resolveRetryDelayMillisecondsKey] = musicResolveSettings.retryDelayMilliseconds
            preferences[resolveTrackAttemptsKey] = musicResolveSettings.trackAttempts
            preferences[resolveTotalBudgetSecondsKey] = musicResolveSettings.totalBudgetSeconds
            preferences[resolveAutoSkipRoundBudgetSecondsKey] = musicResolveSettings.autoSkipRoundBudgetSeconds
            preferences[resolveFailureCooldownMinutesKey] = musicResolveSettings.failureCooldownMinutes
            preferences[resolveMaxAlternateCandidatesKey] = musicResolveSettings.maxAlternateCandidates
            preferences[resolveAutoSkipFailedTracksKey] = musicResolveSettings.autoSkipFailedTracks
        }
    }

    suspend fun updatePreferredQuality(quality: Quality) {
        dataStore.edit { preferences ->
            preferences[preferredQualityKey] = quality.lxName
        }
    }

    suspend fun updatePlayMode(playMode: PlayMode) {
        dataStore.edit { preferences ->
            preferences[playModeKey] = playMode.name
        }
    }

    suspend fun updateCurrentApiSource(apiId: String?) {
        dataStore.edit { preferences ->
            preferences[currentApiSourceKey] = apiId.orEmpty()
        }
    }

    suspend fun updatePlaybackSettings(settings: PlaybackSettings) {
        val sanitized = settings.sanitized()
        dataStore.edit { preferences ->
            preferences[volumeKey] = sanitized.volume
            preferences[playbackRateKey] = sanitized.playbackRate
            preferences[savePlayPositionKey] = sanitized.savePlayPosition
            preferences[handleAudioFocusKey] = sanitized.handleAudioFocus
            preferences[showNotificationArtworkKey] = sanitized.showNotificationArtwork
            preferences[fadePlaybackKey] = sanitized.fadePlayback
            preferences[sleepTimerMinutesKey] = sanitized.sleepTimerMinutes
        }
    }

    suspend fun updateMusicResolveSettings(settings: MusicResolveSettings) {
        val sanitized = settings.sanitized()
        dataStore.edit { preferences ->
            preferences[resolveRequestsPerSourceKey] = sanitized.requestsPerSource
            preferences[resolveMaxPlaybackRecoveryAttemptsKey] = sanitized.maxPlaybackRecoveryAttempts
            preferences[resolveAlternateSearchResultLimitKey] = sanitized.alternateSearchResultLimit
            preferences[resolvePlaybackStartTimeoutSecondsKey] = sanitized.playbackStartTimeoutSeconds
            preferences[resolveMaxAutoSkipTracksKey] = sanitized.maxAutoSkipTracks
            preferences[resolveAllowCrossPlatformKey] = sanitized.allowCrossPlatform
            preferences[resolveAlternateSearchTimeoutSecondsKey] = sanitized.alternateSearchTimeoutSeconds
            preferences[resolveTrackRetryDelayMillisecondsKey] = sanitized.trackRetryDelayMilliseconds
            preferences[resolveRequestTimeoutSecondsKey] = sanitized.requestTimeoutSeconds
            preferences[resolveSourceTimeoutSecondsKey] = sanitized.sourceTimeoutSeconds
            preferences[resolveRetryDelayMillisecondsKey] = sanitized.retryDelayMilliseconds
            preferences[resolveTrackAttemptsKey] = sanitized.trackAttempts
            preferences[resolveTotalBudgetSecondsKey] = sanitized.totalBudgetSeconds
            preferences[resolveAutoSkipRoundBudgetSecondsKey] = sanitized.autoSkipRoundBudgetSeconds
            preferences[resolveFailureCooldownMinutesKey] = sanitized.failureCooldownMinutes
            preferences[resolveMaxAlternateCandidatesKey] = sanitized.maxAlternateCandidates
            preferences[resolveAutoSkipFailedTracksKey] = sanitized.autoSkipFailedTracks
        }
    }

    suspend fun updateContentSourcePreferences(contentSourcePreferences: ContentSourcePreferences) {
        val sanitized = contentSourcePreferences.sanitized()
        dataStore.edit { preferences ->
            preferences[contentSourceOrderKey] = sanitized.orderedSourceIds.joinToString(",")
            preferences[contentSourceEnabledKey] = sanitized.enabledSourceIds.joinToString(",")
            preferences[contentSourceDefaultKey] = sanitized.defaultSourceId
        }
    }

    suspend fun updateThemeMode(themeMode: AppThemeMode) {
        dataStore.edit { preferences ->
            preferences[themeKey] = themeMode.value
        }
    }

    suspend fun clear() {
        dataStore.edit { preferences ->
            preferences.clear()
        }
    }

    private fun toSettings(preferences: Preferences): AppSettings {
        val defaults = AppSettings()
        return AppSettings(
            currentApiSource = preferences[currentApiSourceKey]?.takeIf { it.isNotBlank() },
            preferredQuality = preferences[preferredQualityKey]
                ?.let(Quality::fromLxName)
                ?: defaults.preferredQuality,
            playMode = preferences[playModeKey]
                ?.let { raw -> runCatching { PlayMode.valueOf(raw) }.getOrNull() }
                ?: defaults.playMode,
            volume = preferences[volumeKey]?.coerceIn(
                PlaybackSettings.MIN_VOLUME,
                PlaybackSettings.MAX_VOLUME,
            ) ?: defaults.volume,
            playbackRate = preferences[playbackRateKey]?.coerceIn(
                PlaybackSettings.MIN_PLAYBACK_RATE,
                PlaybackSettings.MAX_PLAYBACK_RATE,
            ) ?: defaults.playbackRate,
            cacheSizeMb = preferences[cacheSizeMbKey]?.coerceAtLeast(0) ?: defaults.cacheSizeMb,
            savePlayPosition = preferences[savePlayPositionKey] ?: defaults.savePlayPosition,
            handleAudioFocus = preferences[handleAudioFocusKey] ?: defaults.handleAudioFocus,
            enableAudioOffload = preferences[enableAudioOffloadKey] ?: defaults.enableAudioOffload,
            showNotificationArtwork = preferences[showNotificationArtworkKey]
                ?: defaults.showNotificationArtwork,
            fadePlayback = preferences[fadePlaybackKey] ?: defaults.fadePlayback,
            sleepTimerMinutes = preferences[sleepTimerMinutesKey]?.coerceIn(
                PlaybackSettings.MIN_SLEEP_TIMER_MINUTES,
                PlaybackSettings.MAX_SLEEP_TIMER_MINUTES,
            ) ?: defaults.sleepTimerMinutes,
            showTranslatedLyric = preferences[showTranslatedLyricKey] ?: defaults.showTranslatedLyric,
            showRomanizedLyric = preferences[showRomanizedLyricKey] ?: defaults.showRomanizedLyric,
            enableDesktopLyric = preferences[enableDesktopLyricKey] ?: defaults.enableDesktopLyric,
            language = preferences[languageKey] ?: defaults.language,
            theme = AppThemeMode.fromValue(preferences[themeKey] ?: defaults.theme).value,
            contentSourcePreferences = ContentSourcePreferences(
                orderedSourceIds = preferences[contentSourceOrderKey].toSourceIdList(defaults.contentSourcePreferences.orderedSourceIds),
                enabledSourceIds = preferences[contentSourceEnabledKey].toSourceIdList(
                    defaults.contentSourcePreferences.enabledSourceIds.toList(),
                ).toSet(),
                defaultSourceId = preferences[contentSourceDefaultKey]
                    ?.takeIf { it.isNotBlank() }
                    ?: defaults.contentSourcePreferences.defaultSourceId,
            ).sanitized(),
            musicResolveSettings = MusicResolveSettings(
                maxPlaybackRecoveryAttempts = preferences[resolveMaxPlaybackRecoveryAttemptsKey] ?: defaults.musicResolveSettings.maxPlaybackRecoveryAttempts,
                alternateSearchResultLimit = preferences[resolveAlternateSearchResultLimitKey] ?: defaults.musicResolveSettings.alternateSearchResultLimit,
                playbackStartTimeoutSeconds = preferences[resolvePlaybackStartTimeoutSecondsKey] ?: defaults.musicResolveSettings.playbackStartTimeoutSeconds,
                maxAutoSkipTracks = preferences[resolveMaxAutoSkipTracksKey] ?: defaults.musicResolveSettings.maxAutoSkipTracks,
                allowCrossPlatform = preferences[resolveAllowCrossPlatformKey] ?: defaults.musicResolveSettings.allowCrossPlatform,
                alternateSearchTimeoutSeconds = preferences[resolveAlternateSearchTimeoutSecondsKey] ?: defaults.musicResolveSettings.alternateSearchTimeoutSeconds,
                trackRetryDelayMilliseconds = preferences[resolveTrackRetryDelayMillisecondsKey] ?: defaults.musicResolveSettings.trackRetryDelayMilliseconds,
                requestTimeoutSeconds = preferences[resolveRequestTimeoutSecondsKey] ?: defaults.musicResolveSettings.requestTimeoutSeconds,
                requestsPerSource = preferences[resolveRequestsPerSourceKey] ?: defaults.musicResolveSettings.requestsPerSource,
                sourceTimeoutSeconds = preferences[resolveSourceTimeoutSecondsKey] ?: defaults.musicResolveSettings.sourceTimeoutSeconds,
                retryDelayMilliseconds = preferences[resolveRetryDelayMillisecondsKey] ?: defaults.musicResolveSettings.retryDelayMilliseconds,
                trackAttempts = preferences[resolveTrackAttemptsKey] ?: defaults.musicResolveSettings.trackAttempts,
                totalBudgetSeconds = preferences[resolveTotalBudgetSecondsKey] ?: defaults.musicResolveSettings.totalBudgetSeconds,
                autoSkipRoundBudgetSeconds = preferences[resolveAutoSkipRoundBudgetSecondsKey] ?: defaults.musicResolveSettings.autoSkipRoundBudgetSeconds,
                failureCooldownMinutes = preferences[resolveFailureCooldownMinutesKey] ?: defaults.musicResolveSettings.failureCooldownMinutes,
                maxAlternateCandidates = preferences[resolveMaxAlternateCandidatesKey] ?: defaults.musicResolveSettings.maxAlternateCandidates,
                autoSkipFailedTracks = preferences[resolveAutoSkipFailedTracksKey] ?: defaults.musicResolveSettings.autoSkipFailedTracks,
            ).sanitized(),
        )
    }

    private fun String?.toSourceIdList(defaults: List<String>): List<String> {
        return this
            ?.split(",")
            ?.map { it.trim().lowercase() }
            ?.filter { it.isNotBlank() }
            ?.distinct()
            ?.takeIf { it.isNotEmpty() }
            ?: defaults
    }

    private companion object {
        val resolveMaxPlaybackRecoveryAttemptsKey = intPreferencesKey("resolve_max_playback_recovery_attempts")
        val resolveAlternateSearchResultLimitKey = intPreferencesKey("resolve_alternate_search_result_limit")
        val resolvePlaybackStartTimeoutSecondsKey = intPreferencesKey("resolve_playback_start_timeout_seconds")
        val resolveMaxAutoSkipTracksKey = intPreferencesKey("resolve_max_auto_skip_tracks")
        val resolveAllowCrossPlatformKey = booleanPreferencesKey("resolve_allow_cross_platform")
        val resolveAlternateSearchTimeoutSecondsKey = intPreferencesKey("resolve_alternate_search_timeout_seconds")
        val resolveTrackRetryDelayMillisecondsKey = intPreferencesKey("resolve_track_retry_delay_milliseconds")
        val resolveRequestTimeoutSecondsKey = intPreferencesKey("resolve_request_timeout_seconds")
        val currentApiSourceKey = stringPreferencesKey("current_api_source")
        val preferredQualityKey = stringPreferencesKey("preferred_quality")
        val playModeKey = stringPreferencesKey("play_mode")
        val volumeKey = floatPreferencesKey("volume")
        val playbackRateKey = floatPreferencesKey("playback_rate")
        val cacheSizeMbKey = intPreferencesKey("cache_size_mb")
        val savePlayPositionKey = booleanPreferencesKey("save_play_position")
        val handleAudioFocusKey = booleanPreferencesKey("handle_audio_focus")
        val enableAudioOffloadKey = booleanPreferencesKey("enable_audio_offload")
        val showNotificationArtworkKey = booleanPreferencesKey("show_notification_artwork")
        val fadePlaybackKey = booleanPreferencesKey("fade_playback")
        val sleepTimerMinutesKey = intPreferencesKey("sleep_timer_minutes")
        val showTranslatedLyricKey = booleanPreferencesKey("show_translated_lyric")
        val showRomanizedLyricKey = booleanPreferencesKey("show_romanized_lyric")
        val enableDesktopLyricKey = booleanPreferencesKey("enable_desktop_lyric")
        val languageKey = stringPreferencesKey("language")
        val themeKey = stringPreferencesKey("theme")
        val contentSourceOrderKey = stringPreferencesKey("content_source_order")
        val contentSourceEnabledKey = stringPreferencesKey("content_source_enabled")
        val contentSourceDefaultKey = stringPreferencesKey("content_source_default")
        val resolveRequestsPerSourceKey = intPreferencesKey("resolve_requests_per_source")
        val resolveSourceTimeoutSecondsKey = intPreferencesKey("resolve_source_timeout_seconds")
        val resolveRetryDelayMillisecondsKey = intPreferencesKey("resolve_retry_delay_milliseconds")
        val resolveTrackAttemptsKey = intPreferencesKey("resolve_track_attempts")
        val resolveTotalBudgetSecondsKey = intPreferencesKey("resolve_total_budget_seconds")
        val resolveAutoSkipRoundBudgetSecondsKey = intPreferencesKey("resolve_auto_skip_round_budget_seconds")
        val resolveFailureCooldownMinutesKey = intPreferencesKey("resolve_failure_cooldown_minutes")
        val resolveMaxAlternateCandidatesKey = intPreferencesKey("resolve_max_alternate_candidates")
        val resolveAutoSkipFailedTracksKey = booleanPreferencesKey("resolve_auto_skip_failed_tracks")
    }
}
