package com.example.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.models.AudioQuality
import com.example.domain.models.RepeatMode
import com.example.domain.models.ShuffleMode
import com.example.domain.models.StreamingPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.morphDataStore: DataStore<Preferences> by preferencesDataStore(name = "morph_preferences")

data class StoredPlaybackPrefs(
    val lastPlayedSongId: String? = null,
    val lastPositionMs: Long = 0L,
    val shuffleMode: ShuffleMode = ShuffleMode.OFF,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val favoritesOnlyMode: Boolean = false,
    val activePlaybackCollectionId: String? = null,
    val activeBrowseCollectionId: String? = null
)

data class StoredEchoPrefs(
    val trackingEnabled: Boolean = true,
    val showSmartCollections: Boolean = false,
    val echoHintDismissed: Boolean = false,
    val collectionsHintDismissed: Boolean = false
)

data class StoredSourcePrefs(
    val folderUri: String? = null,
    val folderDisplayName: String? = null,
    val includeSubfolders: Boolean = true,
    val lastScanTimestamp: Long = 0L
)

class SettingsDataStore(private val context: Context) {

    private object Keys {
        val FOLDER_URI = stringPreferencesKey("folder_uri")
        val FOLDER_NAME = stringPreferencesKey("folder_display_name")
        val INCLUDE_SUBFOLDERS = booleanPreferencesKey("include_subfolders")
        val LAST_SCAN_TIMESTAMP = longPreferencesKey("last_scan_timestamp")

        val ACTIVE_THEME_ID = stringPreferencesKey("active_theme_id")
        val CUSTOM_THEMES_JSON = stringPreferencesKey("custom_themes_json")

        val LAST_SONG_ID = stringPreferencesKey("last_song_id")
        val LAST_POSITION_MS = longPreferencesKey("last_position_ms")
        val SHUFFLE_ENABLED = booleanPreferencesKey("shuffle_enabled")
        val SHUFFLE_MODE = intPreferencesKey("shuffle_mode")
        val REPEAT_MODE = intPreferencesKey("repeat_mode")
        val FAVORITE_SONG_IDS = stringSetPreferencesKey("favorite_song_ids")
        val FAVORITES_ONLY_MODE = booleanPreferencesKey("favorites_only_mode")

        val ACTIVE_BROWSE_COLLECTION_ID = stringPreferencesKey("active_browse_collection_id")
        val ACTIVE_PLAYBACK_COLLECTION_ID = stringPreferencesKey("active_playback_collection_id")
        val ECHO_TRACKING_ENABLED = booleanPreferencesKey("echo_tracking_enabled")
        val ECHO_SHOW_SMART_COLLECTIONS = booleanPreferencesKey("echo_show_smart_collections")
        val ECHO_HINT_DISMISSED = booleanPreferencesKey("echo_hint_dismissed")
        val COLLECTIONS_HINT_DISMISSED = booleanPreferencesKey("collections_hint_dismissed")

        val AUDIUS_ENABLED = booleanPreferencesKey("audius_enabled")
        val SUBSONIC_ENABLED = booleanPreferencesKey("subsonic_enabled")
        val SUBSONIC_DISPLAY_NAME = stringPreferencesKey("subsonic_display_name")
        val AUDIO_QUALITY = intPreferencesKey("audio_quality")
        val WIFI_ONLY_STREAMING = booleanPreferencesKey("wifi_only_streaming")
        val SHOW_DISCOVERY_SUGGESTIONS = booleanPreferencesKey("show_discovery_suggestions")
        val RADIO_ENABLED = booleanPreferencesKey("radio_enabled")
    }

    val sourcePrefs: Flow<StoredSourcePrefs> = context.morphDataStore.data.map { prefs ->
        StoredSourcePrefs(
            folderUri = prefs[Keys.FOLDER_URI],
            folderDisplayName = prefs[Keys.FOLDER_NAME],
            includeSubfolders = prefs[Keys.INCLUDE_SUBFOLDERS] ?: true,
            lastScanTimestamp = prefs[Keys.LAST_SCAN_TIMESTAMP] ?: 0L
        )
    }

    val playbackPrefs: Flow<StoredPlaybackPrefs> = context.morphDataStore.data.map { prefs ->
        val repeatOrdinal = prefs[Keys.REPEAT_MODE] ?: RepeatMode.OFF.ordinal
        val shuffleOrdinal = prefs[Keys.SHUFFLE_MODE]
        val shuffleMode = if (shuffleOrdinal != null) {
            ShuffleMode.entries.getOrElse(shuffleOrdinal) { ShuffleMode.OFF }
        } else if (prefs[Keys.SHUFFLE_ENABLED] == true) {
            ShuffleMode.SHUFFLE
        } else {
            ShuffleMode.OFF
        }
        StoredPlaybackPrefs(
            lastPlayedSongId = prefs[Keys.LAST_SONG_ID],
            lastPositionMs = prefs[Keys.LAST_POSITION_MS] ?: 0L,
            shuffleMode = shuffleMode,
            repeatMode = RepeatMode.entries.getOrElse(repeatOrdinal) { RepeatMode.OFF },
            favoritesOnlyMode = prefs[Keys.FAVORITES_ONLY_MODE] ?: false,
            activePlaybackCollectionId = prefs[Keys.ACTIVE_PLAYBACK_COLLECTION_ID],
            activeBrowseCollectionId = prefs[Keys.ACTIVE_BROWSE_COLLECTION_ID]
        )
    }

    val echoPrefs: Flow<StoredEchoPrefs> = context.morphDataStore.data.map { prefs ->
        StoredEchoPrefs(
            trackingEnabled = prefs[Keys.ECHO_TRACKING_ENABLED] ?: true,
            showSmartCollections = prefs[Keys.ECHO_SHOW_SMART_COLLECTIONS] ?: false,
            echoHintDismissed = prefs[Keys.ECHO_HINT_DISMISSED] ?: false,
            collectionsHintDismissed = prefs[Keys.COLLECTIONS_HINT_DISMISSED] ?: false
        )
    }

    val streamingPrefs: Flow<StreamingPreferences> = context.morphDataStore.data.map { prefs ->
        val qualityOrdinal = prefs[Keys.AUDIO_QUALITY] ?: AudioQuality.HIGH.ordinal
        StreamingPreferences(
            audiusEnabled = prefs[Keys.AUDIUS_ENABLED] ?: true,
            subsonicEnabled = prefs[Keys.SUBSONIC_ENABLED] ?: false,
            subsonicDisplayName = prefs[Keys.SUBSONIC_DISPLAY_NAME].orEmpty().ifBlank { "Personal server" },
            audioQuality = AudioQuality.entries.getOrElse(qualityOrdinal) { AudioQuality.HIGH },
            wifiOnlyStreaming = prefs[Keys.WIFI_ONLY_STREAMING] ?: false,
            showDiscoverySuggestions = prefs[Keys.SHOW_DISCOVERY_SUGGESTIONS] ?: true,
            radioEnabled = prefs[Keys.RADIO_ENABLED] ?: false
        )
    }

    val favoriteSongIds: Flow<Set<String>> = context.morphDataStore.data.map { prefs ->
        prefs[Keys.FAVORITE_SONG_IDS] ?: emptySet()
    }

    val favoritesOnlyMode: Flow<Boolean> = context.morphDataStore.data.map { prefs ->
        prefs[Keys.FAVORITES_ONLY_MODE] ?: false
    }

    val activeThemeId: Flow<String?> = context.morphDataStore.data.map { it[Keys.ACTIVE_THEME_ID] }

    val customThemesJson: Flow<String?> = context.morphDataStore.data.map { it[Keys.CUSTOM_THEMES_JSON] }

    suspend fun saveFolder(uri: String, displayName: String) {
        context.morphDataStore.edit { prefs ->
            prefs[Keys.FOLDER_URI] = uri
            prefs[Keys.FOLDER_NAME] = displayName
        }
    }

    suspend fun setIncludeSubfolders(include: Boolean) {
        context.morphDataStore.edit { prefs ->
            prefs[Keys.INCLUDE_SUBFOLDERS] = include
        }
    }

    suspend fun setLastScanTimestamp(timestamp: Long) {
        context.morphDataStore.edit { prefs ->
            prefs[Keys.LAST_SCAN_TIMESTAMP] = timestamp
        }
    }

    suspend fun saveActiveThemeId(themeId: String) {
        context.morphDataStore.edit { prefs ->
            prefs[Keys.ACTIVE_THEME_ID] = themeId
        }
    }

    suspend fun saveCustomThemesJson(json: String) {
        context.morphDataStore.edit { prefs ->
            prefs[Keys.CUSTOM_THEMES_JSON] = json
        }
    }

    suspend fun savePlaybackState(
        songId: String?,
        positionMs: Long,
        shuffleMode: ShuffleMode,
        repeatMode: RepeatMode
    ) {
        context.morphDataStore.edit { prefs ->
            if (songId != null) {
                prefs[Keys.LAST_SONG_ID] = songId
                prefs[Keys.LAST_POSITION_MS] = positionMs.coerceAtLeast(0L)
            }
            prefs[Keys.SHUFFLE_ENABLED] = shuffleMode != ShuffleMode.OFF
            prefs[Keys.SHUFFLE_MODE] = shuffleMode.ordinal
            prefs[Keys.REPEAT_MODE] = repeatMode.ordinal
        }
    }

    suspend fun toggleFavoriteSong(songId: String): Boolean {
        var added = false
        context.morphDataStore.edit { prefs ->
            val current = prefs[Keys.FAVORITE_SONG_IDS]?.toMutableSet() ?: mutableSetOf()
            if (current.contains(songId)) {
                current.remove(songId)
                added = false
            } else {
                current.add(songId)
                added = true
            }
            prefs[Keys.FAVORITE_SONG_IDS] = current
        }
        return added
    }

    suspend fun setFavoritesOnlyMode(enabled: Boolean) {
        context.morphDataStore.edit { prefs ->
            prefs[Keys.FAVORITES_ONLY_MODE] = enabled
        }
    }

    suspend fun saveBrowseCollectionId(collectionId: String?) {
        context.morphDataStore.edit { prefs ->
            if (collectionId.isNullOrBlank()) {
                prefs.remove(Keys.ACTIVE_BROWSE_COLLECTION_ID)
            } else {
                prefs[Keys.ACTIVE_BROWSE_COLLECTION_ID] = collectionId
            }
        }
    }

    suspend fun savePlaybackCollectionId(collectionId: String?) {
        context.morphDataStore.edit { prefs ->
            if (collectionId.isNullOrBlank()) {
                prefs.remove(Keys.ACTIVE_PLAYBACK_COLLECTION_ID)
            } else {
                prefs[Keys.ACTIVE_PLAYBACK_COLLECTION_ID] = collectionId
            }
        }
    }

    suspend fun setEchoTrackingEnabled(enabled: Boolean) {
        context.morphDataStore.edit { prefs ->
            prefs[Keys.ECHO_TRACKING_ENABLED] = enabled
        }
    }

    suspend fun setShowSmartCollections(enabled: Boolean) {
        context.morphDataStore.edit { prefs ->
            prefs[Keys.ECHO_SHOW_SMART_COLLECTIONS] = enabled
        }
    }

    suspend fun dismissEchoHint() {
        context.morphDataStore.edit { prefs ->
            prefs[Keys.ECHO_HINT_DISMISSED] = true
        }
    }

    suspend fun dismissCollectionsHint() {
        context.morphDataStore.edit { prefs ->
            prefs[Keys.COLLECTIONS_HINT_DISMISSED] = true
        }
    }

    suspend fun setAudiusEnabled(enabled: Boolean) {
        context.morphDataStore.edit { prefs ->
            prefs[Keys.AUDIUS_ENABLED] = enabled
        }
    }

    suspend fun setSubsonicEnabled(enabled: Boolean, displayName: String? = null) {
        context.morphDataStore.edit { prefs ->
            prefs[Keys.SUBSONIC_ENABLED] = enabled
            if (!displayName.isNullOrBlank()) {
                prefs[Keys.SUBSONIC_DISPLAY_NAME] = displayName.trim()
            }
        }
    }

    suspend fun setAudioQuality(quality: AudioQuality) {
        context.morphDataStore.edit { prefs ->
            prefs[Keys.AUDIO_QUALITY] = quality.ordinal
        }
    }

    suspend fun setWifiOnlyStreaming(enabled: Boolean) {
        context.morphDataStore.edit { prefs ->
            prefs[Keys.WIFI_ONLY_STREAMING] = enabled
        }
    }

    suspend fun setShowDiscoverySuggestions(enabled: Boolean) {
        context.morphDataStore.edit { prefs ->
            prefs[Keys.SHOW_DISCOVERY_SUGGESTIONS] = enabled
        }
    }

    suspend fun setRadioEnabled(enabled: Boolean) {
        context.morphDataStore.edit { prefs ->
            prefs[Keys.RADIO_ENABLED] = enabled
        }
    }
}
