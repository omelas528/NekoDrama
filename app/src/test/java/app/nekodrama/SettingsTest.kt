package app.nekodrama

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class SettingsTest {
    private val movie = Title("https://example.org/a.mp4","A","BL")
    @Test fun prioritiseResumeThenUnwatched() {
        val newer = movie.copy(position=6000,updated=3)
        assertEquals(newer,preferredSource(listOf(movie.copy(position=3000,updated=1),newer)))
        assertEquals(movie,preferredSource(listOf(newer.copy(watched=true),movie)))
        assertNull(preferredSource(emptyList()))
    }
    @Test fun vaultImportOnlyUsesValidStableIds() {
        val input = JSONObject("""{"shows":[{"imdb_id":"tt1234567"},{"ids":{"imdb":"tt1234567"}},
          {"ids":{"imdb":"tt12345678"}},{"imdb_id":"https://invalid.org/x"},{"imdb_id":null}]}""")
        assertEquals(listOf("tt1234567","tt12345678"),watchIds(input))
    }
    @Test fun vpnBindingPolicy() {
        assertTrue(requiresBinding(true,false,false))
        assertTrue(requiresBinding(false,true,true))
        assertFalse(requiresBinding(false,false,true))
        assertFalse(requiresBinding(false,true,false))
    }
    @Test fun eachPaletteHasFourteenDistinctAccents() {
        assertEquals(14,accents.size)
        for (i in 0..4) assertEquals(14,accents.indices.map { accent(i,it) }.distinct().size)
        assertEquals(accent(0,0),accent(null,100))
    }
}
