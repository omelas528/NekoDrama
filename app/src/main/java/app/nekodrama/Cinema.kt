package app.nekodrama

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog
import androidx.datastore.preferences.core.*

val blFirst = booleanPreferencesKey("bl_first")
fun homeKey(category: String) = booleanPreferencesKey("home_$category")
val homeRows = listOf("Across Asia","BL","GL","Your streams","Extensions")
fun explicitTrack(auto: Boolean, selected: Boolean) = !auto && selected

fun Episode.sameSeries(other: Episode): Boolean =
    if (tvmazeId != null && other.tvmazeId != null) tvmazeId == other.tvmazeId
    else year == other.year && normalize(title).isNotBlank() && normalize(title) == normalize(other.title)

fun Episode.follows(previous: Episode) = sameSeries(previous) &&
    (season == previous.season && episode == previous.episode + 1 ||
        season == previous.season + 1 && episode == 1)

fun List<Pack>.episode(item: Title) = find { SIGNED + it.id == item.category }
    ?.entries?.find { it.stream == item.url }

fun sourcesFor(item: Title, packs: List<Pack>, catalog: List<Title>, next: Boolean): List<Title> {
    val from = packs.episode(item) ?: return emptyList()
    val options = catalog.mapNotNull { candidate ->
        val ep = packs.episode(candidate) ?: return@mapNotNull null
        if (if (next) ep.follows(from) else ep.sameSeries(from) && ep.season == from.season &&
            ep.episode == from.episode && candidate.url != item.url) candidate to ep else null
    }
    return options.sortedWith(compareBy({ it.second.season }, { it.first.category != item.category })).map { it.first }
}

// Group only episodes with a matching series identity. Personal URLs stay independent.
fun watching(catalog: List<Title>, active: List<Pack>): List<Title> {
    val seen = mutableListOf<Episode>()
    return catalog.filter { it.position > 0 && !it.hidden && !it.watched && it.category != SAMPLE }
        .sortedByDescending { it.updated }
        .filter { item ->
            val episode = active.episode(item) ?: return@filter true
            if (seen.any { it.sameSeries(episode) }) false else seen.add(episode)
        }
}

@Composable
fun ContinueWatching(catalog: List<Title>, active: List<Pack>, shows: List<Drama>, store: Store,
    play: (Title) -> Unit, details: (Title) -> Unit) {
    val history = watching(catalog, active)
    if (history.isEmpty()) return
    var menu by remember { mutableStateOf<Title?>(null) }
    Heading("Continue watching")
    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(history, key = { it.url }) { item ->
            var focus by remember { mutableStateOf(false) }
            Column(Modifier.width(if (LocalTV.current) 246.dp else 201.dp)) {
                Column(Modifier.onFocusChanged { focus = it.isFocused }.clickable { play(item) }) {
                    val ep = active.episode(item)
                    val show = ep?.let { e -> shows.find { matchesSource(it, emptyList(), e.season, e.episode, e) } }
                    val art = Modifier.fillMaxWidth().aspectRatio(16f/9)
                        .border(3.dp, if (focus) pink else Color.Transparent, RoundedCornerShape(20.dp))
                    if (show == null) FrameArt(item.name.hashCode(), art) else Art(show, true, art)
                    LinearProgressIndicator(progress = { (item.position.toFloat()/item.duration.coerceAtLeast(1)).coerceIn(0f,1f) },
                        modifier = Modifier.fillMaxWidth().height(3.dp), color = pink, trackColor = panel)
                    Text(item.name, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(clock(item.duration - item.position) + " left", Modifier.weight(1f), color = quiet, fontSize = 13.sp)
                    Action("More") { menu = item }
                }
            }
        }
    }
    menu?.let { item ->
        Dialog(onDismissRequest = { menu = null }) {
            Column(Modifier.background(base, RoundedCornerShape(20.dp)).verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Heading(item.name)
                Action("Restart") { menu = null; play(item.copy(position = 0)) }
                Action("View details") { menu = null; details(item) }
                Action("Mark watched") { menu = null; store.save(item.copy(watched = true, position = 0)) }
                Action("Remove from Continue watching") { menu = null; store.save(item.copy(hidden = true)) }
                Text("Change source", color = pink)
                val alternatives = sourcesFor(item, active, catalog, false)
                if (alternatives.isEmpty()) Text("No other matching source enabled.", color = quiet)
                alternatives.forEach { alt ->
                    Action(active.first { alt.category == SIGNED + it.id }.name) {
                        menu = null
                        play(alt.copy(position = item.position))
                    }
                }
                Action("Close") { menu = null }
            }
        }
    }
}

fun preferredSource(items: List<Title>): Title? =
    items.filter { it.position > 0 && !it.watched }.maxByOrNull { it.updated }
        ?: items.firstOrNull { !it.watched } ?: items.firstOrNull()

val reduced = booleanPreferencesKey("reduced_effects")
val LocalReduced = compositionLocalOf { false }
val rowLimit = intPreferencesKey("home_count")
val rowOrder = stringPreferencesKey("home_order")
fun orderedRows(p: Preferences): List<String> {
    val order = (p[rowOrder].orEmpty().split("|") + homeRows).distinct().filter { it in homeRows }
    return order.filter { p[homeKey(it)] != false }.sortedByDescending { p[blFirst] == true && it == "BL" }
}
