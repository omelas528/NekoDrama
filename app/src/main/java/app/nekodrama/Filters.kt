package app.nekodrama

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.*
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.*

val filterKey = stringPreferencesKey("discovery")
fun validDate(value: String) = value.matches(Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}")) &&
    runCatching { SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }.parse(value) }.isSuccess

val sorts = listOf("Featured", "Newest", "Rating", "Title", "Episodes")
data class Filters(val regions: Set<String> = emptySet(), val types: Set<String> = emptySet(),
    val tags: Set<String> = emptySet(), val status: String = "", val from: String = "", val until: String = "",
    val rating: String = "", val min: String = "", val max: String = "", val playable: Boolean = false,
    val sort: String = sorts.first()) {
    private fun bound(s: String, end: Boolean) = if (s.length == 4) s + if (end) "-12-31" else "-01-01" else s
    val start = bound(from, false)
    val finish = bound(until, true)
    val valid get() = (start.isEmpty() || validDate(start)) && (finish.isEmpty() || validDate(finish)) &&
        (finish.isEmpty() || start <= finish) && (rating.isEmpty() || (rating.toDoubleOrNull() ?: -1.0) in 0.0..10.0) &&
        listOf(min,max).all { it.isEmpty() || (it.toIntOrNull() ?: -1) >= 0 } &&
        (min.toIntOrNull() ?: 0) <= (max.toIntOrNull() ?: Int.MAX_VALUE)
    fun encode() = JSONObject().put("regions", org.json.JSONArray(regions.toList())).put("types", org.json.JSONArray(types.toList())).put("tags", org.json.JSONArray(tags.toList()))
        .put("status", status).put("from", from).put("until", until).put("rating",rating)
        .put("min",min).put("max",max).put("playable",playable).put("sort",sort).toString()

    fun select(shows: List<Drama>, entries: List<Episode>): List<Drama> {
        val found = shows.filter { d ->
            val count = d.count
            (regions.isEmpty() || d.country in regions) &&
            (types.isEmpty() || d.category in types || d.data.string("type") in types) &&
            (tags.isEmpty() || d.tags.any { it in tags }) &&
            (status.isBlank() || d.data.string("status") == status) &&
            (start.isEmpty() && finish.isEmpty() || d.premiered.isNotBlank() && d.premiered >= start &&
                (finish.isEmpty() || d.premiered <= finish)) &&
            (rating.isEmpty() || (d.score ?: -1.0) >= rating.toDouble()) &&
            (min.isEmpty() && max.isEmpty() || count != null && count in
                (min.toIntOrNull() ?: 0)..(max.toIntOrNull() ?: Int.MAX_VALUE)) &&
            (!playable || entries.any { matchesSource(d, emptyList(), it.season, it.episode, it) })
        }
        return when (sort) {
            "Newest" -> found.sortedByDescending { it.premiered }
            "Rating" -> found.sortedByDescending { it.score }
            "Title" -> found.sortedBy { it.title.lowercase() }
            "Episodes" -> found.sortedByDescending { it.count }
            else -> found
        }
    }
}

val Drama.count get() = data.string("episodeCount").toIntOrNull()
val Drama.score get() = data.optJSONObject("rating")?.string("average")?.toDoubleOrNull()
fun decodeFilters(raw: String?) = runCatching {
    val o = JSONObject(requireNotNull(raw))
    fun values(key: String) = o.getJSONArray(key).strings().toSet()
    Filters(values("regions"),values("types"),values("tags"),o.string("status"),o.string("from"),o.string("until"),
        o.string("rating"),o.string("min"),o.string("max"),o.optBoolean("playable"),o.string("sort")).also { require(it.valid) }
}.getOrDefault(Filters())

@Composable
private fun Chips(labels: List<String>, selected: Set<String>, update: (Set<String>) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(5.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        labels.distinct().forEach { value ->
            Action(countries[value] ?: value, value in selected) {
                update(if (value in selected) selected - value else selected + value)
            }
        }
    }
}

@Composable
fun Discover(seeds: List<Drama>, active: List<Pack>, raw: String?, store: Store, choose: (Drama) -> Unit) {
    val applied = remember(raw) { decodeFilters(raw) }
    var f by remember(raw) { mutableStateOf(applied) }
    var advanced by remember { mutableStateOf(false) }
    var live by remember { mutableStateOf<List<Drama>>(emptyList()) }
    var status by remember { mutableStateOf("") }
    var job by remember { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()
    val pool = (seeds + live).distinctBy { it.id }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Action("All regions", f.regions.isEmpty()) { f = f.copy(regions = emptySet()); if (f.valid) store.filter(f) }
        Action(if (advanced) "Close filters" else "Filters & sort", advanced || applied != Filters()) { advanced = !advanced }
    }
    Chips(countries.keys.toList(), f.regions) { f = f.copy(regions = it); if (f.valid) store.filter(f) }
    if (advanced) {
        Heading("Content type")
        Chips(listOf("BL","GL") + pool.map { it.data.string("type") }.filter { it.isNotBlank() } + f.types, f.types) { f = f.copy(types = it) }
        Heading("Genres")
        Chips(pool.flatMap { it.tags }.distinct().sorted() + f.tags, f.tags) { f = f.copy(tags = it) }
        Heading("Airing status")
        Chips(listOf("Running","Ended","In Development","To Be Determined") + pool.map { it.data.string("status") }.filter { it.isNotEmpty() },
            setOf(f.status)) { f = f.copy(status = it.lastOrNull().orEmpty()) }
        @Composable fun Field(label: String, value: String, update: (String) -> Unit) {
            OutlinedTextField(value, { update(it.take(10)) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(label) })
        }
        Field("From · YYYY or YYYY-MM-DD", f.from) { f = f.copy(from = it) }
        Field("Through · YYYY or YYYY-MM-DD", f.until) { f = f.copy(until = it) }
        Field("Minimum rating · 0–10", f.rating) { f = f.copy(rating = it) }
        Field("Minimum episodes", f.min) { f = f.copy(min = it) }
        Field("Maximum episodes", f.max) { f = f.copy(max = it) }
        Action("Playable only", f.playable) { f = f.copy(playable = !f.playable) }
        Heading("Sort by")
        Chips(sorts, setOf(f.sort)) { f = f.copy(sort = it.lastOrNull() ?: sorts.first()) }
        if (f.valid) Action("Apply & save", true) { store.filter(f); advanced = false }
        else Text("Check the date, rating and episode ranges.", color = pink)
        Text("Unknown values are excluded when required by a filter.", color = quiet)
    }
    if (f != Filters()) Action("Reset filters") { f = Filters(); store.filter(f) }
    val selection = applied.select(pool, active.flatMap { it.entries })
    if (selection.isEmpty()) Text("No matching shows. Reset filters or enable a matching provider.")
    PosterRow("Discover  ·  ${selection.size}", selection, choose)
    if (job?.isActive == true) Action("Cancel schedule") { job?.cancel(); job = null; status = "" }
    else Action("Add today’s TVmaze schedules") {
        status = "Loading broadcast listings…"
        val regions = applied.regions.ifEmpty { countries.keys }
        job = scope.launch {
            var failures = 0
            val day = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            val shows = regions.flatMap { code ->
                try { withContext(Dispatchers.IO) { Maze.schedule(code, day) } }
                catch (e: CancellationException) { throw e }
                catch (_: Exception) { failures++; emptyList() }
            }
            live = shows.distinctBy { it.id }
            status = "$day · ${live.size} scheduled shows · $failures regions unavailable"
            job = null
        }
    }
    if (status.isNotEmpty()) Text(status, color = quiet)
    Credit()
}
