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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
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
        else -> panel.copy(.47f)
    }
    Surface(modifier = modifier.heightIn(min = 48.dp).widthIn(min = 48.dp)
        .onFocusChanged { focus = it.isFocused }
        .semantics { contentDescription = label }
        .clickable(role = Role.Button, onClick = onClick), color = bg, contentColor = if (focus || primary) base else ink,
        shape = CircleShape, border = if (focus) BorderStroke(3.dp, pink) else null) {
        Box(Modifier.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
            when (label) {
                "Settings" -> Icon(Icons.Default.Settings, null)
                "Back" -> Icon(Icons.AutoMirrored.Filled.ArrowBack, null)
                "Play" -> Icon(Icons.Default.PlayArrow, null, Modifier.size(34.dp))
                "Pause" -> Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    repeat(2) { Spacer(Modifier.size(6.dp, 22.dp).background(LocalContentColor.current)) }
                }
                "Quality", "Audio", "Statistics", "Speed", "Subtitles", "Portrait", "Landscape" -> {
                    val tint = LocalContentColor.current
                    Canvas(Modifier.size(22.dp)) {
                        val u = size.width / 24
                        val line = Stroke(2*u, cap = StrokeCap.Round)
                        fun segment(x: Int, y: Int, a: Int, b: Int) =
                            drawLine(tint, Offset(x*u,y*u), Offset(a*u,b*u),2*u, StrokeCap.Round)
                        when (label) {
                            "Audio", "Statistics" -> listOf(6,14,20,12,16).forEachIndexed { i,h ->
                                segment(4+i*4, if (label == "Audio") 12-h/2 else 22-h,
                                    4+i*4, if (label == "Audio") 12+h/2 else 22)
                            }
                            "Speed" -> { drawArc(tint, 145f, 250f, false, style = line); segment(12,13,18,6) }
                            "Quality" -> {
                                for (y in listOf(5,12,19)) {
                                    segment(2,y,22,y)
                                    drawCircle(tint,3*u,Offset(if (y==12) 16*u else 8*u,y*u))
                                }
                            }
                            else -> {
                                val portrait = label == "Portrait"
                                val pad = Offset(if (portrait) 6*u else 2*u, if (portrait) 2*u else 5*u)
                                drawRoundRect(tint, pad, androidx.compose.ui.geometry.Size(size.width-2*pad.x,size.height-2*pad.y),
                                    androidx.compose.ui.geometry.CornerRadius(2*u), style=line)
                                if (label == "Subtitles") { segment(6,12,10,12); segment(14,12,18,12); segment(6,15,18,15) }
                            }
                        }
                    }
                }
                "Lock" -> Icon(Icons.Default.Lock, null)
                else -> Text(label, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerChrome(item: Title, player: Player, state: Phase, tick: Long, tv: Boolean,
    locked: Boolean, seek: Int, focus: FocusRequester, nextEpisode: (() -> Unit)?, drag: Long?,
    exit: () -> Unit, toggle: () -> Unit, skip: (Int) -> Unit, lock: () -> Unit,
    panel: (String) -> Unit, scrub: (Long?) -> Unit) {
    val activity = LocalContext.current as Activity
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val overlay = Color.Black.copy(alpha = .65f)
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
        listOf(overlay, Color.Transparent, Color.Transparent, overlay)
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
            if (state == Phase.Failed) Text("Check source and VPN · " + player.playerError?.errorCodeName.orEmpty(),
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
                        var pending by remember { mutableStateOf<Long?>(null) }
                        Slider(value = (position.toFloat() / duration).coerceIn(0f, 1f),
                            onValueChange = { pending = (it * duration).toLong(); scrub(pending) },
                            onValueChangeFinished = { pending?.let { player.seekTo(it) }; pending = null; scrub(null) },
                            modifier = Modifier.semantics { contentDescription = "Playback position" }
                                .focusProperties { canFocus = !tv },
                            track = {
                                val played = (position.toFloat() / duration).coerceIn(0f, 1f)
                                val loaded = (buffer.toFloat() / duration).coerceIn(played, 1f)
                                val accent = pink
                                val cached = lavender
                                Canvas(Modifier.fillMaxWidth().height(4.dp)) {
                                    fun bar(end: Float, tint: Color) = drawLine(tint,
                                        Offset(0f, center.y), Offset(size.width*end, center.y), size.height, StrokeCap.Round)
                                    bar(1f, Color.White.copy(.24f))
                                    bar(loaded, cached)
                                    bar(played, accent)
                                }
                            },
                            thumb = { Box(Modifier.size(14.dp).background(pink, CircleShape)) })
                    }
                }
                Text(clock(duration), color = Color.White, fontSize = 13.sp)
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                listOf("Subtitles", "Settings").forEach { name ->
                    Control(name) { panel(name) }
                }
                if (state == Phase.Finished && nextEpisode != null) Control("Next episode", onClick = nextEpisode)
            }
        }
    }
}
