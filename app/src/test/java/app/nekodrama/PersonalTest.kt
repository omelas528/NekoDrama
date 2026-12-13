package app.nekodrama

import org.junit.Assert.*
import org.junit.Test

class PersonalTest {
    @Test fun protectedDownloadNeverSelectsDefaultRoute() {
        val prefs = androidx.datastore.preferences.core.mutablePreferencesOf()
        assertNull(downloadPath(prefs))
        prefs[onlyUnmetered] = 1
        assertEquals(PathType.Default, downloadPath(prefs))
        prefs[gateway] = true
        assertEquals(PathType.VPN, downloadPath(prefs))
        prefs[gateway] = false
        prefs[vpnOnly] = true
        assertEquals(PathType.VPN, downloadPath(prefs))
    }
    @Test fun personalDownloadsOnly() {
        val movie = Title("https://example.org/film.MKV?token=x", "Film", "GL")
        assertTrue(downloadable(movie))
        assertTrue(downloadable(movie.copy(url="https://example.org/a.mp4")))
        assertFalse(downloadable(movie.copy(category=SIGNED+"provider")))
        assertFalse(downloadable(movie.copy(category=SAMPLE)))
        assertFalse(downloadable(movie.copy(url="https://example.org/live.m3u8?file=x.mp4")))
        assertFalse(downloadable(movie.copy(url="https://example.org/dash.mpd")))
    }

    @Test fun rejectErrorPagesAndPartialHeaders() {
        assertFalse(videoHeader("<html>Not found</html>".toByteArray()))
        assertFalse(videoHeader(ByteArray(4)))
        assertTrue(videoHeader("0000ftypisom".toByteArray()))
        assertTrue(videoHeader(byteArrayOf(26,69,-33,-93) + ByteArray(8)))
    }

    @Test fun memoryAdviceRespectsLowMemorySignals() {
        assertTrue(bufferSuggestion(8192,true).startsWith("Low"))
        assertTrue(bufferSuggestion(1536,false).startsWith("Low"))
        assertTrue(bufferSuggestion(3072,false).startsWith("Balanced"))
        assertTrue(bufferSuggestion(8192,false).startsWith("Automatic"))
    }

    @Test fun requireExactRangesAndStrongValidators() {
        assertEquals("\"v1\"",strongTag("\"v1\""))
        assertNull(strongTag("W/\"v1\""))
        assertNull(strongTag("\"bad\nvalue\""))
        assertTrue(rangeMatches("bytes 10-99/100",10,100,90))
        assertFalse(rangeMatches("bytes 9-99/100",10,100,90))
        assertFalse(rangeMatches("bytes 10-99/100",10,100,89))
        assertFalse(rangeMatches("bytes 10-99/200",10,100,90))
        assertFalse(rangeMatches(null,0,100,100))
    }
}
