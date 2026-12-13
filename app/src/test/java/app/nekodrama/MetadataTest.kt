package app.nekodrama

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class MetadataTest {
    private val show = Drama(JSONObject("""{"id":123,"name":"Night sky","premiered":"2020-01-01","original":"夜空"}"""))
    private val source = Episode("Night Sky", 2020, 1, 2, "https://example.com/stream.mp4")
    private fun match(item: Episode) = matchesSource(show, listOf("Starry Night"), 1, 2, item)

    @Test fun matchEpisodeAndStableId() {
        assertTrue(match(source.copy(tvmazeId = 123, title = "Translated")))
        assertFalse(match(source.copy(tvmazeId = 124)))
        assertFalse(match(source.copy(tvmazeId = 123, episode = 1)))
        assertFalse(match(source.copy(season = 2)))
    }

    @Test fun exactNormalizedAliasesAndYear() {
        assertTrue(match(source))
        assertTrue(match(source.copy(title = "Starry-night")))
        assertTrue(match(source.copy(title = "夜空")))
        assertFalse(match(source.copy(title = "Night")))
        assertFalse(match(source.copy(year = 2019)))
    }

    @Test fun offlineCatalogue() {
        val list = JSONArray(File("src/main/assets/discover.json").readText()).objects().map(::Drama)
        assertEquals(list.size, list.distinctBy { it.id }.size)
        assertEquals(countries.keys, list.map { it.country }.toSet())
        assertTrue(list.any { it.category == "BL" })
        assertTrue(list.any { it.category == "GL" })
        assertTrue(list.all { it.original.isNotBlank() && it.link.startsWith("https://www.tvmaze.com/") })
        assertNull(artwork("https://example.org/image"))
    }
}
