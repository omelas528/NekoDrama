package app.nekodrama

import android.content.Context
import android.hardware.display.DisplayManager
import android.media.MediaCodecList
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.SystemClock
import android.view.Display
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.*
import java.io.IOException
import java.util.Locale

fun throughput(bytes: Long, elapsedMs: Long): Double? =
    if (bytes <= 0 || elapsedMs <= 0) null else bytes * .008 / elapsedMs

fun bandwidthHint(mbps: Double): String {
    val budget = mbps * .7
    return when {
        budget >= 25 -> "Potential UHD at 25 Mb/s"
        budget >= 8 -> "Potential 1080p at 8 Mb/s"
        budget >= 4 -> "Potential 720p at 4 Mb/s"
        else -> "Prefer low bitrate or adaptive quality"
    }
}

private fun transport(context: Context): String {
    val cm = context.getSystemService(ConnectivityManager::class.java)
    val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return "Active transport unavailable"
    return buildList {
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) add("Wi-Fi")
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) add("Ethernet")
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) add("Cellular")
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) add("VPN reported")
        else add("VPN not reported by Android")
    }.joinToString(" · ")
}

private fun now() = SystemClock.elapsedRealtime()
private const val SPEED = "https://speed.cloudflare.com/__down?bytes="
private suspend fun speed(seconds: Int): String {
    val t = now()
    request(SPEED + "0") { require(it.source().exhausted()) }
    val latency = now() - t
    val start = now()
    val cap = 64L * 1024 * 1024
    val count = java.util.concurrent.atomic.AtomicLong()
    withTimeoutOrNull(seconds * 1000L) {
        while (count.get() < cap) {
            val before = count.get()
            request(SPEED + minOf(cap - before, 8_388_608)) { body ->
                val buffer = ByteArray(32 * 1024)
                val stream = body.byteStream()
                while (count.get() < cap && now() - start < seconds * 1000L) {
                    val n = stream.read(buffer, 0, minOf(buffer.size.toLong(), cap - count.get()).toInt())
                    if (n < 0) break
                    count.addAndGet(n.toLong())
                }
            }
            if (count.get() == before && now() - start < seconds * 1000L) throw IOException()
        }
    }
    val time = now() - start
    val rate = throughput(count.get(), time) ?: return "No data received. Retry with a longer test."
    return String.format(Locale.US, "%.2f Mb/s · %.2f MiB in %.2f s\nEmpty HTTPS GET · %d ms\n%s · 30%% headroom",
        rate, count.get() / 1048576.0, time / 1000.0, latency, bandwidthHint(rate))
}

@Suppress("DEPRECATION")
private fun device(context: Context) = buildString {
    val manager = context.getSystemService(android.app.ActivityManager::class.java)
    val memory = android.app.ActivityManager.MemoryInfo().also(manager::getMemoryInfo)
    val mib = memory.totalMem / 1048576
    appendLine("${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE}")
    appendLine("$mib MiB RAM · ${context.noBackupFilesDir.usableSpace / 1048576} MiB free")
    appendLine("Recommended buffer · " + bufferSuggestion(mib, manager.isLowRamDevice || memory.lowMemory))
    appendLine("Recommended quality · Automatic · allow adaptive bitrate")
    appendLine("Advertised capabilities only · actual playback depends on profile, display and source.")
    val display = context.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
    if (display != null) {
        val mode = display.mode
        appendLine("For manual quality, start at or below ${minOf(mode.physicalHeight, mode.physicalWidth)}p for the active display. Use Fit to preserve framing.")
    }
    display?.supportedModes?.distinctBy { Triple(it.physicalWidth, it.physicalHeight, it.refreshRate) }?.forEach {
        appendLine("${it.physicalWidth} × ${it.physicalHeight} · ${it.refreshRate} Hz")
    }
    if (Build.VERSION.SDK_INT >= 24) {
        val hdr = display?.hdrCapabilities?.supportedHdrTypes?.map {
            when (it) { 1 -> "Dolby Vision"; 2 -> "HDR10"; 3 -> "HLG"; 4 -> "HDR10+"; else -> "Other" }
        }
        appendLine("Display HDR · " + (hdr?.joinToString()?.ifEmpty { "None reported" } ?: "Unavailable"))
    } else appendLine("Display HDR unavailable")
    val codecs = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.filterNot { it.isEncoder }
    for ((mime, name) in mapOf("video/avc" to "H.264", "video/hevc" to "HEVC", "video/x-vnd.on2.vp9" to "VP9",
        "video/av01" to "AV1", "video/dolby-vision" to "Dolby Vision")) {
        val decoders = codecs.filter { mime in it.supportedTypes }
        appendLine("\n$name · ${decoders.size} decoders")
        for (codec in decoders) {
            val kind = if (Build.VERSION.SDK_INT < 29) "" else if (codec.isHardwareAccelerated) " · hardware" else " · software or other"
            appendLine(codec.name + kind)
            appendLine(runCatching {
                val video = requireNotNull(codec.getCapabilitiesForType(mime).videoCapabilities)
                val max = video.supportedWidths.upper
                val height = video.getSupportedHeightsFor(max).upper
                val uhd = if (video.isSizeSupported(3840,2160)) "UHD size advertised" else "UHD size not reported"
                "At maximum width · $max × $height · $uhd"
            }.getOrDefault("Size unavailable"))
        }
    }
}

private suspend fun health(context: Context, record: Installed, repo: Repository?): String {
    val start = now()
    var step = "Stored manifest"
    return try {
        val pin = requireNotNull(repo).fingerprint
        val local = withContext(Dispatchers.Default) { verifyIndex(record.document, pin).packs.single { it.id == record.id } }
        step = "v${local.version} · stored signature valid · API 1 · repository"
        val remote = loadIndex(context, record.origin, pin)
        val pack = remote.packs.find { it.id == record.id }
            ?: return "${local.name} · provider missing from repository · ${now() - start} ms"
        val repoTime = now() - start
        step = "${local.name} · v${local.version} · API 1 · signature valid · ${local.entries.size} entries · media"
        val change = when {
            pack.version < local.version -> "Older publisher version · keep the installed copy"
            pack.version == local.version && pack != local -> "Changed content at same version · contact publisher"
            pack.version > local.version -> "Update available in Extensions · ${(pack.hosts - local.hosts).size} new hosts"
            else -> "Up to date"
        }
        delay(600)
        val t = now()
        request(local.entries.first().stream) { if (it.source().exhausted()) throw IOException() }
        "${local.name} · v${local.version} (repository v${pack.version}) · API 1 compatible · signatures valid\n" +
            "$change · ${if (record.enabled) "Enabled" else "Disabled"}\n${local.entries.size} entries · repository ${repoTime} ms · first media byte ${now() - t} ms"
    } catch (e: CancellationException) { throw e }
    catch (e: Exception) { "${record.id} · $step · ${messageFor(e)} (${now() - start} ms)" }
}

@Composable
fun Diagnostics(store: Store) {
    val context = LocalContext.current
    val records by store.installed.collectAsStateWithLifecycle(initialValue = emptyList())
    val repos by store.repositories.collectAsStateWithLifecycle(initialValue = emptyList())
    var seconds by remember { mutableIntStateOf(5) }
    val scope = rememberCoroutineScope()
    var job by remember { mutableStateOf<Job?>(null) }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf("") }
    fun runTest(block: suspend () -> String) {
        if (busy) return
        busy = true
        result = "Checking…"
        job = scope.launch {
            try { result = block() }
            catch (e: CancellationException) { result = "Cancelled"; throw e }
            catch (e: Exception) { result = messageFor(e) }
            finally { busy = false }
        }
    }
    fun check(list: List<Installed>) = runTest {
        buildList {
            for (r in list) {
                if (isNotEmpty()) delay(750)
                add(health(context, r, repos.find { it.url == r.origin }))
            }
        }.joinToString("\n\n")
    }
    Heading("Diagnostics")
    Text("Cloudflare download test · up to 64 MiB plus overhead. Latency includes sending and completing one empty HTTPS GET, including connection setup when needed. Uses the active network.")
    if (busy) Action("Cancel check", true) { job?.cancel() }
    else {
        Action("Duration · $seconds s") { seconds = when (seconds) { 5 -> 10; 10 -> 15; else -> 5 } }
        Action("Start download test", true) { runTest { transport(context) + "\n" + speed(seconds) } }
        Action("Device specs & recommendations") { runTest { withContext(Dispatchers.Default) { device(context) } } }
        Text("Extension health · checks include disabled installations and contact each first media host.")
        if (records.isEmpty()) Text("No extensions installed.", color = quiet)
        else {
            Action("Check all extensions") { check(records) }
            records.forEach { record -> Action("Check · ${record.id}") { check(listOf(record)) } }
        }
    }
    if (result.isNotBlank()) Text(result, Modifier.padding(8.dp))
}

fun bufferSuggestion(mib: Long, constrained: Boolean) = when {
    constrained || mib < 2048 -> "Low · conserve memory"
    mib < 4096 -> "Balanced · moderate memory"
    else -> "Automatic · let Media3 manage buffering"
}
