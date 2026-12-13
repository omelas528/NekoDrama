package app.nekodrama

import androidx.room.Entity
import androidx.room.PrimaryKey
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

val genres = listOf("Asian drama", "BL", "GL")
const val SAMPLE = "Samples"

@Entity
data class Title(
    @PrimaryKey val url: String,
    val name: String,
    val category: String,
    val subtitle: String = "",
    val saved: Boolean = false,
    val position: Long = 0,
    val duration: Long = 0,
    val updated: Long = 0,
    @androidx.room.ColumnInfo(defaultValue = "0") val watched: Boolean = false,
    @androidx.room.ColumnInfo(defaultValue = "0") val hidden: Boolean = false
)

interface Provider {
    val label: String
    fun titles(rows: List<Title>): List<Title>
}

object Samples : Provider {
    override val label = "Open samples"
    private val catalog = listOf(
        Title("https://media.w3.org/2010/05/sintel/trailer.mp4", "Sintel", SAMPLE),
        Title("https://media.w3.org/2010/05/bunny/trailer.mp4", "Big Buck Bunny", SAMPLE),
        Title("https://storage.googleapis.com/shaka-demo-assets/angel-one-hls/hls.m3u8", "Angel One", SAMPLE)
    )
    override fun titles(rows: List<Title>) = catalog.map { source ->
        rows.find { it.category == SAMPLE && it.url == source.url } ?: source
    }
}

object Direct : Provider {
    override val label = "Direct streams"
    override fun titles(rows: List<Title>) = rows.filter { it.category in genres }
    fun create(name: String, url: String, genre: String, sub: String): Title {
        require(name.isNotBlank() && genre in genres)
        val media = secureUrl(url)
        require(media.substringBefore('?').substringAfterLast('.').lowercase() in listOf("mkv","mp4","m3u8","mpd"))
        val caption = if (sub.isBlank()) "" else secureUrl(sub).also {
            require(it.substringBefore('?').substringAfterLast('.').lowercase() in listOf("vtt","srt"))
        }
        return Title(media, name.trim(), genre, caption, saved = true)
    }
}

fun secureUrl(value: String): String {
    val url = requireNotNull(value.trim().toHttpUrlOrNull())
    require(url.isHttps && url.username.isEmpty() && url.password.isEmpty() && url.fragment == null)
    return url.toString()
}

fun List<Title>.filterBy(query: String, category: String?) = filter {
    (category == null || it.category == category) && it.name.contains(query.trim(), ignoreCase = true)
}

fun resumePoint(position: Long, duration: Long): Long =
    if (duration > 0 && position >= duration - minOf(duration / 10, 5000L)) 0
    else position.coerceAtLeast(0)
