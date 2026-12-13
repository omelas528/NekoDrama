package app.nekodrama

import android.content.Context
import android.os.Build
import android.hardware.display.DisplayManager
import android.media.MediaCodecList
import android.view.Display
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.*
import kotlinx.coroutines.*
import kotlin.math.roundToInt

val maxQuality=intPreferencesKey("max_height")
val defaultScale=intPreferencesKey("video_scale")
val preferHardware=intPreferencesKey("hardware_preference")
val matchFrames=intPreferencesKey("seamless")
val cacheBudget=intPreferencesKey("torrent_cache_mib")
val onlyUnmetered=intPreferencesKey("download_unmetered")
val previousAdvice=stringPreferencesKey("last_advice")
val settingsAllowed=listOf(bufferMode,maxQuality,defaultScale,preferHardware,matchFrames,cacheBudget,onlyUnmetered)

data class Advice(val key:Preferences.Key<Int>,val title:String,val default:Int,val target:Int,val why:String) {
    fun label(value:Int)=when(key) {
        maxQuality -> if(value==0) "Auto" else "Up to ${value}p"
        bufferMode -> bufferNames[choice(value,4)]
        defaultScale -> listOf("Fit","Fill","Zoom")[choice(value,3)]
        cacheBudget -> "$value MiB"
        else -> if(value==1) "On" else "Off"
    }
}
fun recommendations(ram:Long,free:Long,height:Int,limited:Boolean,tv:Boolean,hardware:Boolean):List<Advice> {
    val low=limited || ram<2048
    return listOf(
        Advice(maxQuality,"Adaptive quality",0,if(low) 720 else if(height>=1080) 1080 else 720,"Limit adaptive video on small displays or memory-constrained devices."),
        Advice(bufferMode,"Buffer",0,if(low) 1 else if(ram<4096) 2 else 0,"Balance memory pressure and playback stability."),
        Advice(defaultScale,"Scaling",0,0,"Fit preserves the whole video frame."),
        Advice(preferHardware,"Prefer hardware",1,1,if(hardware) "A hardware video decoder is advertised." else "Prefer hardware when available with software fallback."),
        Advice(matchFrames,"Seamless refresh matching",if(tv) 1 else 0,if(tv) 1 else 0,"Use seamless display changes on TV only."),
        Advice(cacheBudget,"Torrent cache limit",128,if(free<1024 || low) 32 else if(free<4096) 64 else 128,"Keep space available for the system and offline library."),
        Advice(onlyUnmetered,"Unmetered downloads",0,1,"Avoid large transfers on metered connections.")
    )
}
fun applyAdvice(p:MutablePreferences, choices: List<Advice>) {
    require(choices.isNotEmpty() && choices.all { it.key in settingsAllowed })
    p[previousAdvice]=choices.joinToString(",") { it.key.name+"="+(p[it.key]?.toString() ?: "") }
    choices.forEach { p[it.key]=it.target }
}
fun restoreAdvice(p:MutablePreferences) {
    val backup=p[previousAdvice] ?: return
    backup.split(",").forEach { entry ->
        val key=settingsAllowed.find { it.name==entry.substringBefore("=") } ?: return@forEach
        val value=entry.substringAfter("=").toIntOrNull()
        if(value==null) p.remove(key) else p[key]=value
    }
    p.remove(previousAdvice)
}

@Composable
fun DiagnosticCard(name:String,content:@Composable ()->Unit) {
    var open by remember { mutableStateOf(false) }
    Surface(shape=MaterialTheme.shapes.large,color=panel) {
        Column(Modifier.fillMaxWidth().padding(10.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
            Action(name + if(open) "   ▴" else "   ▾",modifier=Modifier.fillMaxWidth()) {open=!open}
            if(open) content()
        }
    }
}
private data class Report(val summary:String,val advanced:String,val advice:List<Advice>)
@Suppress("DEPRECATION")
private fun inspect(context:Context):Report {
    val am=context.getSystemService(android.app.ActivityManager::class.java)
    val memory=android.app.ActivityManager.MemoryInfo().also(am::getMemoryInfo)
    val ram=memory.totalMem/1048576
    val free=context.noBackupFilesDir.usableSpace/1048576
    val display=context.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
    val mode=display?.mode
    val hdr=if(Build.VERSION.SDK_INT>=24) display?.hdrCapabilities?.supportedHdrTypes?.map {
        when(it){1->"Dolby Vision";2->"HDR10";3->"HLG";4->"HDR10+";else->"Other"}
    }.orEmpty().distinct() else emptyList()
    val codecs=MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.filterNot { it.isEncoder }
    val hardware=if(Build.VERSION.SDK_INT>=29) codecs.filter { it.isHardwareAccelerated }.flatMap { it.supportedTypes.toList() }
        .filter { it.startsWith("video/") }.map { it.substringAfter("/") }.distinct() else emptyList()
    val sizes=listOf(854 to 480,1280 to 720,1920 to 1080,3840 to 2160).filter { (w,h) ->
        codecs.any { c -> c.supportedTypes.any { mime -> mime.startsWith("video/") &&
            runCatching { c.getCapabilitiesForType(mime).videoCapabilities?.isSizeSupported(w,h)==true }.getOrDefault(false) } }
    }
    val summary=buildString {
        appendLine("${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE}")
        appendLine("$ram MiB RAM · $free MiB free")
        if(mode!=null) appendLine("${mode.physicalWidth} × ${mode.physicalHeight} · up to ${display.supportedModes.maxOf { it.refreshRate }.roundToInt()} Hz")
        appendLine("Decoder sizes · "+sizes.joinToString { "${it.second}p" }.ifEmpty { "Unknown" })
        appendLine("Hardware · "+hardware.joinToString().ifEmpty { "Not reported" })
        appendLine("HDR · "+hdr.joinToString().ifEmpty { "Not reported" })
        append("Advertised only. Preserve source range and let Android negotiate HDR.")
    }
    return Report(summary,advancedSpecs(context),recommendations(ram,free,mode?.let { minOf(it.physicalWidth,it.physicalHeight) } ?: 0,
        am.isLowRamDevice || memory.lowMemory,deviceTV,hardware.isNotEmpty()))
}

@Composable
fun DeviceCard(prefs: Preferences,store: Store) {
    val context=LocalContext.current
    var report by remember { mutableStateOf<Report?>(null) }
    var failed by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Set<Advice>>(emptySet()) }
    LaunchedEffect(Unit) {
        report=withContext(Dispatchers.Default) { runCatching { inspect(context) }.getOrNull() }
        failed=report==null
        selected=report?.advice.orEmpty().filter { (prefs[it.key] ?: it.default)!=it.target }.toSet()
    }
    val r=report
    if(r==null) { Text(if(failed) "Device report unavailable" else "Reading capabilities…"); return }
    Text(r.summary)
    DiagnosticCard("Advanced specifications") { Text(r.advanced) }
    Heading("Recommended settings")
    r.advice.forEach { a ->
        val current=prefs[a.key] ?: a.default
        Option("${a.title} · ${a.label(current)} → ${a.label(a.target)}",a in selected) {
            selected=if(it) selected+a else selected-a
        }
        Text(a.why,color=quiet,style=MaterialTheme.typography.bodySmall)
    }
    var confirm by remember { mutableStateOf(false) }
    if (selected.isNotEmpty()) Action("Apply recommended settings",true) { confirm = true }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false },
        title = { Text("Apply ${selected.size} recommendations?") },
        text = { Text("Only selected settings change. Advertised capabilities do not verify playback. VPN settings stay unchanged.") },
        confirmButton = { Action("Apply",true) { store.apply(selected.toList()); selected=emptySet(); confirm=false } },
        dismissButton = { Action("Cancel") { confirm=false } })
    if(prefs[previousAdvice]!=null) Action("Restore previous settings") { store.restore() }
}
