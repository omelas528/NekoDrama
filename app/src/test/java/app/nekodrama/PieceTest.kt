package app.nekodrama

import java.io.IOException
import okio.ByteString.Companion.toByteString
import org.junit.Assert.*
import org.junit.Test

class PieceTest {
    private val bytes = "abcdefghi".toByteArray()
    private fun read(start: Long, count: Int) = bytes.copyOfRange(start.toInt(), start.toInt() + count)
    private val file = VideoEntry("sample.mp4", "test", 0, 9, 4, true) {
        read(4L * it, if (it == 2) 1 else 4).toByteString().sha1().hex()
    }

    @Test fun seekAndEvict() {
        val pieces = VerifiedPieces(file, 8)
        assertArrayEquals(read(4,4), pieces.piece(7, ::read))
        pieces.piece(0, ::read)
        pieces.piece(5) { _, _ -> error("cache miss") }
        assertArrayEquals(read(8,1), pieces.piece(8, ::read))
        assertEquals(5L, pieces.used)
        pieces.piece(4) { _, _ -> error("evicted most recent") }
        pieces.clear()
        assertEquals(0L, pieces.used)
        assertThrows(IllegalArgumentException::class.java) { pieces.piece(9, ::read) }
    }

    @Test fun rejectCorruption() {
        val pieces = VerifiedPieces(file, 4)
        for (size in listOf(3,4)) {
            assertThrows(IOException::class.java) { pieces.piece(0) { _, _ -> ByteArray(size) } }
            assertEquals(0L, pieces.used)
        }
    }

    @Test fun parseLocalMetadata() {
        val hash = bytes.toByteString().sha1()
        val info = "d6:lengthi9e4:name10:sample.mp412:piece lengthi16384e6:pieces20:".toByteArray() +
            hash.toByteArray() + "e".toByteArray()
        val id = info.toByteString().sha1().hex()
        val metadata = "d4:info".toByteArray() + info + "e".toByteArray()
        assertEquals(id, TorrentParser.magnet("magnet:?xt=urn:btih:$id"))
        val entry = TorrentParser.read(metadata, id).single()
        assertTrue(entry.playable)
        assertEquals(hash.hex(), entry.digest(0))
        assertThrows(IllegalArgumentException::class.java) { TorrentParser.read(metadata, "0".repeat(40)) }
    }
}
