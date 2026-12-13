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
fun Settings(prefs: Preferences, tv: Boolean, store: Store, section: String, draft: Draft) {
    var prompt by remember { mutableStateOf(false) }
    @Composable fun Cycle(label: String, key: Preferences.Key<Int>, options: List<String>) {
        var expanded by remember { mutableStateOf(false) }
        Box {
            Action("$label · ${options[choice(prefs[key], options.size)]}  ▾") { expanded = true }
            DropdownMenu(expanded, { expanded = false }) {
                options.forEachIndexed { index, value ->
                    DropdownMenuItem(text = { Text(value) }, onClick = {
                        draft.change(prefs, key, index)
                        expanded = false
                    })
                }
            }
        }
    }
    if (section == "Appearance") Group("Appearance") {
        PalettePicker("Palette", themeNames, themeKey, prefs, draft)
        PalettePicker("Accent", accents, accentKey, prefs, draft)
        Option("Reduced effects", prefs[reduced] ?: tv) { draft.change(prefs, reduced, it) }
        MaterialTheme(colorScheme = appearance(prefs)) {
            Column(Modifier.fillMaxWidth().background(base).padding(12.dp)) {
                Text("Home    Search    Library    Profile", color = ink)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FrameArt(2, Modifier.size(60.dp,90.dp).border(3.dp, pink))
                    FrameArt(3, Modifier.size(60.dp,90.dp))
                    Column { Text("Spotlight",color=quiet); Action("Preview",true) {} }
                }
            }
        }
    }
    if (section == "Home") Group("Home") {
        CustomShelves(prefs, draft)
        Cycle("Poster size", posterSize, listOf("Standard","Small","Large"))
        Option("Rotate hero every 10 seconds", prefs[rotate] == true) { draft.change(prefs, rotate, it) }
        Text("Rotation pauses on focus and is disabled with reduced effects.", color = quiet)
        Text("Maximum titles per shelf · ${prefs[rowLimit] ?: 20}")
        Slider((prefs[rowLimit] ?: 20).toFloat(), { draft.change(prefs, rowLimit, it.toInt()) }, valueRange = 4f..60f)
        val order = orderedRows(prefs)
        order.drop(1).forEach { name ->
            Action("Move $name up") {
                val moved = order.toMutableList()
                java.util.Collections.swap(moved, moved.indexOf(name), moved.indexOf(name)-1)
                draft.change(prefs, rowOrder, moved.joinToString("|"))
            }
        }
        Option("Prioritise BL", prefs[blFirst] == true) { draft.change(prefs, blFirst, it) }
        (listOf("Spotlight", "Continue watching") + homeRows).forEach { label ->
            Option(label, prefs[homeKey(label)] != false) { draft.change(prefs, homeKey(label), it) }
        }
    }
    if (section == "Playback") Group("Playback") {
        Option("Automatic source selection", prefs[autoSource]==true) { draft.change(prefs, autoSource,it) }
        Text(if (prefs[autoSource]==true) "Resume the most recent matching source, then prefer unwatched entries." else "Manual · choose a provider on each episode.",color=quiet)
        Cycle("Buffer", bufferMode, bufferNames)
        Option("Resume playback", prefs[autoResume] ?: true) { draft.change(prefs, autoResume, it) }
        if (!tv) Option("Landscape on phones", prefs[autoLandscape] ?: true) { draft.change(prefs, autoLandscape, it) }
        val seek = interval(prefs[seekSeconds])
        Action("Seek interval   ·   $seek seconds", true) {
            draft.change(prefs, seekSeconds, seekOptions[(seekOptions.indexOf(seek) + 1) % seekOptions.size])
        }
    }
    if (section == "Subtitles") Group("Subtitles") {
        SubtitlePreview(prefs)
        Option("Prefer English captions", prefs[captions] ?: true) { draft.change(prefs, captions, it) }
        Cycle("Font", fontChoice, if (prefs[fontFile] == null) fontNames else fontNames + "Imported")
        FontImport(prefs, draft)
        Cycle("Edge colour", edgeColor, listOf("Black", "White"))
        Option("Shadow instead of outline", prefs[shadow] == true) { draft.change(prefs, shadow, it) }
        Text("Background opacity · ${prefs[shadeAlpha] ?: 70}%")
        Slider((prefs[shadeAlpha] ?: 70).toFloat(), { draft.change(prefs, shadeAlpha, it.toInt()) }, valueRange = 0f..100f)
        Text("Vertical offset · ${prefs[verticalShift] ?: 0}%")
        Slider((prefs[verticalShift] ?: 0).toFloat(), { draft.change(prefs, verticalShift, it.toInt()) }, valueRange = -6f..20f)
        Cycle("Colour", captionColor, captionColors)
        Cycle("Position", captionPosition, captionPositions)
        Option("Outline", prefs[captionOutline] ?: true) { draft.change(prefs, captionOutline, it) }
        Option("Dark background", prefs[captionBox] ?: true) { draft.change(prefs, captionBox, it) }
        val size = captionScale(prefs[textScale])
        Action("Text size   ·   $size%", true) {
            draft.change(prefs, textScale, captionSizes[(captionSizes.indexOf(size) + 1) % captionSizes.size])
        }
    }
    if (section in sectionKeys) {
        if (draft.pending != null) {
            Action("Save changes", true) { draft.pending?.let { store.saveSection(section, it) }; draft.discard() }
            Action("Discard changes") { draft.discard() }
        }
        Action("Reset to defaults") { draft.reset(prefs, section) }
    }
    if (section == "Storage") Group("Storage") {
        Option("Unmetered downloads only",prefs[onlyUnmetered]==1) { store.number(onlyUnmetered,if(it) 1 else 0) }
        Action("Clear progress", true) { prompt = true }
    }
    when (section) {
        "Diagnostics" -> Diagnostics(store)
        "Device transfer" -> Exchange(store,prefs)
        "VPN & streaming" -> Group(section) { RoutingOptions(prefs,store) }
        "Integrations","Tracking" -> Integrations(section,store)
        "About" -> {
            Heading("NekoDrama  ·  0.7.0  ·  ${BuildConfig.FLAVOR}")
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

@Composable
fun CustomShelves(p: Preferences, draft: Draft) {
    var name by remember { mutableStateOf("") }
    var saved by remember { mutableStateOf(false) }
    val rows = remember(p) { shelves(p) }
    fun update(items: List<CustomShelf>) = draft.change(p, customRows, encodeShelves(items))
    Heading("Custom shelves")
    Text("Apply filters in Search first. New shelves copy those genres, regions, dates and sorting.", color = quiet)
    OutlinedTextField(name, { name = it.take(36) }, singleLine = true, label = { Text("Shelf name") })
    Option("Use watchlist instead of curated catalogue",saved) { saved = it }
    if (name.isNotBlank() && rows.size < 8) Action("Create shelf") {
        update(rows + CustomShelf(name.trim(), decodeFilters(p[filterKey]), saved))
        name = ""
    }
    rows.forEachIndexed { i, row ->
        Heading(row.title)
        if (name.isNotBlank()) Action("Rename to ${name.trim()}") {
            update(rows.toMutableList().apply { this[i] = row.copy(title = name.trim()) })
            name = ""
        }
        if (i > 0) Action("Move up") { update(rows.toMutableList().apply { java.util.Collections.swap(this,i,i-1) }) }
        Action("Remove shelf") { update(rows.filterIndexed { index,_ -> index != i }) }
    }
}
