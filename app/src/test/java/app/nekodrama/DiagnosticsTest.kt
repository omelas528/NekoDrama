package app.nekodrama

import org.junit.Assert.*
import org.junit.Test

class DiagnosticsTest {
    @Test fun actualTransferAndUnknownCases() {
        assertEquals(8.0, throughput(1_000_000, 1000)!!, 0.001)
        assertNull(throughput(0, 1000))
        assertNull(throughput(1000, 0))
    }

    @Test fun headroom() {
        assertFalse("UHD" in bandwidthHint(30.0))
        assertTrue("UHD" in bandwidthHint(36.0))
    }

    @Test fun preferenceFallbacks() {
        assertEquals(0, choice(-1, bufferNames.size))
        assertEquals(0, choice(4, captionColors.size))
        assertNull(bufferWindows[0])
        assertTrue(bufferWindows.drop(1).all { it != null && it.first in 3000 until it.second })
    }

    @Test fun reportHidesAddresses() {
        assertFalse(messageFor(java.io.IOException("https://user:pass@private")).contains("private"))
    }
}
