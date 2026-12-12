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

val base = Color(0xff1e1e2e)
val panel = Color(0xff313244)
val pink = Color(0xfff5c2e7)
val lavender = Color(0xffb4befe)
val ink = Color(0xffcdd6f4)
val quiet = Color(0xffbac2de)
val palette = darkColorScheme(primary = pink, onPrimary = base, background = base,
    surface = base, onSurface = ink, onBackground = ink, secondaryContainer = pink,
    onSecondaryContainer = base, surfaceVariant = panel, onSurfaceVariant = quiet)
val LocalTV = compositionLocalOf { false }

@Composable
fun Action(text: String, selected: Boolean = false, modifier: Modifier = Modifier, click: () -> Unit) {
    if (LocalTV.current) {
        TVButton(onClick = click, modifier = modifier, colors = TVDefaults.colors(
            containerColor = if (selected) pink else panel,
            contentColor = if (selected) base else ink,
            focusedContainerColor = Color.White, focusedContentColor = base
        )) { Text(text, color = androidx.tv.material3.LocalContentColor.current) }
    } else {
        Button(onClick = click, modifier = modifier.heightIn(min = 48.dp), colors = ButtonDefaults.buttonColors(
            containerColor = if (selected) pink else panel, contentColor = if (selected) base else ink
        ), contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)) { Text(text) }
    }
}

@Composable
fun Heading(value: String) {
    Text(value, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, letterSpacing = (-0.3).sp, modifier = Modifier.padding(top = 8.dp))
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
            Text(if (item.category == SAMPLE) "SAMPLE" else item.category,
                Modifier.padding(10.dp).background(base.copy(alpha = .86f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp), color = pink, fontSize = 11.sp)
        }
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(item.name, maxLines = 2, fontWeight = FontWeight.Bold, lineHeight = if (hero) 30.sp else 22.sp, fontSize = if (hero) 24.sp else 16.sp)
            val minutes = item.position / 60000
            val seconds = (item.position / 1000 % 60).toString().padStart(2, '0')
            Text(if (item.position > 0) "Resume  ·  $minutes:$seconds" else
                "▶  " + item.url.substringBefore('?').substringAfterLast('.').uppercase().replace("M3U8", "HLS"),
                color = pink, fontSize = 13.sp)
            if (item.position > 0 && item.duration > 0) LinearProgressIndicator(
                progress = { item.position.toFloat() / item.duration }, modifier = Modifier.fillMaxWidth())
        }
    }
}
