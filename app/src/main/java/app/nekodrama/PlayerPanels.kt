@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
package app.nekodrama

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.media3.common.*
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.datasource.*
import java.util.concurrent.atomic.AtomicLong

class Metrics : AnalyticsListener, TransferListener {
    var decoder: String? = null
    val bytes = AtomicLong()
    var renderedFps: Int? = null
    override fun onVideoDecoderInitialized(eventTime: AnalyticsListener.EventTime, decoderName: String,
        initializedTimestampMs: Long, initializationDurationMs: Long) { decoder = decoderName }
    override fun onVideoDecoderReleased(eventTime: AnalyticsListener.EventTime, decoderName: String) {
        if (decoder == decoderName) decoder = null
    }
    override fun onTransferInitializing(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) {}
    override fun onTransferStart(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) {}
    override fun onTransferEnd(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) {}
    override fun onBytesTransferred(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean, bytesTransferred: Int) {
        if (isNetwork) bytes.addAndGet(bytesTransferred.toLong())
    }
}

private fun stats(player: ExoPlayer, metrics: Metrics, kbps: Long?): List<Pair<String, String?>> {
    val f = player.videoFormat
    val size = player.videoSize
    val counters = player.videoDecoderCounters?.apply { ensureUpdated() }
    val transfer = when {
        f?.sampleMimeType == MimeTypes.VIDEO_DOLBY_VISION -> "Dolby Vision"
        f?.colorInfo?.colorTransfer == C.COLOR_TRANSFER_ST2084 -> "HDR · PQ"
        f?.colorInfo?.colorTransfer == C.COLOR_TRANSFER_HLG -> "HDR · HLG"
        f?.colorInfo?.colorTransfer == C.COLOR_TRANSFER_SDR -> "SDR"
        else -> null
    }
    return listOf(
        "Player measurements" to "",
        "Video output" to if (size.width > 0) "${size.width} × ${size.height}" else null,
        "Decoder" to metrics.decoder,
        "Rendered buffers · last second" to metrics.renderedFps?.let { "$it fps" },
        "Dropped frames" to counters?.droppedBufferCount?.toString(),
        "Buffered ahead" to "${player.totalBufferedDuration} ms",
        "Network intake · last second" to kbps?.let { "$it kb/s" },
        "Active format metadata" to "",
        "Codec" to (f?.codecs ?: f?.sampleMimeType),
        "Frame rate" to f?.frameRate?.takeIf { it > 0 }?.let { "$it fps" },
        "Declared bitrate" to f?.bitrate?.takeIf { it > 0 }?.let { "${it / 1000} kb/s" },
        "Source dynamic range" to transfer
    )
}

private fun choices(tracks: Tracks, type: Int) = buildList {
    tracks.groups.forEachIndexed { groupId, group ->
        if (group.type != type) return@forEachIndexed
        for (i in 0 until group.length) {
            if (!group.isTrackSupported(i)) continue
            val f = group.getTrackFormat(i)
            val label = if (type == C.TRACK_TYPE_VIDEO) {
                val size = if (f.height > 0) "${f.height}p" else "Video ${i + 1}"
                size + if (f.bitrate > 0) " · ${f.bitrate / 1000} kb/s" else ""
            } else trackLabel(f.language, f.label, "Track ${this.size + 1}")
            add(TrackChoice(groupId, i, label, group.isTrackSelected(i)))
        }
    }
}

@Composable
fun PlayerPanel(store: Store, prefs: androidx.datastore.preferences.core.Preferences, name: String, player: ExoPlayer, metrics: Metrics, rate: Long?, tick: Long,
    tv: Boolean, resize: Int, aspect: (Int) -> Unit, open: (String) -> Unit, close: () -> Unit) {
    val initial = remember { FocusRequester() }
    val nested = name != "Settings" && name != "Subtitles"
    val draft = remember(name) { Draft() }
    var confirm by remember(name) { mutableStateOf(false) }
    fun back() {
        if (draft.pending != null) confirm = true
        else if (nested) open("Settings") else close()
    }
    Dialog(onDismissRequest = { back() }) {
        CompositionLocalProvider(LocalTV provides tv) {
            Surface(shape = RoundedCornerShape(24.dp), color = base, contentColor = ink) {
                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, color = pink)
                        Action(if (nested) "Back" else "Done", modifier = Modifier.focusRequester(initial), click = ::back)
                    }
                    Column(Modifier.weight(1f, fill = false).verticalScroll(key(name) { rememberScrollState() }).padding(6.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        when (name) {
                            "Settings" -> {
                                listOf("Quality", "Audio", "Speed", "Subtitle appearance", "Playback options", "Statistics").forEach { section ->
                                    val summary = when (section) {
                                        "Speed" -> "${player.playbackParameters.speed}×"
                                        "Audio" -> player.audioFormat?.language ?: "Default"
                                        "Quality" -> if (player.trackSelectionParameters.overrides.values.none { it.type == C.TRACK_TYPE_VIDEO }) "Auto" else "Manual"
                                        else -> "›"
                                    }
                                    Action("$section   ·   $summary", modifier = Modifier.fillMaxWidth()) { open(section) }
                                }
                                Text("Aspect ratio", color = pink)
                                listOf("Fit", "Fill", "Zoom").forEachIndexed { i, label ->
                                    Action(label, resize == i, Modifier.fillMaxWidth()) { aspect(i); close() }
                                }
                            }
                            "Subtitle appearance" -> Settings(draft.pending ?: prefs, tv, store, "Subtitles", draft)
                            "Playback options" -> {
                                Text("Decoder and buffer changes apply to the next playback session.")
                                Option("Prefer hardware decoding", prefs[preferHardware] != 0) {
                                    store.number(preferHardware, if (it) 1 else 0)
                                }
                                if (tv) Option("Seamless refresh matching",prefs[matchFrames] != 0) {
                                    store.number(matchFrames, if (it) 1 else 0)
                                    player.setVideoChangeFrameRateStrategy(if (it) C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_ONLY_IF_SEAMLESS else C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_OFF)
                                }
                                Heading("Buffer for regular streams")
                                bufferNames.forEachIndexed { i, label ->
                                    Action(label, i == choice(prefs[bufferMode],bufferNames.size)) { store.number(bufferMode,i) }
                                }
                            }
                            "Statistics" -> {
                                val values = remember(tick) { stats(player, metrics, rate) }
                                values.forEach { (label, value) ->
                                    if (value == "") Text(label, color = pink, fontWeight = FontWeight.Bold)
                                    else {
                                        var focused by remember { mutableStateOf(false) }
                                        Column(Modifier.fillMaxWidth()
                                            .background(if (focused) panel else Color.Transparent)
                                            .onFocusChanged { focused = it.isFocused }
                                            .focusable(tv).padding(4.dp)) {
                                            Text(label, color = quiet, style = MaterialTheme.typography.labelLarge)
                                            Text(value ?: "Unavailable")
                                        }
                                    }
                                }
                                Text("Network traffic includes preloading and audio. It can reach zero while buffered video plays.",
                                    color = quiet, modifier = Modifier.focusable(tv))
                            }
                            "Speed" -> listOf(.5f, .75f, 1f, 1.25f, 1.5f, 1.75f, 2f).forEach {
                                Action("$it ×", player.playbackParameters.speed == it, Modifier.fillMaxWidth()) {
                                    player.setPlaybackSpeed(it)
                                    close()
                                }
                            }
                            else -> {
                                val type = when (name) {
                                    "Audio" -> C.TRACK_TYPE_AUDIO
                                    "Subtitles" -> C.TRACK_TYPE_TEXT
                                    else -> C.TRACK_TYPE_VIDEO
                                }
                                val tracks = remember(tick) { player.currentTracks }
                                val list = choices(tracks, type)
                                fun select(choice: TrackChoice?) {
                                    val group = choice?.let { tracks.groups[it.group] }
                                    if (group != null && player.currentTracks.groups.none { it.mediaTrackGroup == group.mediaTrackGroup }) return
                                    player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                                        .clearOverridesOfType(type)
                                        .setTrackTypeDisabled(type, choice.selectionDisablesTrack(type == C.TRACK_TYPE_TEXT))
                                        .apply {
                                            if (choice != null && group != null)
                                                setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, choice.index))
                                        }.build()
                                    close()
                                }
                                val auto = if (type == C.TRACK_TYPE_TEXT) list.none { it.selected }
                                    else player.trackSelectionParameters.overrides.values.none { it.type == type }
                                Action(if (type == C.TRACK_TYPE_TEXT) "Off" else "Automatic", auto,
                                    Modifier.fillMaxWidth()) { select(null) }
                                if (list.isEmpty()) Text("No supported tracks available.")
                                list.forEach { choice ->
                                    val selected = explicitTrack(auto, choice.selected)
                                    Action((if (selected) "✓  " else "") + choice.label, selected,
                                        Modifier.fillMaxWidth()) { select(choice) }
                                }
                            }
                        }
                    }
                }
            }
            if (confirm) AlertDialog(onDismissRequest = { confirm = false },
                title = { Text("Save subtitle changes?") },
                confirmButton = { Action("Save changes",true) {
                    draft.pending?.let { store.saveSection("Subtitles",it) }
                    draft.discard(); open("Settings")
                } },
                dismissButton = { Action("Discard changes") { draft.discard(); open("Settings") } })
            LaunchedEffect(name) { if (tv) initial.requestFocus() }
        }
    }
}
