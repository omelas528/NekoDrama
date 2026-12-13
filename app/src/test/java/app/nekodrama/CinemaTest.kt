package app.nekodrama

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class CinemaTest {
    private val ep = Episode("Story", 2022, 1, 2, "a", tvmazeId = 7)
    private val drama = Drama(JSONObject("""{"id":7,"name":"Story","countryCode":"TH","category":"BL",
        "genres":["Drama"],"premiered":"2022-03-15","status":"Ended","rating":{"average":8.1},"episodeCount":12}"""))
    private val other = Drama(JSONObject("""{"id":9,"name":"Other"}"""))
    private val pool = listOf(other, drama)

    @Test fun mostRecentEpisodeWinsWithoutDroppingOtherSeries() {
        val pack = Pack("a","One",1,emptySet(),listOf(ep, ep.copy(stream="b", episode=3), ep.copy(stream="c", tvmazeId=8)))
        val rows = pack.titles(emptyList()).mapIndexed { i, t -> t.copy(position=1000, updated=i.toLong()) }
        assertEquals(listOf("c","b"), watching(rows, listOf(pack)).map { it.url })
        assertEquals(3, watching(rows, emptyList()).size)
    }

    @Test fun adaptiveTracksNeverCheckMultipleRows() {
        assertFalse(explicitTrack(true, true))
        assertTrue(explicitTrack(false, true))
        assertFalse(explicitTrack(false, false))
    }
    @Test fun chooseSameSourceAndAvoidSkippedEpisodes() {
        val a = Pack("a","One",1,emptySet(),listOf(ep, ep.copy(stream="b",episode=3)))
        val b = Pack("b","Two",1,emptySet(),listOf(ep.copy(stream="c"),ep.copy(stream="d",episode=3)))
        val packs = listOf(b,a)
        val rows = packs.flatMap { it.titles(emptyList()) }
        val item = rows.single { it.url == "a" }
        assertEquals("b", sourcesFor(item,packs,rows,true).first().url)
        assertEquals("c", sourcesFor(item,packs,rows,false).single().url)
        assertFalse(ep.copy(episode=4).follows(ep))
        assertFalse(ep.copy(episode=3,tvmazeId=8).follows(ep))
        assertTrue(ep.copy(season=2,episode=1).follows(ep))
    }
    @Test fun retainHiddenResumeAndWatchedFlags() {
        val pack = Pack("a","One",1,emptySet(),listOf(ep))
        val row = pack.titles(emptyList()).single().copy(position=5000,hidden=true)
        assertEquals(row,pack.titles(listOf(row)).single())
        assertTrue(pack.titles(listOf(row.copy(watched=true))).single().watched)
    }
    @Test fun combineAndPersistFilters() {
        val f = Filters(setOf("KR","TH"),setOf("BL","GL"),setOf("Comedy","Drama"),"Ended",
            "2022","2022-03-15","8","10","12",true,"Newest")
        assertEquals(f,decodeFilters(f.encode()))
        assertEquals(listOf(drama),f.select(pool,listOf(ep)))
        assertTrue(f.select(pool,emptyList()).isEmpty())
        assertEquals(Filters(),decodeFilters("bad"))
    }
    @Test fun unknownMetadataAndBounds() {
        assertFalse(Filters(from="2023-02-29").valid)
        assertTrue(Filters(from="2024-02-29").valid)
        assertFalse(Filters(from="2024",until="2022").valid)
        assertFalse(Filters(min="20",max="2").valid)
        assertEquals(listOf(drama),Filters(max="12").select(pool,emptyList()))
        assertEquals(listOf(drama),Filters(rating="0").select(pool,emptyList()))
        assertEquals(drama,Filters(sort="Rating").select(pool,emptyList()).first())
    }
}
