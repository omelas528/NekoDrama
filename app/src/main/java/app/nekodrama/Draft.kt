package app.nekodrama

import androidx.compose.runtime.*
import androidx.datastore.preferences.core.*

val fontChoice = intPreferencesKey("caption_font")
val shadeAlpha = intPreferencesKey("caption_opacity")
val shadow = booleanPreferencesKey("caption_shadow")
val verticalShift = intPreferencesKey("caption_offset")
val profileName = stringPreferencesKey("profile_name")
val posterSize = intPreferencesKey("poster_size")
val rotate = booleanPreferencesKey("hero_rotation")
val sectionKeys by lazy {
    mapOf("Appearance" to listOf(themeKey, accentKey, reduced),
    "Home" to listOf(customRows, blFirst, rowOrder, rowLimit, posterSize, rotate) +
        (homeRows + listOf("Spotlight", "Continue watching")).map(::homeKey),
    "Subtitles" to listOf(fontChoice, fontFile, edgeColor, shadeAlpha, shadow, verticalShift, captionColor, captionOutline,
        captions, captionBox, captionPosition, textScale),
    "Playback" to listOf(autoSource, bufferMode, autoResume, autoLandscape, seekSeconds)
)

}
class Draft {
    var pending by mutableStateOf<Preferences?>(null)
        private set
    fun <T> change(base: Preferences, key: Preferences.Key<T>, value: T) {
        pending = (pending ?: base).toMutablePreferences().apply { this[key] = value }
    }
    fun reset(base: Preferences, section: String) {
        pending = base.toMutablePreferences().apply { sectionKeys.getValue(section).forEach { remove(it) } }
    }
    fun discard() { pending = null }
}

fun mergeSection(target: MutablePreferences, source: Preferences, section: String) {
    for (key in sectionKeys.getValue(section)) {
        @Suppress("UNCHECKED_CAST")
        val entry = key as Preferences.Key<Any>
        val value = source[entry]
        if (value == null) target.remove(entry) else target[entry] = value
    }
}

val LocalPoster = compositionLocalOf { 0 }

val customRows = stringPreferencesKey("home_custom_rows")
data class CustomShelf(val title: String, val filters: Filters, val saved: Boolean)

fun shelves(p: Preferences): List<CustomShelf> = runCatching {
    org.json.JSONArray(p[customRows] ?: "[]").objects().take(8).map {
        CustomShelf(it.getString("title").take(36), decodeFilters(it.getString("filter")), it.getBoolean("saved"))
    }
}.getOrDefault(emptyList())

fun encodeShelves(rows: List<CustomShelf>): String = org.json.JSONArray(rows.map {
    org.json.JSONObject().put("title",it.title).put("filter",it.filters.encode()).put("saved",it.saved)
}).toString()
