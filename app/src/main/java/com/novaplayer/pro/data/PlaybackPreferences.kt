package com.novaplayer.pro.data

import android.content.Context
import com.novaplayer.pro.model.AppThemeMode
import com.novaplayer.pro.model.DecoderMode
import com.novaplayer.pro.model.LayoutStyle
import com.novaplayer.pro.model.SortField
import com.novaplayer.pro.model.ViewMode

class PlaybackPreferences(context: Context) {
    private val prefs = context.getSharedPreferences("novaplayer_v2_prefs", Context.MODE_PRIVATE)

    fun savePosition(uriString: String, positionMs: Long, durationMs: Long) {
        val posToSave = if (durationMs > 0 && positionMs >= durationMs - 2000L) 0L else positionMs
        val playedSet = getPlayedUris().toMutableSet().apply { add(uriString) }
        prefs.edit()
            .putLong("pos_$uriString", posToSave)
            .putLong("played_at_$uriString", System.currentTimeMillis())
            .putStringSet("played_uris", playedSet)
            .putString("last_uri", uriString)
            .apply()
    }

    fun getPosition(uriString: String): Long = prefs.getLong("pos_$uriString", 0L)
    fun getLastPlayedTime(uriString: String): Long = prefs.getLong("played_at_$uriString", 0L)
    fun getPlayedUris(): Set<String> = prefs.getStringSet("played_uris", emptySet()) ?: emptySet()
    fun isPlayed(uriString: String): Boolean = getPlayedUris().contains(uriString)

    fun saveLastVideoTitle(title: String) {
        prefs.edit().putString("last_title", title).apply()
    }

    fun getLastVideoUri(): String? = prefs.getString("last_uri", null)
    fun getLastVideoTitle(): String? = prefs.getString("last_title", null)

    var decoderMode: DecoderMode
        get() = DecoderMode.entries.find { it.name == prefs.getString("decoder_mode", "HW_PLUS") }
            ?: DecoderMode.HW_PLUS
        set(value) = prefs.edit().putString("decoder_mode", value.name).apply()

    var playbackSpeed: Float
        get() = prefs.getFloat("playback_speed", 1.0f)
        set(value) = prefs.edit().putFloat("playback_speed", value).apply()

    var layoutStyle: LayoutStyle
        get() = LayoutStyle.entries.find { it.name == prefs.getString("layout_style", "GRID") }
            ?: LayoutStyle.GRID
        set(value) = prefs.edit().putString("layout_style", value.name).apply()

    var viewMode: ViewMode
        get() = ViewMode.entries.find { it.name == prefs.getString("view_mode", "ALL_FOLDERS") }
            ?: ViewMode.ALL_FOLDERS
        set(value) = prefs.edit().putString("view_mode", value.name).apply()

    var sortField: SortField
        get() = SortField.entries.find { it.name == prefs.getString("sort_field", "DATE") }
            ?: SortField.DATE
        set(value) = prefs.edit().putString("sort_field", value.name).apply()

    var sortDescending: Boolean
        get() = prefs.getBoolean("sort_desc", true)
        set(value) = prefs.edit().putBoolean("sort_desc", value).apply()

    var themeMode: AppThemeMode
        get() = AppThemeMode.entries.find { it.key == prefs.getString("theme_mode", "dark") }
            ?: AppThemeMode.DARK
        set(value) = prefs.edit().putString("theme_mode", value.key).apply()

    var accentColor: Int
        get() = prefs.getInt("accent_color", 0xFF2196F3.toInt())
        set(value) = prefs.edit().putInt("accent_color", value).apply()

    var volumeBoostEnabled: Boolean
        get() = prefs.getBoolean("volume_boost_enabled", true)
        set(value) = prefs.edit().putBoolean("volume_boost_enabled", value).apply()

    var pauseOnHeadsetDisconnect: Boolean
        get() = prefs.getBoolean("pause_headset", true)
        set(value) = prefs.edit().putBoolean("pause_headset", value).apply()

    var backgroundPlayEnabled: Boolean
        get() = prefs.getBoolean("bg_play", false)
        set(value) = prefs.edit().putBoolean("bg_play", value).apply()

    var subtitleTextSizeSp: Float
        get() = prefs.getFloat("subtitle_size", 18f)
        set(value) = prefs.edit().putFloat("subtitle_size", value).apply()

    var privatePin: String
        get() = prefs.getString("private_pin", "") ?: ""
        set(value) = prefs.edit().putString("private_pin", value).apply()

    fun getPrivateUris(): MutableSet<String> =
        (prefs.getStringSet("private_uris", emptySet()) ?: emptySet()).toMutableSet()

    fun togglePrivateUri(uriString: String): Boolean {
        val set = getPrivateUris()
        val added = if (set.contains(uriString)) {
            set.remove(uriString); false
        } else {
            set.add(uriString); true
        }
        prefs.edit().putStringSet("private_uris", set).apply()
        return added
    }

    fun getPlaylistNames(): MutableSet<String> =
        (prefs.getStringSet("playlist_names", emptySet()) ?: emptySet()).toMutableSet()

    fun createPlaylist(name: String) {
        val set = getPlaylistNames().apply { add(name) }
        prefs.edit().putStringSet("playlist_names", set).apply()
    }

    fun addToPlaylist(name: String, uriString: String) {
        createPlaylist(name)
        val items = (prefs.getStringSet("pl_$name", emptySet()) ?: emptySet()).toMutableSet()
        items.add(uriString)
        prefs.edit().putStringSet("pl_$name", items).apply()
    }

    fun getPlaylistUris(name: String): Set<String> =
        prefs.getStringSet("pl_$name", emptySet()) ?: emptySet()

    fun clearHistory() {
        val editor = prefs.edit()
        prefs.all.keys.filter { it.startsWith("pos_") || it.startsWith("played_at_") }
            .forEach { editor.remove(it) }
        editor.remove("played_uris").remove("last_uri").remove("last_title").apply()
    }

    fun resetAll() {
        prefs.edit().clear().apply()
    }
}
