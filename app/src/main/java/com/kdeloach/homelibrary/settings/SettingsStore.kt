package com.kdeloach.homelibrary.settings

import android.content.Context
import com.kdeloach.homelibrary.data.Category
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class MetadataSettings(
    /** User has turned on online title/cover lookup. */
    val lookupOn: Boolean = false,
    /** TMDB v3 API key or v4 API Read Access Token. */
    val tmdbKey: String = "",
    /** Keep a debug log of lookups to share when reporting bugs. On by default. */
    val debugLog: Boolean = true,
    /** Library shows a list (table) instead of the shelf of covers. */
    val listView: Boolean = false,
    /** Tag pages list their items as table rows instead of a grid of covers (separate from [listView]). */
    val tagListView: Boolean = false,
    /** Anthropic API key, for identifying items from photos. */
    val anthropicKey: String = "",
    /** Try Open Food Facts when UPCitemdb doesn't know a barcode. */
    val openFoodFacts: Boolean = true,
    /** Try Open Products Facts when UPCitemdb doesn't know a barcode. */
    val openProductsFacts: Boolean = true,
    /** RAWG API key, for looking up video games. */
    val rawgKey: String = "",
    /** The highest BIN-NNN number given to a new bin, so numbers aren't reused after a bin is deleted. */
    val lastBinNumber: Int = 0,
    /** Which extra columns the Bins tab shows ("created", "updated", "items"). */
    val binColumns: Set<String> = setOf("updated"),
    /** The columns other tables show, as "table:column" entries (`ui.TableColumns`). */
    val tableColumns: Set<String> = emptySet(),
) {
    /** Movie lookups only run when switched on and a TMDB key is present. */
    val lookupEnabled: Boolean get() = lookupOn && tmdbKey.isNotBlank()

    /** Movies need a TMDB key and games a RAWG key; books, music and others only the switch. */
    fun lookupEnabledFor(category: Category): Boolean = when (category) {
        Category.Movie -> lookupEnabled
        Category.Game -> lookupOn && rawgKey.isNotBlank()
        else -> lookupOn
    }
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
            debugLog = prefs.getBoolean(KEY_DEBUG_LOG, true),
            listView = prefs.getBoolean(KEY_LIST_VIEW, false),
            tagListView = prefs.getBoolean(KEY_TAG_LIST_VIEW, false),
            anthropicKey = prefs.getString(KEY_ANTHROPIC_KEY, "").orEmpty(),
            openFoodFacts = prefs.getBoolean(KEY_OPEN_FOOD_FACTS, true),
            openProductsFacts = prefs.getBoolean(KEY_OPEN_PRODUCTS_FACTS, true),
            rawgKey = prefs.getString(KEY_RAWG_KEY, "").orEmpty(),
            lastBinNumber = prefs.getInt(KEY_LAST_BIN_NUMBER, 0),
            binColumns = prefs.getStringSet(KEY_BIN_COLUMNS, null)?.toSet() ?: setOf("updated"),
            tableColumns = prefs.getStringSet(KEY_TABLE_COLUMNS, null)?.toSet() ?: emptySet(),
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
            .putBoolean(KEY_LIST_VIEW, next.listView)
            .putBoolean(KEY_TAG_LIST_VIEW, next.tagListView)
            .putString(KEY_ANTHROPIC_KEY, next.anthropicKey)
            .putBoolean(KEY_OPEN_FOOD_FACTS, next.openFoodFacts)
            .putBoolean(KEY_OPEN_PRODUCTS_FACTS, next.openProductsFacts)
            .putString(KEY_RAWG_KEY, next.rawgKey)
            .putInt(KEY_LAST_BIN_NUMBER, next.lastBinNumber)
            .putStringSet(KEY_BIN_COLUMNS, next.binColumns)
            .putStringSet(KEY_TABLE_COLUMNS, next.tableColumns)
            .apply()
    }

    private companion object {
        const val KEY_LOOKUP_ON = "lookup_on"
        const val KEY_TMDB_KEY = "tmdb_key"
        const val KEY_DEBUG_LOG = "debug_log"
        const val KEY_LIST_VIEW = "list_view"
        const val KEY_TAG_LIST_VIEW = "tag_list_view"
        const val KEY_ANTHROPIC_KEY = "anthropic_key"
        const val KEY_OPEN_FOOD_FACTS = "open_food_facts"
        const val KEY_OPEN_PRODUCTS_FACTS = "open_products_facts"
        const val KEY_RAWG_KEY = "rawg_key"
        const val KEY_LAST_BIN_NUMBER = "last_bin_number"
        const val KEY_BIN_COLUMNS = "bin_columns"
        const val KEY_TABLE_COLUMNS = "table_columns"
    }
}
