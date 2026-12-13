package app.nekodrama

import androidx.datastore.preferences.core.*
import org.junit.Assert.*
import org.junit.Test

class TransferTest {
    @Test fun authenticatedAndRandomized() {
        val key = transferKey()
        val plain = "fixture".toByteArray()
        val first = cryptTransfer(key,plain,true)
        assertFalse(first.contentEquals(cryptTransfer(key,plain,true)))
        assertArrayEquals(plain, cryptTransfer(key,first,false))
        assertThrows(Exception::class.java) { cryptTransfer(transferKey(),first,false) }
        first[13] = (first[13].toInt() xor 1).toByte()
        assertThrows(Exception::class.java) { cryptTransfer(key,first,false) }
    }
    @Test fun preserveDeviceSpecificState() {
        val p = mutablePreferencesOf(profileName to "Neko", vpnOnly to false, reduced to false, rowOrder to "GL|BL", themeKey to 4)
        val dest = mutablePreferencesOf(vpnOnly to true,reduced to true)
        applyPortable(dest, portableSettings(p))
        assertEquals("Neko",dest[profileName])
        assertEquals("GL|BL",dest[rowOrder])
        assertEquals(4,dest[themeKey])
        assertTrue(dest[vpnOnly]!!)
        assertTrue(dest[reduced]!!)
    }
    @Test fun newProgressWinsWithoutExportingLinks() {
        val local = Title("https://example.org/private.mp4", "A", "BL",updated=10)
        val remote = local.copy(position=32,duration=100,updated=12)
        val doc = snapshot(emptyPreferences(),listOf(remote),emptyList())
        assertFalse(doc.toString().contains("private.mp4"))
        val data = doc.getJSONObject("progress").getJSONObject(progressId(local))
        assertEquals(remote,mergeProgress(local,data))
        val newer = local.copy(updated=13)
        assertEquals(newer,mergeProgress(newer,data))
        assertEquals(remote,mergeProgress(remote,data))
    }
}
