package app.nekodrama

import com.frostwire.jlibtorrent.AddTorrentParams
import com.frostwire.jlibtorrent.TorrentInfo
import java.io.IOException
import okio.ByteString.Companion.toByteString

// Deliberately no Session or SessionManager. Parsing never starts discovery, announces or web seeds.
object TorrentParser {
    fun magnet(raw:String):String {
        require(raw.length in 12..8192 && raw.startsWith("magnet:?"))
        val hashes=AddTorrentParams.parseMagnetUri(raw).getInfoHashes()
        return when {
            hashes.hasV1() -> hashes.getV1().toHex()
            hashes.hasV2() -> hashes.getV2().toHex()
            else -> error("Missing hash")
        }
    }
    fun read(bytes:ByteArray, expected:String?=null):List<VideoEntry> {
        require(bytes.size in 1..2097152)
        val info=TorrentInfo(bytes)
        require(info.isValid && info.numFiles() in 1..4096 && info.numPieces() in 1..100000)
        val v1=info.infoHashes().hasV1()
        val id=if(v1) info.infoHashV1().toHex() else info.infoHashV2().toHex()
        require(expected==null || expected==id || info.infoHashes().hasV2() && expected==info.infoHashV2().toHex())
        val files=info.files()
        val unit=info.pieceLength()
        require(unit>0)
        return (0 until files.numFiles()).mapNotNull { index ->
            val name=files.fileName(index).take(240)
            if(name.substringAfterLast('.').lowercase() !in listOf("mp4","mkv","webm","m4v","mov")) return@mapNotNull null
            val length=files.fileSize(index)
            val offset=files.fileOffset(index)
            val aligned=offset%unit==0L && ((offset+length)%unit==0L || offset+length==info.totalSize())
            val playable=v1 && aligned && unit<=8388608 && length>0
            VideoEntry(name,id,index,length,unit,playable) { piece ->
                check(playable)
                info.hashForPiece((offset/unit).toInt()+piece).toHex()
            }
        }
    }
}

data class VideoEntry(val name:String,val hash:String,val index:Int,val length:Long,val unit:Int,
    val playable:Boolean,val digest:(Int)->String)

// A seek reads the requested piece first. LRU eviction is by bytes, including short tail pieces.
class VerifiedPieces(val file:VideoEntry,private val budget:Long) {
    private val cache=LinkedHashMap<Int,ByteArray>(8,.75f,true)
    var used=0L
        private set
    init { require(file.playable && budget>=file.unit) }
    @Synchronized fun piece(position:Long,load:(Long,Int)->ByteArray):ByteArray {
        require(position in 0 until file.length)
        val i=(position/file.unit).toInt()
        cache[i]?.let { return it }
        val start=i.toLong()*file.unit
        val n=minOf(file.unit.toLong(),file.length-start).toInt()
        while(used+n>budget) used-=cache.remove(cache.keys.first())!!.size
        val data=load(start,n)
        if(data.size!=n || data.toByteString().sha1().hex()!=file.digest(i)) throw IOException("Piece mismatch")
        cache[i]=data
        used+=n
        return data
    }
    @Synchronized fun clear() { cache.clear(); used=0 }
}
