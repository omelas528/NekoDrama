package app.nekodrama

import androidx.datastore.preferences.core.*
import org.junit.Assert.*
import org.junit.Test

class RefinementTest {
    @Test fun homeOrderHonoursHiddenAndUnknownRows() {
        val p = mutablePreferencesOf(rowOrder to "GL|GL|unknown", homeKey("BL") to false)
        assertEquals(listOf("GL","Across Asia","Your streams","Extensions"), orderedRows(p))
        assertEquals(homeRows, orderedRows(emptyPreferences()))
    }
    @Test fun keyValidationNeverSavesBlank() {
        assertEquals("sample",credentialInput(" sample "))
        for (value in listOf(""," ","two words","a".repeat(513))) {
            assertThrows(IllegalArgumentException::class.java) { credentialInput(value) }
        }
    }
    @Test fun resetAndDiscardAreScoped() {
        val p = mutablePreferencesOf(themeKey to 3, vpnOnly to true, profileName to "Neko")
        val draft = Draft()
        draft.change(p,themeKey,2)
        assertEquals(3,p[themeKey])
        draft.discard()
        assertNull(draft.pending)
        draft.reset(p,"Appearance")
        mergeSection(p,draft.pending!!,"Appearance")
        assertNull(p[themeKey])
        assertEquals(true,p[vpnOnly])
        assertEquals("Neko",p[profileName])
    }
    @Test fun malformedFontsAreRejected() {
        for (size in listOf(0,20,100,4194305)) {
            assertThrows(IllegalArgumentException::class.java) { validateFont(ByteArray(size)) }
        }
    }
    @Test fun customShelfRoundTrip() {
        val row = CustomShelf("Favorites",Filters(regions=setOf("KR"),tags=setOf("Drama")),true)
        val p = mutablePreferencesOf(customRows to encodeShelves(listOf(row)))
        assertEquals(listOf(row), shelves(p))
        val next = mutablePreferencesOf()
        applyPortable(next, portableSettings(p))
        assertEquals(listOf(row), shelves(next))
    }
    @Test fun trackingPayloadNeverExpandsAnEpisodeIntoASeason() {
        val ep = Episode("Example",2020,3,4,"https://example.org/private")
        val write = TrackingWrite(Mutation.WATCH,"tt1234567","Test",ep)
        val season = write.payload().getJSONArray("shows").getJSONObject(0).getJSONArray("seasons").getJSONObject(0)
        assertEquals(3,season.getInt("number"))
        assertEquals(4,season.getJSONArray("episodes").getJSONObject(0).getInt("number"))
        assertFalse(write.payload().toString().contains("private"))
        assertThrows(IllegalArgumentException::class.java) { write.copy(episode=null).payload() }
        assertEquals(38,write.copy(action=Mutation.PAUSE,percent=38.0).payload().getInt("progress"))
        assertEquals(write.copy(action=Mutation.ADD).payload().toString(),write.copy(action=Mutation.REMOVE).payload().toString())
    }
}
