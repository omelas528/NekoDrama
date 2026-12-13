package app.nekodrama

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.tv.material3.Button as TVButton
import androidx.tv.material3.ButtonDefaults as TVDefaults

val themeNames = listOf("Mocha", "AMOLED black", "Macchiato", "Frappé", "Latte")
val themeKey = androidx.datastore.preferences.core.intPreferencesKey("appearance")
private val shades = listOf(
    listOf(0x1e1e2e, 0x313244, 0xf5c2e7, 0xb4befe, 0xcdd6f4, 0xbac2de),
    listOf(0x000000, 0x181825, 0xf5c2e7, 0xcba6f7, 0xf5f5ff, 0xbac2de),
    listOf(0x24273a, 0x363a4f, 0xf5bde6, 0xb7bdf8, 0xcad3f5, 0xb8c0e0),
    listOf(0x303446, 0x414559, 0xf4b8e4, 0xbabbf1, 0xc6d0f5, 0xb5bfe2),
    listOf(0xeff1f5, 0xe6e9ef, 0x9b236e, 0x5648b7, 0x34364b, 0x55576b)
)
private val palettes = shades.mapIndexed { i, colors ->
    val c = colors.map { Color(it or 0xff000000.toInt()) }
    (if (i == 4) lightColorScheme() else darkColorScheme()).copy(primary = c[2], onPrimary = c[0],
        background = c[0], surface = c[0], onSurface = c[4], onBackground = c[4],
        secondaryContainer = c[2], onSecondaryContainer = c[0], surfaceVariant = c[1],
        onSurfaceVariant = c[5], secondary = c[3], surfaceContainer = c[1])
}
val base: Color @Composable get() = MaterialTheme.colorScheme.background
val panel: Color @Composable get() = MaterialTheme.colorScheme.surfaceVariant
val pink: Color @Composable get() = MaterialTheme.colorScheme.primary
val lavender: Color @Composable get() = MaterialTheme.colorScheme.secondary
val ink: Color @Composable get() = MaterialTheme.colorScheme.onSurface
val quiet: Color @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
val palette = palettes.first()
fun scheme(index: Int?) = palettes[choice(index, palettes.size)]
val LocalTV = compositionLocalOf { false }

@Composable
fun Action(text: String, modifier: Modifier = Modifier, click: () -> Unit) =
    Action(text, false, modifier, click)

@Composable
fun Action(text: String, selected: Boolean, modifier: Modifier = Modifier, click: () -> Unit) {
    if (LocalTV.current) {
        TVButton(onClick = click, modifier = modifier, colors = TVDefaults.colors(
            containerColor = if (selected) pink else panel,
            contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else ink,
            focusedContainerColor = ink, focusedContentColor = base
        )) { Text(text, color = androidx.tv.material3.LocalContentColor.current) }
    } else {
        Button(onClick = click, modifier = modifier.heightIn(min = 48.dp).padding(vertical = 4.dp),
            shape = RoundedCornerShape(13.dp), colors = ButtonDefaults.buttonColors(
            containerColor = if (selected) pink else panel, contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else ink
        ), contentPadding = PaddingValues(horizontal = 13.dp, vertical = 6.dp)) { Text(text) }
    }
}

@Composable
fun Heading(value: String) {
    Text(value, fontWeight = FontWeight.SemiBold, fontSize = if (LocalTV.current) 21.sp else 18.sp, letterSpacing = (-0.3).sp, modifier = Modifier.padding(top = 8.dp))
}

@Composable
fun FrameArt(seed: Int, modifier: Modifier) {
    val hue = listOf(pink, lavender, Color(0xff94e2d5), Color(0xfffab387))[seed.mod(4)]
    Canvas(modifier.clip(RoundedCornerShape(20.dp))) {
        val w = size.width
        val h = size.height
        drawRect(Brush.verticalGradient(listOf(Color(0xff45436c), hue)))
        repeat(22) {
            drawCircle(Color.White.copy(alpha = 0.65f), (1 + it % 2).dp.toPx() / 2,
                Offset(w * ((it * 37) % 101) / 101, h * ((it * 17) % 53) / 100))
        }
        drawCircle(Color(0xffffeddb), h * .2f, Offset(w * .75f, h * .38f))
        repeat(3) { layer ->
            val path = Path().apply {
                moveTo(0f, h)
                for (i in 0..40) {
                    val wave = kotlin.math.sin(i * .18 + layer * 2 + seed.mod(9)).toFloat()
                    lineTo(w * i / 40, h * (.62f + layer * .14f + .12f * wave))
                }
                lineTo(w, h)
                close()
            }
            drawPath(path, listOf(Color(0xff746491), Color(0xff444262), Color(0xff252638))[layer])
        }
        val x = w * .73f
        val y = h * .66f
        val r = h * .086f
        val dark = Color(0xff181825)
        drawCircle(dark, r, Offset(x, y))
        drawCircle(dark, r * 1.24f, Offset(x, y + r * 1.55f))
        for (side in listOf(-1, 1)) {
            drawPath(Path().apply {
                moveTo(x, y)
                lineTo(x + side * r, y)
                lineTo(x + side * r * .89f, y - r * 1.35f)
                close()
            }, dark)
        }
        drawPath(Path().apply {
            moveTo(x, y + r * 2.4f)
            cubicTo(x + r * 4, h, x + r * 2, y, x + r * 3.5f, y + r)
        }, dark, style = androidx.compose.ui.graphics.drawscope.Stroke(r * .45f, cap = StrokeCap.Round))
    }
}

@Composable
fun Tile(item: Title, hero: Boolean = false, expanded: Boolean = false, click: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(20.dp)
    val width = if (hero || expanded) Modifier.fillMaxWidth() else Modifier.width(if (LocalTV.current) 210.dp else 168.dp)
    Column(width.clip(shape).background(panel).border(if (focused) 3.dp else 0.dp,
        if (focused) pink else Color.Transparent, shape).onFocusChanged { focused = it.isFocused }
        .clickable(onClick = click).padding(5.dp)) {
        Box {
            FrameArt(item.name.hashCode(), Modifier.fillMaxWidth().height(if (hero) 164.dp else 100.dp))
            Text(if (item.category == SAMPLE) "SAMPLE" else if (item.category.startsWith(SIGNED)) "EXTENSION" else item.category,
                Modifier.padding(10.dp).background(base.copy(alpha = .86f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp), color = pink, fontSize = 11.sp)
        }
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(item.name, minLines = 2, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, fontWeight = FontWeight.Bold, lineHeight = if (hero) 30.sp else 22.sp, fontSize = if (hero) 24.sp else 16.sp)
            val minutes = item.position / 60000
            val seconds = (item.position / 1000 % 60).toString().padStart(2, '0')
            Text(if (item.watched) "✓ Watched" else if (item.position > 0) "Resume  ·  $minutes:$seconds" else
                "▶  " + item.url.substringBefore('?').substringAfterLast('.').uppercase().replace("M3U8", "HLS"),
                color = pink, fontSize = 13.sp)
            if (item.position > 0 && item.duration > 0) LinearProgressIndicator(
                progress = { (item.position.toFloat() / item.duration).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(4.dp), color = pink, trackColor = base)
            else Spacer(Modifier.height(4.dp))
        }
    }
}
