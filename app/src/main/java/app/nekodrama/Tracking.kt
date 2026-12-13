package app.nekodrama

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.json.JSONArray
import org.json.JSONObject

enum class Mutation(val path: String, val label: String) {
    ADD("watchlist/items/add","Add to MDBList"),
    REMOVE("watchlist/items/remove","Remove from MDBList"),
    WATCH("sync/watched","Mark episode watched"),
    PAUSE("scrobble/pause","Send episode progress")
}

data class TrackingWrite(val action: Mutation, val imdb: String, val name: String,
    val episode: Episode? = null, val percent: Double = 0.0) {
    fun payload(): JSONObject {
        require(imdb.matches(Regex("tt[0-9]{5,12}")))
        val show = JSONObject().put("ids",JSONObject().put("imdb",imdb))
        if (action == Mutation.WATCH || action == Mutation.PAUSE) {
            val ep = requireNotNull(episode)
            require(ep.season > 0 && ep.episode > 0)
            if (action == Mutation.PAUSE) {
                require(percent > 0 && percent < 100)
                return JSONObject().put("show",show.put("season",ep.season).put("episode",ep.episode))
                    .put("progress",percent)
            }
            val season = JSONObject().put("number",ep.season)
                .put("episodes",JSONArray().put(JSONObject().put("number",ep.episode)))
            show.put("seasons",JSONArray().put(season))
        }
        return JSONObject().put("shows",JSONArray().put(show))
    }
}

@Composable
fun TrackingWrites(store: Store, submit: (TrackingWrite) -> Unit) {
    val watches by store.watches.collectAsStateWithLifecycle(initialValue = emptyList())
    val rows by store.rows.collectAsStateWithLifecycle(initialValue = emptyList())
    val packs by store.verified.collectAsStateWithLifecycle()
    val installs by store.installed.collectAsStateWithLifecycle(initialValue = emptyList())
    val active = packs.filter { p -> installs.any { it.enabled && it.id == p.id } }
    val shows = remember(watches) { watches.mapNotNull {
        val show = Drama(JSONObject(it.json))
        val imdb = show.data.optJSONObject("externals")?.string("imdb") ?: return@mapNotNull null
        if (imdb.matches(Regex("tt[0-9]{5,12}"))) show to imdb else null
    }.distinctBy { it.second } }
    var pending by remember { mutableStateOf<TrackingWrite?>(null) }
    var limit by remember { mutableIntStateOf(8) }
    DiagnosticCard("Send changes to MDBList") {
        Text("Only saved shows with IMDb IDs appear. Nothing is sent automatically.")
        shows.take(limit).forEach { (show, imdb) ->
            Heading(show.title)
            Action("Add to MDBList") { pending = TrackingWrite(Mutation.ADD,imdb,show.title) }
            Action("Remove from MDBList") { pending = TrackingWrite(Mutation.REMOVE,imdb,show.title) }
            rows.sortedByDescending { it.updated }.mapNotNull { row ->
                val ep = active.episode(row) ?: return@mapNotNull null
                if (ep.tvmazeId != show.id || ep.season < 1 || ep.episode < 1) return@mapNotNull null
                when {
                    row.watched -> TrackingWrite(Mutation.WATCH,imdb,ep.display,ep)
                    row.position in 1 until row.duration -> TrackingWrite(Mutation.PAUSE,imdb,ep.display,ep,
                        100.0 * row.position / row.duration)
                    else -> null
                }
            }.distinctBy { it.episode?.let { e -> e.season to e.episode } }.take(10).forEach { change ->
                Action("${change.action.label} · ${change.name}") { pending = change }
            }
        }
        if (shows.size > limit) Action("More titles") { limit += 8 }
    }
    pending?.let { change ->
        AlertDialog(onDismissRequest={ pending=null }, title={ Text(change.action.label) },
            text={ Column {
                Text(change.name)
                if (change.episode != null) Text("Confirm TMDB season and episode numbering before sending. Watched status can remove a watchlist entry.")
                if (change.action == Mutation.PAUSE) Text("Replace remote progress with ${change.percent.toInt()}%?")
                Text("This changes your MDBList account only.")
            } },confirmButton={ Action("Send",true) { pending=null; submit(change) } },
            dismissButton={ Action("Cancel") { pending=null } })
    }
}
