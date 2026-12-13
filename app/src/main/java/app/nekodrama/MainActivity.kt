package app.nekodrama

import android.os.Bundle
import androidx.compose.ui.res.painterResource
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import org.json.JSONArray
import org.json.JSONObject
import androidx.compose.ui.platform.LocalContext
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.datastore.preferences.core.emptyPreferences
import androidx.lifecycle.compose.collectAsStateWithLifecycle

class MainActivity : ComponentActivity() {
    private val store by viewModels<Store>()
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        enableEdgeToEdge()
        setContent {
            val loaded by store.options.collectAsStateWithLifecycle(initialValue = null)
            val settings = loaded ?: return@setContent
            MaterialTheme(colorScheme = remember(settings) { appearance(settings) }) {
                Surface(Modifier.fillMaxSize(), color = base, contentColor = ink) {
                    App(store, settings)
                }
            }
        }
    }
}

internal val tabs = listOf("Home","Search","Library","Profile")
internal val icons = listOf(Icons.Default.Home, Icons.Default.Search, Icons.Default.Favorite, Icons.Default.Person)

@Composable
private fun App(store: Store, prefs: androidx.datastore.preferences.core.Preferences) {
    val rows by store.rows.collectAsStateWithLifecycle(initialValue = emptyList())
    val context = LocalContext.current
    val seeds by produceState<List<Drama>>(emptyList()) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        context.assets.open("discover.json").bufferedReader().use { JSONArray(it.readText()).objects().map(::Drama) }
        }
    }
    val watches by store.watches.collectAsStateWithLifecycle(initialValue = emptyList())
    val savedShows = remember(watches) { watches.mapNotNull { runCatching { Drama(JSONObject(it.json)) }.getOrNull() } }
    var drama by remember { mutableStateOf<Drama?>(null) }
    val chooseShow: (Drama) -> Unit = { drama = it }
    val tv = deviceTV
    val samples = prefs[showSamples] ?: true
    val resume = prefs[autoResume] ?: true
    val subs = prefs[captions] ?: true
    val providers = if (samples) listOf(Direct, Samples) else listOf(Direct)
    val installed by store.installed.collectAsStateWithLifecycle(initialValue = emptyList())
    val verified by store.verified.collectAsStateWithLifecycle()
    val active = remember(verified, installed) { verified.filter { pack -> installed.any { it.id == pack.id && it.enabled } } }
    val catalog = remember(rows, active, samples) { (providers.flatMap { it.titles(rows) } + active.flatMap { it.titles(rows) }).distinctBy { it.url } }
    var page by rememberSaveable { mutableIntStateOf(0) }
    var section by rememberSaveable { mutableStateOf("") }
    var query by rememberSaveable { mutableStateOf("") }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var forceResume by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf<Title?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    val detail = catalog.find { it.url == selected }
    val open: (Title) -> Unit = { selected = it.url }
    val history: @Composable () -> Unit = {
        ContinueWatching(catalog, active, seeds + savedShows, store, { forceResume = true; playing = it }) { item ->
            val source = active.episode(item)
            val show = source?.let { ep -> (seeds + savedShows).find { matchesSource(it, emptyList(), ep.season, ep.episode, ep) } }
            if (show != null) chooseShow(show) else open(item)
        }
    }
    val draft = remember { Draft() }
    var leave by remember { mutableStateOf<(() -> Unit)?>(null) }
    fun guard(action: () -> Unit) {
        if (draft.pending == null) action() else leave = action
    }
    if (leave != null) AlertDialog(onDismissRequest = { leave = null },
        title = { Text("Unsaved changes") }, text = { Text("Save changes to $section before leaving?") },
        confirmButton = { Action("Save changes", true) {
            draft.pending?.let { store.saveSection(section, it) }
            draft.discard(); leave?.invoke(); leave = null
        } }, dismissButton = { Column {
            Action("Keep editing") { leave = null }
            Action("Discard changes") { draft.discard(); leave?.invoke(); leave = null }
        } })
    fun navigate(index: Int) {
        if (index != 5) section = ""
        selected = null
        drama = null
        adding = false
        confirm = false
        page = index
    }
    BackHandler(drama != null || playing != null || adding || selected != null || page != 0) {
        when {
            playing != null -> playing = null
            drama != null -> drama = null
            adding -> adding = false
            selected != null -> navigate(page)
            page == 6 -> navigate(2)
            page == 4 -> navigate(5)
            page == 5 && section.isNotEmpty() -> guard { section = "" }
            page == 5 -> navigate(3)
            else -> navigate(0)
        }
    }
    var localPlayback by remember { mutableStateOf<LocalTorrent?>(null) }
    localPlayback?.let { media ->
        MaterialTheme(colorScheme = palette) {
            Playback(store, media.title, false, subs, tv, prefs, null, null, {}, media) { localPlayback = null }
        }
        return
    }
    playing?.let {
        val title = it
        val hosts = active.find { pack -> title.category == SIGNED + pack.id }?.hosts
        MaterialTheme(colorScheme = palette) {
            val nextOptions = sourcesFor(title, active, catalog, true)
            val next = nextOptions.firstOrNull()
            var selectSource by remember(title.url) { mutableStateOf(false) }
            val alternatives = nextOptions.filter { active.episode(it)?.season == next?.let { n -> active.episode(n)?.season } }
            if (selectSource) AlertDialog(onDismissRequest = { selectSource=false },
                title = { Text("Choose next episode source") },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        alternatives.forEach { candidate ->
                            val provider = active.find { SIGNED + it.id == candidate.category }
                            Action("${provider?.name} · ${candidate.name}") {
                                playing = candidate
                                forceResume = false
                                selectSource = false
                            }
                        }
                    }
                }, confirmButton = { Action("Cancel") { selectSource=false } })

            key(title.url) {
                Playback(store, title, resume || forceResume, subs, tv, prefs, hosts,
                    next?.let { episode -> {
                        if (prefs[autoSource]!=true && alternatives.size>1) selectSource=true
                        else {
                            playing = preferredSource(alternatives) ?: episode
                            forceResume = false
                        }
                    } }, store::save) {
                    playing = null
                    forceResume = false
                }
            }
        }
        return
    }
    val homeScroll = rememberLazyListState()
    CompositionLocalProvider(LocalTV provides tv, LocalReduced provides (prefs[reduced] ?: tv), LocalPoster provides choice(prefs[posterSize],3)) {
        val content: @Composable () -> Unit = {
            key(page, selected, adding, drama?.id, section) {
                if (page == 0 && detail == null && drama == null && !adding) {
                    val ordered = remember(seeds, prefs[blFirst]) {
                        if (prefs[blFirst] == true) seeds.sortedByDescending { it.category == "BL" } else seeds
                    }
                    val categories = remember(prefs) { orderedRows(prefs) }
                    val custom = remember(prefs) { shelves(prefs) }
                    LazyColumn(Modifier.fillMaxSize(), state = homeScroll,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        item("brand") {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Image(painterResource(R.drawable.brand), null, Modifier.size(38.dp))
                                Text("  NekoDrama", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = pink)
                            }
                            Text("Asian dramas, without the drama.", color = quiet)
                        }
                        if (prefs[homeKey("Spotlight")] != false) item("hero") { Spotlight(ordered.take(5), chooseShow, prefs[rotate] == true && !LocalReduced.current) }
                        if (prefs[homeKey("Continue watching")] != false) item("history") { history() }
                        items(categories, key = { it }) { category ->
                            val limit = (prefs[rowLimit] ?: 20).coerceIn(4, 60)
                            when (category) {
                                "Across Asia" -> PosterRow(category, ordered.take(limit), chooseShow)
                                "Your streams" -> Direct.titles(rows).take(limit).takeIf { it.isNotEmpty() }?.let { Shelf(category, it, open) }
                                "Extensions" -> active.forEach { pack -> Shelf(pack.name, pack.titles(rows).take(limit), open) }
                                else -> PosterRow(category, seeds.filter { it.category == category }.take(limit), chooseShow)
                            }
                        }
                        itemsIndexed(custom, key = { index, _ -> "custom-$index" }) { _, shelf ->
                            val source = if (shelf.saved) savedShows else seeds
                            val titles = remember(source, shelf, active) { shelf.filters.select(source, active.flatMap { it.entries }) }
                            PosterRow(shelf.title, titles.take((prefs[rowLimit] ?: 20).coerceIn(4,60)), chooseShow)
                        }
                        item("footer") { Credit(); Action("＋  Add a stream", true) { adding = true } }
                    }
                } else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                    .padding(horizontal = if (tv) 22.dp else 16.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (page != 5) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Image(painterResource(R.drawable.brand), null, Modifier.size(if (tv) 44.dp else 38.dp))
                        Text("NekoDrama", Modifier.weight(1f), fontSize = if (tv) 24.sp else 22.sp,
                            fontWeight = FontWeight.Bold, letterSpacing = (-.6).sp, color = pink)
                    }
                    if (detail == null && drama == null && !adding && page > 0 && page != 5)
                        Heading(tabs.getOrNull(page) ?: when(page) { 4 -> "Extensions"; 6 -> "Downloads"; else -> "Settings" })
                    when {
                        drama != null -> DramaPage(drama!!, watches.find { it.id == drama?.id }, store,
                            active, catalog, prefs[autoSource] == true, { drama = null }, { playing = it })
                        adding -> AddForm(null, catalog, { adding = false }) {
                            store.save(it)
                            navigate(2)
                        }
                        detail != null -> {
                            Action("‹  Back") { navigate(page) }
                            FrameArt(detail.name.hashCode(), Modifier.fillMaxWidth().height(if (tv) 120.dp else 185.dp))
                            Heading(detail.name)
                            Text(if (detail.category == SAMPLE) "Sample video  •  " +
                                if (detail.name == "Angel One") "Shaka Player" else "Blender Foundation trailer"
                                else active.find { detail.category == SIGNED + it.id }?.name ?: detail.category, color = quiet)
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Action(if (resume && detail.position > 0) "▶  Resume" else "▶  Play", true) { playing = detail }
                                Action(if (detail.saved) "Unsave" else "Save") { store.save(detail.copy(saved = !detail.saved)) }
                            }
                            if (detail.position > 0) Action("Start over") { playing = detail.copy(position = 0) }
                            DownloadButton(detail, store.downloads, prefs)
                            if (detail.category in genres && store.downloads.current != detail.url) Action(if (confirm) "Confirm removal" else "Remove stream") {
                                if (confirm) { store.downloads.remove(detail); store.remove(detail); navigate(page) } else confirm = true
                            }
                        }
                        page == 1 -> {
                            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(),
                                trailingIcon = if (query.isEmpty()) null else ({ IconButton(onClick = { query = "" }) { Icon(Icons.Default.Close, "Clear search") } }),
                                placeholder = { Text("Titles or TVmaze") }, leadingIcon = { Icon(Icons.Default.Search, null) }, shape = RoundedCornerShape(18.dp), singleLine = true)
                            Discover(seeds, active, prefs[filterKey], store, chooseShow, query)
                            val matches = catalog.filterBy(query, null).filter { it.category != SAMPLE }
                            if (matches.isNotEmpty() && query.isNotBlank()) {
                                Heading("Local results  ·  ${matches.size}")
                                BoxWithConstraints(Modifier.fillMaxWidth()) {
                                    val columns = (maxWidth / 166.dp).toInt().coerceIn(1, 5)
                                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                        matches.chunked(columns).forEach { group ->
                                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                                group.forEach { item ->
                                                    Box(Modifier.weight(1f)) { Tile(item, expanded = true) { open(item) } }
                                                }
                                                repeat(columns - group.size) { Spacer(Modifier.weight(1f)) }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        page == 2 -> {
                            Action("Downloads   ›", true) { navigate(6) }
                            PosterRow("Watchlist", savedShows, chooseShow)
                            if (savedShows.isNotEmpty()) Credit()
                            val saved = catalog.filter { it.saved && it.category != SAMPLE }
                            if (saved.isEmpty() && savedShows.isEmpty()) Text("Save a title or add a show to your watchlist.")
                            else if (saved.isNotEmpty()) Shelf("Saved", saved, open)
                            history()
                            val finished = catalog.filter { it.watched && it.category != SAMPLE }
                            if (finished.isNotEmpty()) Shelf("Completed", finished, open)
                            Action("＋  Add a stream", true) { adding = true }
                        }
                        page == 3 -> Profile(store, prefs) { navigate(5) }
                        page == 6 -> {
                            Action("‹  Library") { navigate(2) }
                            val downloads = store.downloads
                            val offline = remember(rows, downloads.revision) {
                                Direct.titles(rows).filter { downloadable(it) && context.offline(it).isFile }
                            }
                            catalog.find { it.url == downloads.current }?.let { DownloadButton(it, downloads, prefs) }
                            if (offline.isEmpty()) Text("Open a personal MP4 or MKV stream to download it here.", color = quiet)
                            if (offline.isNotEmpty()) Text("Video storage · ${offline.sumOf { context.offline(it).length() } / 1048576} MiB")
                            offline.forEach { item ->
                                Heading(item.name)
                                Text("${context.offline(item).length()/1048576} MiB · Offline", color = quiet)
                                Action("▶  Play offline", true) { playing = item }
                                DownloadButton(item, downloads, prefs)
                            }
                        }
                        page == 4 -> {
                            Action("‹  Settings") { navigate(5) }
                            Heading("Personal streams")
                            Text("Add your own authorized MP4, MKV, HLS or DASH link. Links stay on this device.", color = quiet)
                            Action("＋  Add a stream", true) { adding = true }
                            DiagnosticCard("Verify local torrent media") {
                                TorrentImport(prefs, store) { localPlayback = it }
                            }
                            ExtensionManager(store, installed, verified, rows, open)
                        }
                        else -> {
                            if (section.isEmpty()) SettingsHub { if (it == "Extensions") navigate(4) else section = it }
                            else {
                                Action("‹  Settings") { guard { section = "" } }
                                Settings(draft.pending ?: prefs, tv, store, section, draft)
                                if (section == "Diagnostics") {
                                    Action(if (samples) "Hide diagnostic samples" else "Show diagnostic samples") { store.toggle(showSamples, !samples) }
                                    if (samples) Shelf("Playback samples", Samples.titles(rows), open)
                                }
                            }
                        }
                    }
                }
            }
        }
        val tab = when (page) { 6 -> 2; 4,5 -> 3; else -> page }
        DeviceLayout(tab, { index -> guard { navigate(index) } }, prefs, content)
    }
}



@Composable
fun Shelf(label: String, items: List<Title>, open: (Title) -> Unit) {
    Heading(label)
    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(items, key = { it.url }) { title -> Tile(title) { open(title) } }
    }
}

@Composable
private fun AddForm(initial: String?, catalog: List<Title>, cancel: () -> Unit, submit: (Title) -> Unit) {
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var sub by remember { mutableStateOf("") }
    var genre by remember { mutableStateOf(initial ?: genres.first()) }
    var error by remember { mutableStateOf("") }
    Heading("Add a stream")
    OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Title") }, singleLine = true)
    OutlinedTextField(url, { url = it }, Modifier.fillMaxWidth(), label = { Text("HTTPS video · MP4, MKV, M3U8, MPD") }, singleLine = true)
    OutlinedTextField(sub, { sub = it }, Modifier.fillMaxWidth(), label = { Text("Optional HTTPS captions · VTT, SRT") }, singleLine = true)
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(5.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        genres.forEach { Action(it, it == genre) { genre = it } }
    }
    if (error.isNotEmpty()) Text(error, color = pink)
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Action("Add", true) {
            val item = runCatching { Direct.create(name, url, genre, sub) }.getOrNull()
            when {
                item == null -> error = "Enter a title and direct HTTPS links with the listed file extensions."
                (catalog + Samples.titles(emptyList())).any { it.url == item.url } -> error = "Already in your catalog."
                else -> submit(item)
            }
        }
        Action("Cancel", click = cancel)
    }
}
