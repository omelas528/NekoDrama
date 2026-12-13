package app.nekodrama

import androidx.datastore.preferences.core.*
import org.junit.Assert.*
import org.junit.Test

class GuardTest {
    private val vpn = RouteIdentity(42,"tun0",true,true,setOf("10.0.0.1","fd00::1"),setOf("10.0.0.2"),setOf("::/0","0.0.0.0/0"))
    @Test fun lossIsTerminal() {
        for (change in listOf(null,vpn.copy(dns=emptySet()),vpn.copy(routes=emptySet()),vpn.copy(addresses=emptySet()),vpn.copy(handle=43),vpn.copy(iface="tun1"),vpn.copy(unmetered=false),
            vpn.copy(vpn=false),vpn.copy(dns=setOf("1.1.1.1")),vpn.copy(addresses=setOf("fd00::2")),
            vpn.copy(routes=setOf("::/0")),vpn.copy(routes=setOf("0.0.0.0/0")))) {
            val g=RouteLatch(vpn,PathType.VPN,true)
            assertTrue(g.accepts(vpn))
            assertFalse(g.accepts(change))
            assertFalse(g.accepts(vpn))
            assertTrue(RouteLatch(vpn,PathType.VPN,true).accepts(vpn))
        }
    }
    @Test fun noImplicitDirectOrDowngrade() {
        assertFalse(permitted(PathType.Direct,vpn,false))
        assertFalse(permitted(PathType.VPN,vpn.copy(vpn=false),false))
        assertFalse(permitted(PathType.VPN,null,false))
        assertTrue(permitted(PathType.Direct,vpn.copy(vpn=false),false))
        val m=Measurement(PathType.VPN,true,"VPN",1000000,1000,12,10,256)
        assertNull(difference(m,m.copy(path=PathType.Default)))
        assertEquals(-50.0,difference(m,m.copy(path=PathType.Direct,vpn=false,bytes=2000000))!!,.001)
    }
    @Test fun selectiveRestoreCannotWeakenVpn() {
        val p=mutablePreferencesOf(vpnOnly to true,bufferMode to 3,themeKey to 2)
        val rec=recommendations(1024,500,720,true,true,false)
        assertFalse(rec.any { it.key.name==vpnOnly.name })
        applyAdvice(p,rec.filter { it.key==bufferMode || it.key==cacheBudget })
        assertEquals(1,p[bufferMode])
        assertEquals(32,p[cacheBudget])
        assertNull(p[onlyUnmetered])
        p[themeKey]=4
        restoreAdvice(p)
        assertEquals(3,p[bufferMode])
        assertNull(p[cacheBudget])
        assertEquals(true,p[vpnOnly])
        assertEquals(4,p[themeKey])
    }
}
