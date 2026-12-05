package com.kdeloach.homelibrary.settings

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class MetadataSettings(
    /** User has turned on online title/cover lookup. */
    val lookupOn: Boolean = false,
    /** TMDB v3 API key or v4 API Read Access Token. */
    val tmdbKey: String = "",
    /** Keep a debug log of lookups to share when reporting bugs. */
    val debugLog: Boolean = false,
) {
    /** Lookups only run when switched on and a key is present. */
    val lookupEnabled: Boolean get() = lookupOn && tmdbKey.isNotBlank()
}

interface SettingsStore {
    val settings: StateFlow<MetadataSettings>
    fun update(transform: (MetadataSettings) -> MetadataSettings)
}

/** Stores settings on the device in SharedPreferences. */
class SharedPrefsSettingsStore(context: Context) : SettingsStore {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private val state = MutableStateFlow(
        MetadataSettings(
            lookupOn = prefs.getBoolean(KEY_LOOKUP_ON, false),
            tmdbKey = prefs.getString(KEY_TMDB_KEY, "").orEmpty(),
            debugLog = prefs.getBoolean(KEY_DEBUG_LOG, false),
        ),
    )
    override val settings: StateFlow<MetadataSettings> = state.asStateFlow()

    override fun update(transform: (MetadataSettings) -> MetadataSettings) {
        val next = transform(state.value)
        state.value = next
        prefs.edit()
            .putBoolean(KEY_LOOKUP_ON, next.lookupOn)
            .putString(KEY_TMDB_KEY, next.tmdbKey)
            .putBoolean(KEY_DEBUG_LOG, next.debugLog)
            .apply()
    }

    private companion object {
        const val KEY_LOOKUP_ON = "lookup_on"
        const val KEY_TMDB_KEY = "tmdb_key"
        const val KEY_DEBUG_LOG = "debug_log"
    }
}
