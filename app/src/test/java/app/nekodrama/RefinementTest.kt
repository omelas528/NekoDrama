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
}
