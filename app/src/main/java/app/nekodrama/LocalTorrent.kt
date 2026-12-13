@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
package app.nekodrama

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.datastore.preferences.core.Preferences
import androidx.media3.common.C
import androidx.media3.datasource.*
import kotlinx.coroutines.*
import java.io.*
import java.nio.channels.FileChannel

class LocalTorrent(val uri:Uri,val pieces:VerifiedPieces) {
    val file get()=pieces.file
    val title get()=Title("local-piece://${file.hash}/${file.index}",file.name,"Verified local pieces")
}
private class LocalPicker: ActivityResultContracts.GetContent() {
    override fun createIntent(context:Context,input:String):Intent =
        super.createIntent(context,input).putExtra(Intent.EXTRA_LOCAL_ONLY,true)
}
private fun InputStream.metadata():ByteArray {
    val out=ByteArrayOutputStream()
    val block=ByteArray(16384)
    while(true) {
        val n=read(block)
        if(n<0) break
        require(out.size()+n<=2097152)
        out.write(block,0,n)
    }
    return out.toByteArray()
}

@Composable
fun TorrentImport(prefs:Preferences,store:Store,play:(LocalTorrent)->Unit) {
    Text("Torrent networking blocked. Native VPN isolation has not been verified. No peers, trackers, DHT, web seeds or uploads are started.",color=pink)
    if(Build.VERSION.SDK_INT<26) { Text("Offline inspection requires Android 8 or later.");return }
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var magnet by remember { mutableStateOf("") }
    var expected by remember { mutableStateOf<String?>(null) }
    var entries by remember { mutableStateOf<List<VideoEntry>>(emptyList()) }
    var selected by remember { mutableStateOf<VideoEntry?>(null) }
    var message by remember { mutableStateOf("") }
    val cap=prefs[cacheBudget] ?: 128
    var inspection by remember { mutableStateOf<Job?>(null) }
    fun inspect(block:suspend ()->String) {
        inspection?.cancel()
        message="Reading metadata…"
        inspection = scope.launch {
            try { message = block() }
            catch (e:CancellationException) { throw e }
            catch (_:LinkageError) { message="Native parser unavailable for this device." }
            catch (_:Exception) { message="Invalid, oversized or mismatched metadata." }
        }
    }
    val picker=rememberLauncherForActivityResult(LocalPicker()) { uri ->
        if(uri!=null && uri.scheme=="content") {
            entries=emptyList()
            val hash=expected
            inspect {
                val results = withContext(Dispatchers.IO) {
                    val bytes = requireNotNull(context.contentResolver.openInputStream(uri)).use { it.metadata() }
                    TorrentParser.read(bytes, hash)
                }
                entries=results
                "${results.size} video files · metadata only"
            }
        }
    }
    val video=rememberLauncherForActivityResult(LocalPicker()) { uri ->
        val entry=selected
        if(uri!=null && uri.scheme=="content" && entry!=null) {
            val budget=minOf(cap*1048576L,Runtime.getRuntime().maxMemory()/8)
            if(budget<entry.unit) message="Piece too large for the memory budget."
            else play(LocalTorrent(uri,VerifiedPieces(entry,budget)))
        }
    }
    OutlinedTextField(magnet,{ inspection?.cancel(); message=""; magnet=it.trim().take(8192); expected=null; entries=emptyList() },
        Modifier.fillMaxWidth(),label={Text("Magnet · local inspection")},singleLine=true,
        visualTransformation=androidx.compose.ui.text.input.PasswordVisualTransformation())
    if(magnet.isNotEmpty()) Action("Inspect magnet") {
        val link=magnet
        inspect { expected=withContext(Dispatchers.IO) { TorrentParser.magnet(link) }; "Hash accepted. Select the matching .torrent file for metadata." }
    }
    if(magnet.isEmpty() || expected!=null) Action("Open local .torrent") {
        runCatching { picker.launch("*/*") }.onFailure { message="Install a local file picker." }
    }
    if(message.isNotBlank()) Text(message)
    Text("Select a local copy of an authorised video to verify pieces as it plays. Shared boundary pieces and v2-only files support inspection only.",color=quiet)
    Action("Memory cache · up to $cap MiB") { store.number(cacheBudget,when(cap){32->64;64->128;else->32}) }
    entries.take(100).forEach { entry ->
        Text("${entry.name} · ${entry.length/1048576} MiB")
        if(entry.playable) Action("Select local video") {
            selected=entry
            runCatching { video.launch("*/*") }.onFailure { message="No file picker available." }
        }
    }
}

class PieceSource(private val context:Context,private val local:LocalTorrent): BaseDataSource(false) {
    private var input:InputStream?=null
    private var channel:FileChannel?=null
    private var position=0L
    private var remaining=0L
    private var started=false
    override fun getUri():Uri=local.uri
    override fun open(spec:DataSpec):Long {
        transferInitializing(spec)
        val fd=context.contentResolver.openFileDescriptor(local.uri,"r") ?: throw IOException()
        val stream=android.os.ParcelFileDescriptor.AutoCloseInputStream(fd)
        input=stream
        try {
            val source = stream.channel
            if (source.size() != local.file.length || spec.position > source.size()) throw IOException("Size mismatch")
            channel = source
        } catch (failure: Exception) {
            close()
            throw failure
        }
        position=spec.position
        remaining=local.file.length-position
        if(spec.length!=C.LENGTH_UNSET.toLong()) remaining=minOf(remaining,spec.length)
        started=true
        transferStarted(spec)
        return remaining
    }
    override fun read(target:ByteArray,offset:Int,length:Int):Int {
        if(length==0) return 0
        if(remaining<=0) return C.RESULT_END_OF_INPUT
        val data=local.pieces.piece(position) { start,n ->
            channel!!.position(start)
            ByteArray(n).also { DataInputStream(input!!).readFully(it) }
        }
        val skip=(position%local.file.unit).toInt()
        val n=minOf(length,data.size-skip,remaining.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
        data.copyInto(target,offset,skip,skip+n)
        position+=n
        remaining-=n
        bytesTransferred(n)
        return n
    }
    override fun close() {
        try { input?.close() } finally {
            input=null; channel=null
            if(started) { started=false; transferEnded() }
        }
    }
}
