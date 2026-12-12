package app.nekodrama

import android.app.Activity
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.media.AudioManager
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.media3.common.Player
import kotlin.math.roundToInt

@Composable
fun Gestures(activity: Activity, locked: Boolean, seek: Int, tap: () -> Unit,
    skip: (Int) -> Unit, feedback: (String) -> Unit) {
    val audio = remember { activity.getSystemService(AudioManager::class.java) }
    val window = activity.window
    val currentTap by rememberUpdatedState(tap)
    val currentSkip by rememberUpdatedState(skip)
    Box(Modifier.fillMaxSize().semantics {
        contentDescription = "Video"
        onClick("Toggle playback controls") { currentTap(); true }
    }.pointerInput(locked, seek) {
        detectTapGestures(onTap = { currentTap() }, onDoubleTap = {
            if (!locked) currentSkip(if (it.x < size.width / 2) -seek else seek)
        })
    }.pointerInput(locked) {
        if (locked) return@pointerInput
        var left = false
        var value = 0f
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        detectVerticalDragGestures(onDragStart = {
            left = it.x < size.width / 2
            value = if (left) window.attributes.screenBrightness.takeIf { it >= 0 }
                ?: (android.provider.Settings.System.getInt(activity.contentResolver,
                    android.provider.Settings.System.SCREEN_BRIGHTNESS, 128) / 255f)
                else audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max
        }) { change, delta ->
            change.consume()
            value = (value - delta / size.height).coerceIn(if (left) .03f else 0f, 1f)
            if (left) {
                window.attributes = window.attributes.apply { screenBrightness = value }
            } else {
                try {
                    audio.setStreamVolume(AudioManager.STREAM_MUSIC, (value * max).roundToInt(), 0)
                } catch (_: SecurityException) {
                    feedback("Volume controlled by device")
                    return@detectVerticalDragGestures
                }
            }
            feedback((if (left) "Brightness" else "Volume") + "  ${(value * 100).roundToInt()}%")
        }
    })
}

@Composable
fun BoxScope.Feedback(text: String) {
    Text(text, Modifier.align(Alignment.Center).background(base.copy(.94f), RoundedCornerShape(22.dp))
        .padding(18.dp, 10.dp), color = pink, fontWeight = FontWeight.Bold)
}

@Composable
private fun Control(label: String, modifier: Modifier = Modifier, primary: Boolean = false,
    onClick: () -> Unit) {
    var focus by remember { mutableStateOf(false) }
    val bg = when {
        focus -> Color.White
        primary -> pink
        else -> panel.copy(.88f)
    }
    Surface(modifier = modifier.heightIn(min = 48.dp).widthIn(min = 48.dp)
        .onFocusChanged { focus = it.isFocused }
        .semantics { contentDescription = label }
        .clickable(role = Role.Button, onClick = onClick), color = bg, contentColor = if (focus || primary) base else ink,
        shape = CircleShape, border = if (focus) BorderStroke(3.dp, pink) else null) {
        Box(Modifier.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
            when (label) {
                "Back" -> Icon(Icons.AutoMirrored.Filled.ArrowBack, null)
                "Play" -> Icon(Icons.Default.PlayArrow, null, Modifier.size(34.dp))
                "Pause" -> Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    repeat(2) { Spacer(Modifier.size(6.dp, 22.dp).background(LocalContentColor.current)) }
                }
                "Lock" -> Icon(Icons.Default.Lock, null)
                else -> Text(label, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            }
        }
    }
}

@Composable
fun PlayerChrome(item: Title, player: Player, state: Phase, tick: Long, tv: Boolean,
    locked: Boolean, seek: Int, focus: FocusRequester, resize: Int, drag: Long?,
    exit: () -> Unit, toggle: () -> Unit, skip: (Int) -> Unit, lock: () -> Unit,
    cycle: () -> Unit, panel: (String) -> Unit, scrub: (Long?) -> Unit) {
    val activity = LocalContext.current as Activity
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val overlay = base.copy(alpha = .94f)
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
        listOf(overlay, base.copy(.18f), base.copy(.2f), overlay)
    )).safeDrawingPadding().padding(horizontal = if (tv) 30.dp else 14.dp, vertical = 6.dp)) {
        if (locked) {
            Control("Unlock", Modifier.align(Alignment.TopEnd), true, lock)
            return@Box
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Control("Back", onClick = exit)
            Column(Modifier.weight(1f)) {
                Text(item.name, maxLines = 1, overflow = TextOverflow.Ellipsis, color = Color.White,
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(player.mediaMetadata.subtitle?.toString()?.takeIf { it.isNotBlank() } ?: item.category,
                    color = pink, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp)
            }
            if (!tv) {
                Control(if (landscape) "Portrait" else "Landscape") {
                    activity.requestedOrientation = if (landscape) ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                        else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                }
                Control("Lock", onClick = lock)
            }
        }
        val duration = remember(tick) { player.duration }
        val position = drag ?: remember(tick) { player.currentPosition }
        val buffer = remember(tick) { player.bufferedPosition }
        val seekable = duration > 0 && player.isCurrentMediaItemSeekable
        Column(Modifier.align(Alignment.Center).padding(bottom = 38.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (state == Phase.Failed) Text("Playback failed · " + player.playerError?.errorCodeName.orEmpty(),
                color = Color.White, maxLines = 2)
            Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (tv) 32.dp else 20.dp)) {
                if (seekable) Control("−$seek s") { skip(-seek) }
                val label = when (state) {
                    Phase.Finished -> "Replay"
                    Phase.Failed -> "Retry"
                    else -> if (player.playWhenReady) "Pause" else "Play"
                }
                Control(label, Modifier.focusRequester(focus).height(62.dp).widthIn(min = 62.dp), true, toggle)
                if (seekable) Control("+$seek s") { skip(seek) }
            }
        }
        Column(Modifier.align(Alignment.BottomCenter)) {
            Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(clock(position), color = Color.White, fontSize = 13.sp)
                Box(Modifier.weight(1f).height(48.dp), contentAlignment = Alignment.Center) {
                    if (seekable) {
                        LinearProgressIndicator(progress = { (buffer.toFloat() / duration).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp),
                            color = lavender, trackColor = Color.White.copy(.23f))
                        var pending by remember { mutableStateOf<Long?>(null) }
                        Slider(value = (position.toFloat() / duration).coerceIn(0f, 1f),
                            onValueChange = { pending = (it * duration).toLong(); scrub(pending) },
                            onValueChangeFinished = { pending?.let { player.seekTo(it) }; pending = null; scrub(null) },
                            modifier = Modifier.semantics { contentDescription = "Playback position" }
                                .focusProperties { canFocus = !tv },
                            colors = SliderDefaults.colors(inactiveTrackColor = Color.Transparent))
                    }
                }
                Text(clock(duration), color = Color.White, fontSize = 13.sp)
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                listOf("Quality", "Subtitles", "Audio", "Speed", "Statistics").forEach { name ->
                    Control(name) { panel(name) }
                }
                Control(listOf("Fit", "Fill", "Zoom")[resize], onClick = cycle)
            }
        }
    }
}
