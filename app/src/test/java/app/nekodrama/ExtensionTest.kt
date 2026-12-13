package app.nekodrama

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.net.InetAddress
import java.sql.DriverManager

class ExtensionTest {
    private val raw = File("src/main/assets/repository.json").readText()

    @Test fun validReference() {
        val index = verifyIndex(raw)
        val p = index.packs.single()
        assertEquals(listOf("Tears of Steel"), p.search("tears"))
        assertTrue(p.streams(p.episodes("Tears of Steel").single()).single().endsWith(".mpd"))
        assertEquals(index, verifyIndex(raw, index.fingerprint))
        assertFalse(eligible(p, p, true))
        assertFalse(eligible(p, p.copy(version = 2), false))
        assertTrue(eligible(p, p.copy(version = 2), true))
    }

    @Test fun rejectTamperingAndChangedPin() {
        for (key in listOf("payload","key","sha256","signature","code")) {
            val changed = JSONObject(raw).put(key, "AAAA").toString()
            assertThrows(Exception::class.java) { verifyIndex(changed) }
        }
        assertThrows(SecurityException::class.java) { verifyIndex(raw, "wrong") }
        assertThrows(IllegalArgumentException::class.java) { verifyIndex("a".repeat(256001)) }
    }

    @Test fun rejectUntrustedDestinations() {
        for (address in listOf("file:///a", "http://example.org/", "https://127.0.0.1/", "https://localhost/",
            "https://a:b@example.org/", "https://host.local/", "https://example.org:8080/")) {
            assertThrows(IllegalArgumentException::class.java) { publicUrl(address) }
        }
        for (ip in listOf("127.0.0.1","192.168.1.1","169.254.169.254","::1","10.0.0.1","fc00::1"))
            assertFalse(publicAddress(InetAddress.getByName(ip)))
    }

    @Test fun migrateWithoutLosingHistory() {
        DriverManager.getConnection("jdbc:sqlite::memory:").use { db ->
            db.createStatement().use { sql ->
                sql.execute("CREATE TABLE Title (url TEXT PRIMARY KEY,name TEXT,category TEXT,subtitle TEXT,saved INTEGER,position INTEGER,duration INTEGER,updated INTEGER)")
                sql.execute("INSERT INTO Title VALUES ('url','Show','GL','',1,13000,95000,1)")
                upgradeSql.forEach { sql.execute(it) }
                cinemaSql.forEach { sql.execute(it) }
                sql.execute("INSERT INTO Watch VALUES (1,'{}')")
                sql.execute("INSERT INTO Repository VALUES ('x','pin')")
                sql.execute("INSERT INTO Installed VALUES ('id','x','doc',1)")
                val row = sql.executeQuery("SELECT * FROM Title")
                assertTrue(row.next())
                assertEquals(13000, row.getInt("position"))
                assertEquals(0, row.getInt("hidden"))
                assertEquals(0, row.getInt("watched"))
                assertEquals(1, row.getInt("saved"))
            }
        }
    }
}
