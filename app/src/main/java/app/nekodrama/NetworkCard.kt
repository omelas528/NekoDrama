package app.nekodrama

import android.content.Context
import android.net.ConnectivityManager
import android.os.SystemClock
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import java.io.IOException
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

data class Measurement(val path: PathType,val vpn: Boolean,val transport: String,val bytes: Long,
    val elapsed: Long,val latency: Long,val seconds: Int,val cap: Int) {
    val rate = requireNotNull(throughput(bytes,elapsed))
}
fun difference(v: Measurement?, d: Measurement?): Double? =
    if (v?.path==PathType.VPN && v.vpn && d?.path==PathType.Direct && !d.vpn &&
        v.cap==d.cap && v.seconds==d.seconds) (v.rate/d.rate-1)*100 else null

private suspend fun measure(context: Context,path: PathType,seconds: Int,limit: Int): Measurement {
    val guard=RouteGuard(context,path)
    require(guard.valid())
    val label=transport(context)
    val client=guard.client(safeClient,true)
    val endpoint="https://speed.cloudflare.com/__down?bytes="
    fun time()=SystemClock.elapsedRealtime()
    val ping=time()
    request(endpoint+"0",client) { require(it.source().exhausted()) }
    val latency=time()-ping
    val start=time()
    val cap=limit*1048576L
    val bytes=AtomicLong()
    val buffer=ByteArray(65536)
    withTimeoutOrNull(seconds*1000L) {
        while (bytes.get()<cap) {
            val before=bytes.get()
            request(endpoint+minOf(cap-before,25000000),client) { body ->
                val input=body.byteStream()
                while (bytes.get()<cap && time()-start<seconds*1000L) {
                    val n=input.read(buffer,0,minOf(cap-bytes.get(),buffer.size.toLong()).toInt())
                    if (n<0) break
                    bytes.addAndGet(n.toLong())
                }
            }
            if (time()-start>=seconds*1000L) break
            if (bytes.get()==before) throw IOException()
        }
    }
    check(guard.valid())
    return Measurement(path,guard.original!!.vpn,label,bytes.get(),time()-start,latency,seconds,limit)
}

@Composable
fun NetworkCard() {
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var seconds by remember { mutableIntStateOf(10) }
    var cap by remember { mutableIntStateOf(256) }
    var task by remember { mutableStateOf<Job?>(null) }
    var message by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    val readings=remember(seconds,cap) { mutableStateMapOf<PathType,Measurement>() }
    fun test(path: PathType) {
        if (task!=null) return
        readings.remove(path)
        message="Testing $path…"
        task=scope.launch {
            try {
                readings[path]=withTimeout((seconds+15)*1000L) { measure(context,path,seconds,cap) }
                message=""
            } catch (_: TimeoutCancellationException) { message="Timed out" }
            catch (e: CancellationException) { message="Cancelled"; throw e }
            catch (_: Exception) { message="Route unavailable or changed, or endpoint failed. Direct tests require a non-VPN default network. VPN restrictions are respected." }
            finally { task=null }
        }
    }
    VpnStatus()
    Text("Cloudflare · latency includes setup and one empty HTTPS GET. Up to $cap MiB per run plus overhead. At 100 Mb/s expect about ${minOf(cap,seconds*12)} MiB.",color=quiet)
    if (task==null) {
        Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            Action("$seconds seconds") { seconds=when(seconds){5->10;10->20;else->5} }
            Action("$cap MiB cap") { cap=when(cap){64->256;256->512;512->1024;else->64} }
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            PathType.entries.forEach { path ->
                Action(path.name,modifier=Modifier.weight(1f)) { if(path==PathType.Direct) confirm=true else test(path) }
            }
        }
    } else Action("Cancel test") { task?.cancel() }
    if (confirm) AlertDialog(onDismissRequest={ confirm=false },title={ Text("Test outside a VPN?") },
        text={Text("Allow one direct Cloudflare test only if Android already uses a non-VPN default route. This reveals your network IP to Cloudflare.")},
        confirmButton={Action("Allow once"){confirm=false;test(PathType.Direct)}},
        dismissButton={Action("Cancel"){confirm=false}})
    if(message.isNotBlank()) Text(message)
    readings.values.sortedBy { it.path }.chunked(2).forEach { pair ->
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            pair.forEach { r ->
                Surface(Modifier.weight(1f),shape=MaterialTheme.shapes.medium,color=base) {
                    Column(Modifier.padding(10.dp)) {
                        Text("${r.path} · pinned",color=pink)
                        Text(r.transport,style=MaterialTheme.typography.bodySmall)
                        Text(String.format(Locale.US,"%.1f Mb/s\n%d ms · %.1f s\n%.1f MiB",r.rate,r.latency,r.elapsed/1000.0,r.bytes/1048576.0))
                        Text(String.format(Locale.US,"Budget %.1f Mb/s",r.rate*.7),color=quiet)
                        Text(bandwidthHint(r.rate),style=MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
    difference(readings[PathType.VPN],readings[PathType.Direct])?.let {
        Text(String.format(Locale.US,"VPN vs direct · %+.1f%% · separate runs",it),color=pink)
    }
}
