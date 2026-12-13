package app.nekodrama

import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer

val countries = linkedMapOf("KR" to "Korea", "TH" to "Thailand", "CN" to "China", "JP" to "Japan", "TW" to "Taiwan")

fun JSONObject.string(name: String): String = if (isNull(name)) "" else optString(name)
fun JSONArray.strings() = List(length()) { getString(it) }
fun artwork(value: String) = value.takeIf { it.startsWith("https://static.tvmaze.com/") }

class Drama(val data: JSONObject) {
    val id = data.getInt("id")
    val title = data.getString("name")
    val original = data.string("original")
    val premiered = data.string("premiered")
    val year = premiered.take(4).toIntOrNull()
    val category = data.string("category")
    val poster = artwork(data.optJSONObject("image")?.string("medium").orEmpty())
    val backdrop = artwork(data.string("backdrop"))
    val tags = data.optJSONArray("genres")?.strings().orEmpty()
    val country = data.string("countryCode").ifEmpty {
        listOf("network","webChannel").firstNotNullOfOrNull {
            data.optJSONObject(it)?.optJSONObject("country")?.optString("code")
        }.orEmpty()
    }
    val summary = data.string("summary").replace(Regex("<[^>]*>"), " ")
        .replace("&amp;", "&").replace("&#39;", "'").replace(Regex("\\s+"), " ").trim()
    val link = data.string("url").takeIf { it.startsWith("https://www.tvmaze.com/shows/") }
        ?: "https://www.tvmaze.com/shows/$id"
    val info = listOfNotNull(countries[country] ?: country.ifBlank { null }, year?.toString(),
        category.ifBlank { null }).joinToString("  ·  ")
}

fun normalize(value: String) = Normalizer.normalize(value, Normalizer.Form.NFKC)
    .lowercase().filter { it.isLetterOrDigit() }

fun matchesSource(drama: Drama, aliases: List<String>, season: Int, episode: Int, source: Episode): Boolean {
    if (season != source.season || episode != source.episode) return false
    if (source.tvmazeId != null) return source.tvmazeId == drama.id
    if (drama.year != source.year) return false
    val name = normalize(source.title)
    return name.isNotEmpty() && (aliases + drama.title + drama.original).any { normalize(it) == name }
}

data class EpisodeInfo(val season: Int, val number: Int, val name: String, val airDate: String)
data class ShowInfo(val aliases: List<String>, val backdrop: String?, val episodes: List<EpisodeInfo>)

object Maze {
    private val gate = Mutex()
    private val cache = object : LinkedHashMap<String, String>(16, .75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?) = size > 24
    }
    private suspend fun get(endpoint: String): JSONArray {
        val response = gate.withLock {
            cache[endpoint] ?: run {
                delay(600)
                val body = fetchText(endpoint, 2_000_000)
                cache[endpoint] = body
                body
            }
        }
        return JSONArray(response)
    }

    suspend fun search(query: String): List<Drama> {
        val url = "https://api.tvmaze.com/search/shows".toHttpUrl().newBuilder()
            .addQueryParameter("q", query.trim().take(150)).build()
        return get(url.toString()).objects().map { Drama(it.getJSONObject("show")) }
    }

    suspend fun schedule(country: String, date: String): List<Drama> {
        require(country in countries && validDate(date))
        return get("https://api.tvmaze.com/schedule?country=$country&date=$date")
            .objects().mapNotNull { it.optJSONObject("show") }.map(::Drama).distinctBy { it.id }
    }

    suspend fun details(id: Int): ShowInfo {
        val url = "https://api.tvmaze.com/shows/$id"
        val episodes = get("$url/episodes").objects().filter { it.optInt("number") > 0 }.map {
            EpisodeInfo(it.getInt("season"), it.getInt("number"), it.string("name"), it.string("airdate"))
        }
        val names = get("$url/akas").objects().map { it.string("name") }.distinct()
        val background = get("$url/images").objects().firstOrNull { it.string("type") == "background" }
            ?.optJSONObject("resolutions")?.optJSONObject("original")?.string("url")
        return ShowInfo(names, artwork(background.orEmpty()), episodes)
    }
}
