package app.nekodrama

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.Preferences

@Composable
private fun Group(title: String, content: @Composable ColumnScope.() -> Unit) {
    Heading(title)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(panel).padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp), content = content)
}

@Composable
fun Option(label: String, value: Boolean, change: (Boolean) -> Unit) {
    var focus by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
        .background(if (focus) base else Color.Transparent)
        .border(2.dp, if (focus) pink else Color.Transparent, RoundedCornerShape(14.dp))
        .onFocusChanged { focus = it.isFocused }.toggleable(value, role = Role.Switch, onValueChange = change)
        .heightIn(min = 56.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(value, onCheckedChange = null)
    }
}

@Composable
fun Settings(prefs: Preferences, tv: Boolean, store: Store, section: String) {
    var prompt by remember { mutableStateOf(false) }
    @Composable fun Cycle(label: String, key: Preferences.Key<Int>, options: List<String>) {
        val index = choice(prefs[key], options.size)
        Action("$label   ·   ${options[index]}", true) { store.number(key, (index + 1) % options.size) }
    }
    if (section == "Appearance") Group("Appearance") {
        PalettePicker("Palette", themeNames, themeKey, prefs, store)
        PalettePicker("Accent", accents, accentKey, prefs, store)
    }
    if (section == "Home") Group("Home") {
        Option("Prioritise BL", prefs[blFirst] == true) { store.toggle(blFirst, it) }
        (listOf("Spotlight", "Continue watching") + homeRows).forEach { label ->
            Option(label, prefs[homeKey(label)] != false) { store.toggle(homeKey(label), it) }
        }
    }
    if (section == "Playback") Group("Playback") {
        Option("Automatic source selection", prefs[autoSource]==true) { store.toggle(autoSource,it) }
        Text(if (prefs[autoSource]==true) "Resume the most recent matching source, then prefer unwatched entries." else "Manual · choose a provider on each episode.",color=quiet)
        Cycle("Buffer", bufferMode, bufferNames)
        Option("Resume playback", prefs[autoResume] ?: true) { store.toggle(autoResume, it) }
        if (!tv) Option("Landscape on phones", prefs[autoLandscape] ?: true) { store.toggle(autoLandscape, it) }
        val seek = interval(prefs[seekSeconds])
        Action("Seek interval   ·   $seek seconds", true) {
            store.number(seekSeconds, seekOptions[(seekOptions.indexOf(seek) + 1) % seekOptions.size])
        }
    }
    if (section == "Subtitles") Group("Subtitles") {
        SubtitlePreview(prefs)
        Cycle("Colour", captionColor, captionColors)
        Cycle("Position", captionPosition, captionPositions)
        Option("Outline", prefs[captionOutline] ?: true) { store.toggle(captionOutline, it) }
        Option("Prefer English captions", prefs[captions] ?: true) { store.toggle(captions, it) }
        Option("Dark background", prefs[captionBox] ?: true) { store.toggle(captionBox, it) }
        val size = captionScale(prefs[textScale])
        Action("Text size   ·   $size%", true) {
            store.number(textScale, captionSizes[(captionSizes.indexOf(size) + 1) % captionSizes.size])
        }
    }
    if (section == "Storage") Group("Storage") {
        Option("Unmetered downloads only",prefs[onlyUnmetered]==1) { store.number(onlyUnmetered,if(it) 1 else 0) }
        Action("Clear progress", true) { prompt = true }
    }
    when (section) {
        "Diagnostics" -> Diagnostics(store)
        "VPN & streaming" -> Group(section) { RoutingOptions(prefs,store) }
        "Integrations","Tracking" -> Integrations(section,store)
        "About" -> {
            Heading("NekoDrama  ·  0.6.0  ·  ${BuildConfig.FLAVOR}")
            Credit()
            Text("This product uses the TMDB API but is not endorsed or certified by TMDB.")
            Text("Catppuccin · MIT license")
        }
    }
    if (prompt) AlertDialog(onDismissRequest = { prompt = false }, containerColor = panel,
        title = { Text("Clear viewing progress?") },
        text = { Text("All resume points will be removed. Your saved titles will stay in the library.") },
        confirmButton = { Action("Clear", true) { store.clear(); prompt = false } },
        dismissButton = { Action("Cancel") { prompt = false } })
}
