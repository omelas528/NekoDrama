package app.nekodrama

import android.content.pm.PackageManager
import android.content.res.Configuration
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.datastore.preferences.core.emptyPreferences
import androidx.lifecycle.compose.collectAsStateWithLifecycle

class MainActivity : ComponentActivity() {
    private val store by viewModels<Store>()
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        enableEdgeToEdge()
        val television = resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK ==
            Configuration.UI_MODE_TYPE_TELEVISION || packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
        setContent {
            val settings by store.options.collectAsStateWithLifecycle(initialValue = emptyPreferences())
            MaterialTheme(colorScheme = scheme(settings[themeKey])) {
                Surface(Modifier.fillMaxSize(), color = base, contentColor = ink) {
                    App(store, television)
                }
            }
        }
    }
}

private val tabs = listOf("Home","Discover","Search","Library","Extensions")
private val puzzle = ImageVector.Builder("Extensions", 24.dp, 24.dp, 24f, 24f).apply {
    path(fill = SolidColor(Color.Black)) {
        moveTo(4f, 4f); horizontalLineTo(9f)
        curveTo(8f, 0f, 16f, 0f, 15f, 4f)
        horizontalLineTo(20f); verticalLineTo(9f)
        curveTo(24f, 8f, 24f, 16f, 20f, 15f)
        verticalLineTo(20f); horizontalLineTo(15f)
        curveTo(16f, 15f, 8f, 15f, 9f, 20f)
        horizontalLineTo(4f); verticalLineTo(15f)
        curveTo(9f, 16f, 9f, 8f, 4f, 9f)
        close()
    }
}.build()
private val icons = listOf(Icons.Default.Home, Icons.Default.Star, Icons.Default.Search,
    Icons.Default.Favorite, puzzle)

@Composable
private fun App(store: Store, television: Boolean) {
    val prefs by store.options.collectAsStateWithLifecycle(initialValue = emptyPreferences())
    val rows by store.rows.collectAsStateWithLifecycle(initialValue = emptyList())
    val context = LocalContext.current
    val seeds = remember {
        context.assets.open("discover.json").bufferedReader().use { JSONArray(it.readText()).objects().map(::Drama) }
    }
    val watches by store.watches.collectAsStateWithLifecycle(initialValue = emptyList())
    val savedShows = remember(watches) { watches.mapNotNull { runCatching { Drama(JSONObject(it.json)) }.getOrNull() } }
    var drama by remember { mutableStateOf<Drama?>(null) }
    val chooseShow: (Drama) -> Unit = { drama = it }
    var region by rememberSaveable { mutableStateOf<String?>(null) }
    val tv = prefs[tvMode] ?: television
    val samples = prefs[showSamples] ?: true
    val resume = prefs[autoResume] ?: true
    val subs = prefs[captions] ?: true
    val providers = if (samples) listOf(Direct, Samples) else listOf(Direct)
    val installed by store.installed.collectAsStateWithLifecycle(initialValue = emptyList())
    val verified by store.verified.collectAsStateWithLifecycle()
    val active = verified.filter { pack -> installed.any { it.id == pack.id && it.enabled } }
    val catalog = (providers.flatMap { it.titles(rows) } + active.flatMap { it.titles(rows) }).distinctBy { it.url }
    var page by rememberSaveable { mutableIntStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    var genre by rememberSaveable { mutableStateOf<String?>(null) }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var playing by remember { mutableStateOf<Title?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    val detail = catalog.find { it.url == selected }
    val open: (Title) -> Unit = { selected = it.url }
    fun navigate(index: Int) {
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
            else -> navigate(0)
        }
    }
    playing?.let {
        val title = it
        val hosts = active.find { pack -> title.category == SIGNED + pack.id }?.hosts
        MaterialTheme(colorScheme = palette) {
            Playback(title, resume, subs, tv, prefs, hosts, store::save) { playing = null }
        }
        return
    }
    CompositionLocalProvider(LocalTV provides tv) {
        val content: @Composable () -> Unit = {
            key(page, selected, adding, drama?.id) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                    .padding(horizontal = if (tv) 30.dp else 18.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Image(painterResource(R.drawable.brand), null, Modifier.size(if (tv) 44.dp else 38.dp))
                        Text("NekoDrama", Modifier.weight(1f), fontSize = if (tv) 24.sp else 22.sp,
                            fontWeight = FontWeight.Bold, letterSpacing = (-.6).sp, color = pink)
                        if (tv) Action("Settings", page == 5) { navigate(5) }
                        else IconButton(onClick = { navigate(5) }) { Icon(Icons.Default.Settings, "Settings") }
                    }
                    if (detail == null && drama == null && !adding && page > 0)
                        Heading(tabs.getOrNull(page) ?: "Settings")
                    when {
                        drama != null -> DramaPage(drama!!, watches.find { it.id == drama?.id }, store,
                            active, catalog, { drama = null }, { playing = it })
                        adding -> AddForm(genre, catalog, { adding = false }) {
                            store.save(it)
                            navigate(3)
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
                            if (detail.category in genres) Action(if (confirm) "Confirm removal" else "Remove stream") {
                                if (confirm) { store.remove(detail); navigate(page) } else confirm = true
                            }
                        }
                        page == 0 -> {
                            Text("Asian dramas, without the drama.", color = quiet)
                            val history = catalog.filter { it.position > 0 }.sortedByDescending { it.updated }
                            Feature(seeds.first()) { chooseShow(seeds.first()) }
                            Categories(genre) { genre = it; region = null; navigate(1) }
                            if (history.isNotEmpty()) Shelf("Continue watching", history, open)
                            PosterRow("Across Asia", seeds, chooseShow)
                            PosterRow("BL", seeds.filter { it.category == "BL" }, chooseShow)
                            PosterRow("GL", seeds.filter { it.category == "GL" }, chooseShow)
                            Credit()
                            if (rows.any { it.category != SAMPLE }) Shelf("Your streams", Direct.titles(rows), open)
                            active.forEach { pack -> Shelf(pack.name, pack.titles(rows), open) }
                            if (samples) Shelf("Sample videos", Samples.titles(rows), open)
                            Action("＋  Add a stream", true) { adding = true }
                        }
                        page == 1 -> {
                            Categories(genre) { genre = it }
                            Row(Modifier.horizontalScroll(rememberScrollState()).padding(5.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Action("All regions", region == null) { region = null }
                                countries.forEach { (code, label) -> Action(label, code == region) { region = code } }
                            }
                            val selection = seeds.filter { (region == null || region == it.country) &&
                                (genre == null || genre == genres.first() || genre == it.category) }
                            if (selection.isEmpty()) {
                                FrameArt(0, Modifier.fillMaxWidth().height(100.dp))
                                Text("No curated matches. Try another filter or search TVmaze.")
                            }
                            PosterRow("Curated · ${selection.size}", selection, chooseShow)
                            Credit()
                            val matches = if (region == null) catalog.filterBy("", genre) else emptyList()
                            for (category in genres + SAMPLE) {
                                val items = matches.filter { it.category == category }
                                if (items.isNotEmpty()) Shelf(category, items, open)
                            }
                            Action("＋  Add a stream", true) { adding = true }
                        }
                        page == 2 -> {
                            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(),
                                placeholder = { Text("Search local titles and TVmaze") }, leadingIcon = { Icon(Icons.Default.Search, null) }, shape = RoundedCornerShape(18.dp), singleLine = true)
                            SearchMaze(query, seeds, chooseShow)
                            val matches = catalog.filterBy(query, null)
                            if (matches.isEmpty()) Text("No local matches.")
                            else {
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
                        page == 3 -> {
                            PosterRow("Watchlist", savedShows, chooseShow)
                            if (savedShows.isNotEmpty()) Credit()
                            val saved = catalog.filter { it.saved }
                            if (saved.isEmpty()) Text("Save a title to find it here.")
                            else Shelf("Saved", saved, open)
                            val recent = catalog.filter { it.position > 0 }.sortedByDescending { it.updated }
                            if (recent.isNotEmpty()) Shelf("In progress", recent, open)
                            Action("＋  Add a stream", true) { adding = true }
                        }
                        page == 4 -> {
                            Heading(Direct.label)
                            Text("Add your own authorized MP4, MKV, HLS or DASH link. Links stay on this device.", color = quiet)
                            Action("＋  Add a stream", true) { adding = true }
                            Heading(Samples.label)
                            Text("Two Blender trailers and an adaptive Shaka Player demo.", color = quiet)
                            Action(if (samples) "Disable samples" else "Enable samples") { store.toggle(showSamples, !samples) }
                            ExtensionManager(store, installed, verified, rows, open)
                        }
                        else -> Settings(prefs, tv, store)
                    }
                }
            }
        }
        if (tv) TVLayout(page, ::navigate, content) else PhoneLayout(page, ::navigate, content)
    }
}



@Composable
private fun TVLayout(page: Int, navigate: (Int) -> Unit, content: @Composable () -> Unit) {
    val initial = remember { FocusRequester() }
    Row(Modifier.safeDrawingPadding().padding(22.dp)) {
        Column(Modifier.width(170.dp).verticalScroll(rememberScrollState()).padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Spacer(Modifier.height(26.dp))
            tabs.forEachIndexed { index, name ->
                Action(name, page == index, Modifier.fillMaxWidth()
                    .then(if (index == 0) Modifier.focusRequester(initial) else Modifier)) { navigate(index) }
            }
        }
        Box(Modifier.weight(1f)) { content() }
    }
    LaunchedEffect(Unit) { initial.requestFocus() }
}

@Composable
private fun PhoneLayout(page: Int, navigate: (Int) -> Unit, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
        Box(Modifier.weight(1f).fillMaxWidth().padding(bottom = 8.dp)) { content() }
        Row(Modifier.fillMaxWidth().background(panel).padding(vertical = 5.dp)) {
            tabs.forEachIndexed { index, name ->
                val tint by animateColorAsState(if (page == index) pink else quiet, tween(160), label = "tab")
                Column(Modifier.weight(1f).selectable(page == index, role = Role.Tab) { navigate(index) }
                    .heightIn(min = 56.dp), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center) {
                    Icon(icons[index], null, Modifier.size(22.dp), tint = tint)
                    Text(name, fontSize = 11.sp, maxLines = 1, color = tint, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun Categories(current: String?, choose: (String?) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        (listOf(null) + genres).forEach { value ->
            Action(value ?: "All", value == current) { choose(value) }
        }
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
