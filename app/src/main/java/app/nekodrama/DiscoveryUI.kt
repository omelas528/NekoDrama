package app.nekodrama

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import coil.compose.AsyncImage
import kotlinx.coroutines.*

@Composable
fun Credit(link: String = "https://www.tvmaze.com/") {
    val uri = LocalUriHandler.current
    Text("Metadata · TVmaze  ↗   CC BY-SA 4.0", Modifier.clickable { runCatching { uri.openUri(link) } }
        .heightIn(min = 48.dp).padding(vertical = 12.dp), color = quiet, fontSize = 13.sp)
}

@Composable
fun Art(show: Drama, hero: Boolean, modifier: Modifier, image: String? = null) {
    Box(modifier.clip(RoundedCornerShape(if (hero) 22.dp else 10.dp))) {
        if (LocalReduced.current) Box(Modifier.fillMaxSize().background(panel))
        else FrameArt(show.id, Modifier.fillMaxSize())
        val url = image ?: if (hero) show.backdrop ?: show.poster else show.poster
        val context = androidx.compose.ui.platform.LocalContext.current
        val reduced = LocalReduced.current
        val request = remember(context, url, hero, reduced) {
            val width = if (hero) (if (reduced) 960 else 1440) else if (reduced) 240 else 384
            coil.request.ImageRequest.Builder(context).data(url)
                .size(width, if (hero) width * 9 / 16 else width * 3 / 2)
                .precision(coil.size.Precision.INEXACT).crossfade(false).build()
        }
        if (url != null) AsyncImage(model = request, contentDescription = null,
            contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        if (hero) Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(
            Color.Transparent, Color(0x1811111b), Color(0x9911111b), Color(0xf511111b)))))
    }
}

@Composable
fun Spotlight(shows: List<Drama>, select: (Drama) -> Unit, rotate: Boolean) {
    val state = rememberLazyListState()
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(rotate, shows.size, focused) {
        if (rotate && !focused && shows.size > 1) while (true) {
            delay(10000)
            if (!state.isScrollInProgress) state.animateScrollToItem((state.firstVisibleItemIndex + 1) % shows.size)
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val width = maxWidth * .975f
        LazyRow(Modifier.onFocusChanged { focused = it.hasFocus }, state = state, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(shows, key = { it.id }) { show ->
                Box(Modifier.width(width)) { Feature(show) { select(show) } }
            }
        }
    }
}

@Composable
fun Feature(show: Drama, click: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth().height(if (LocalTV.current) 238.dp else 290.dp)
        .onFocusChanged { focused = it.isFocused }.clickable(onClick = click)) {
        Art(show, true, Modifier.fillMaxSize(), show.backdrop)
        Column(Modifier.align(Alignment.BottomStart).padding(20.dp)) {
            Text(show.tags.take(3).joinToString("  •  ").uppercase().ifBlank { "IN THE SPOTLIGHT" }, color = Color(0xfff5c2e7), fontSize = 11.sp, letterSpacing = 2.sp)
            Text(show.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 27.sp, lineHeight = 32.sp)
            Text(show.info, color = Color.White)
        }
        if (focused) Box(Modifier.fillMaxSize().border(3.dp, pink, RoundedCornerShape(22.dp)))
    }
}

@Composable
fun PosterRow(name: String, shows: List<Drama>, select: (Drama) -> Unit) {
    if (shows.isEmpty()) return
    Heading(name)
    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(shows, key = { it.id }) { show ->
            Poster(show, Modifier.width(listOf(if (LocalTV.current) 136.dp else 114.dp, 100.dp, 160.dp)[LocalPoster.current]), select)
        }
    }
}

@Composable
private fun Poster(show: Drama, modifier: Modifier, select: (Drama) -> Unit) {
    var focus by remember { mutableStateOf(false) }
    val tv = LocalTV.current
    Column(modifier
        .onFocusChanged { focus = it.isFocused }.clickable { select(show) }) {
        Art(show, false, Modifier.fillMaxWidth().aspectRatio(2f / 3f)
            .border(3.dp, if (focus) pink else Color.Transparent, RoundedCornerShape(14.dp)))
        Text(show.title, Modifier.padding(top = 7.dp), fontSize = if (tv) 16.sp else 14.sp, lineHeight = 19.sp,
            minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
        Text(show.info, color = quiet, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun PosterGrid(name: String, shows: List<Drama>, select: (Drama) -> Unit) {
    Heading(name)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val gap = 12.dp
        val minimum = if (LocalTV.current) 132.dp else 104.dp
        val count = ((maxWidth + gap) / (minimum + gap)).toInt().coerceIn(1, 8)
        val size = count * (if (LocalTV.current && LocalReduced.current) 1 else 3)
        var pages by remember(shows, count) { mutableIntStateOf(1) }
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            shows.take(size * pages).chunked(count).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    row.forEach { show -> key(show.id) { Poster(show, Modifier.weight(1f), select) } }
                    repeat(count - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            if (shows.size > size * pages) Action("Show more") { pages++ }
        }
    }
}

@Composable
fun SearchMaze(query: String, seeds: List<Drama>, filters: Filters, entries: List<Episode>, select: (Drama) -> Unit) {
    var error by remember(query) { mutableStateOf("") }
    var results by remember(query) { mutableStateOf<List<Drama>?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    if (query.trim().length < 2) {
        Text("Enter at least two characters to search TVmaze.", color = quiet)
        return
    }
    LaunchedEffect(query, attempt) {
        delay(450)
        try {
            val found = withContext(Dispatchers.IO) { Maze.search(query) }
            results = (seeds.filter { it.original.contains(query.trim(), true) || it.title.contains(query.trim(), true) } +
                found.map { drama -> seeds.find { it.id == drama.id } ?: drama }).distinctBy { it.id }
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) { error = messageFor(e) }
    }
    when {
        error.isNotEmpty() -> {
            Text(error)
            Action("Retry") { error = ""; attempt++ }
        }
        results == null -> LinearProgressIndicator()
        else -> {
            val matches = filters.select(results.orEmpty(), entries)
            if (matches.isEmpty()) Text("No results with these filters.")
            else PosterGrid("Results · ${matches.size}", matches, select)
        }
    }
    Credit()
}

@Composable
fun DramaPage(show: Drama, watch: Watch?, store: Store, active: List<Pack>, catalog: List<Title>, automatic: Boolean,
    back: () -> Unit, play: (Title) -> Unit) {
    var full by remember(show.id) { mutableStateOf<ShowInfo?>(null) }
    var error by remember { mutableStateOf("") }
    var retry by remember { mutableIntStateOf(0) }
    var season by remember { mutableIntStateOf(1) }
    var limit by remember { mutableIntStateOf(20) }
    LaunchedEffect(show.id, retry) {
        try {
            val info = withContext(Dispatchers.IO) { Maze.details(show.id) }
            full = info
            season = info.episodes.firstOrNull()?.season ?: 1
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) { error = messageFor(e) }
    }
    Action("‹  Back", click = back)
    Art(show, true, Modifier.fillMaxWidth().height(195.dp), full?.backdrop)
    Heading(show.title)
    if (show.original.isNotBlank()) Text(show.original, color = pink)
    Text(listOf(countries[show.country] ?: show.country, show.year?.toString().orEmpty(), show.tags.joinToString(" • "))
        .filter(String::isNotBlank).joinToString("  ·  "), color = quiet)
    Action(if (watch == null) "＋  Watchlist" else "✓  Remove from watchlist", true) {
        store.watch(watch ?: Watch(show.id, show.data.toString()), watch == null)
    }
    Text(listOfNotNull(show.data.string("status").ifBlank { null }, show.score?.let { "★ $it" },
        show.count?.let { "$it episodes" }).joinToString("   ·   "), color = quiet)
    var expanded by remember { mutableStateOf(false) }
    if (show.summary.isNotBlank()) {
        Text(show.summary, lineHeight = 21.sp, maxLines = if (expanded) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis)
        Action(if (expanded) "Less" else "Read more") { expanded = !expanded }
    }
    val aliases = full?.aliases.orEmpty().filter { it != show.title && it != show.original }
    if (expanded && aliases.isNotEmpty()) Text("Also known as  ·  " + aliases.joinToString(" • "), color = quiet)
    Credit(show.link)
    Heading("Episodes")
    when {
        error.isNotEmpty() -> {
            Text(error)
            Action("Retry episode lookup") { error = ""; retry++ }
        }
        full == null -> LinearProgressIndicator()
        full!!.episodes.isEmpty() -> Text("No numbered episodes listed.")
        else -> {
            val info = full!!
            val matches = active.flatMap { it.entries }.filter { source ->
                matchesSource(show, info.aliases, source.season, source.episode, source)
            }
            if (matches.isEmpty()) Text("Metadata only · no matching stream from enabled extensions.", color = quiet)
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(5.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                info.episodes.map { it.season }.distinct().forEach { s ->
                    Action("Season $s", season == s) { season = s; limit = 20 }
                }
            }
            val episodes = info.episodes.filter { it.season == season }
            episodes.take(limit).forEach { ep ->
                Column(Modifier.fillMaxWidth().background(panel, RoundedCornerShape(12.dp)).padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("${ep.number}  ·  ${ep.name}", fontWeight = FontWeight.SemiBold)

                    val available = matches.filter { it.season == season && it.episode == ep.number }
                        .mapNotNull { source -> catalog.find { it.url == source.stream } }
                    Text(listOf(ep.airDate.take(4), if (available.isEmpty()) "No source" else "${available.size} available").joinToString("   ·   "), color = quiet, fontSize = 13.sp)
                    val options = if (automatic) listOfNotNull(preferredSource(available)) else available
                    options.forEach { title ->
                        val pack = active.find { SIGNED + it.id == title.category }
                        val label = if (title.watched) "✓ Replay" else if (title.position > 0) "Resume ${clock(title.position)}" else "Play"
                        Action("$label · ${pack?.name.orEmpty()}", true) { play(title) }
                        if (title.duration > 0) LinearProgressIndicator(
                            progress = { (title.position.toFloat() / title.duration).coerceIn(0f, 1f) },
                            color = pink, trackColor = base)
                    }
                }
            }
            if (episodes.size > limit) Action("Show more episodes") { limit += 20 }
        }
    }
}
