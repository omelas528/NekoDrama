package app.nekodrama

import org.junit.Assert.*
import org.junit.Test

class CatalogTest {
    private val video = "https://example.org/test.mp4"
    private fun make(url: String = video, genre: String = "GL", sub: String = "") =
        Direct.create("  Spring  ", url, genre, sub)

    @Test fun supportedFormats() {
        for (ext in listOf("mp4", "MKV", "m3u8", "mpd")) {
            val link = "https://example.org/movie.$ext?version=3"
            assertEquals(link, make(link).url)
        }
    }
    @Test fun rejectsInsecureLinks() {
        for (url in listOf("http://example.org/a.mp4", "file:///test.mkv", "https://user:pass@example.org/a.mp4",
            "javascript:alert(1)", "https://example.org/watch", "https://example.org/test.mp4#fragment")) {
            assertThrows(IllegalArgumentException::class.java) { make(url) }
        }
    }
    @Test fun captions() {
        for (ext in listOf("srt", "vtt")) {
            val link = "https://example.org/test.$ext"
            assertEquals(link, make(sub = link).subtitle)
        }
        assertThrows(IllegalArgumentException::class.java) { make(sub = "http://example.org/a.vtt") }
        assertThrows(IllegalArgumentException::class.java) { make(sub = video) }
    }
    @Test fun rejectsInvalidMetadata() {
        assertThrows(IllegalArgumentException::class.java) { make(genre = SAMPLE) }
        assertThrows(IllegalArgumentException::class.java) { Direct.create(" ", video, "BL", "") }
    }
    @Test fun filtersByGenreAndName() {
        val rows = genres.map { make(genre = it) }
        assertEquals(3, rows.filterBy(" SPR ", null).size)
        genres.forEach { assertEquals(it, rows.filterBy("", it).single().category) }
        assertTrue(rows.filterBy("winter", null).isEmpty())
    }
    @Test fun samplesKeepStateAndStaySeparate() {
        val first = Samples.titles(emptyList()).first().copy(position = 100, saved = true)
        val rows = listOf(first, make())
        assertEquals(first, Samples.titles(rows).first())
        assertEquals(listOf(make()), Direct.titles(rows))
        assertTrue(Samples.titles(rows).all { secureUrl(it.url) == it.url })
    }
    @Test fun progressBounds() {
        assertEquals(0L, resumePoint(-10, 30000))
        assertEquals(12000L, resumePoint(12000, 30000))
        assertEquals(0L, resumePoint(96000, 100000))
        assertEquals(1000L, resumePoint(1000, 4000))
        assertEquals(0L, resumePoint(4000, 4000))
    }
}
