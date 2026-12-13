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
}
