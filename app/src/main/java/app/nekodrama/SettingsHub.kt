package app.nekodrama

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.datastore.preferences.core.*

val autoSource = booleanPreferencesKey("source_auto")
val accentKey = intPreferencesKey("accent")
val accents = listOf("Pink","Rosewater","Flamingo","Mauve","Red","Maroon","Peach","Yellow","Green","Teal","Sky","Sapphire","Blue","Lavender")
private val tones = listOf(
    "f5c2e7 f5e0dc f2cdcd cba6f7 f38ba8 eba0ac fab387 f9e2af a6e3a1 94e2d5 89dceb 74c7ec 89b4fa b4befe",
    "f5bde6 f4dbd6 f0c6c6 c6a0f6 ed8796 ee99a0 f5a97f eed49f a6da95 8bd5ca 91d7e3 7dc4e4 8aadf4 b7bdf8",
    "f4b8e4 f2d5cf eebebe ca9ee6 e78284 ea999c ef9f76 e5c890 a6d189 81c8be 99d1db 85c1dc 8caaee babbf1",
    "ea76cb dc8a78 dd7878 8839ef d20f39 e64553 fe640b df8e1d 40a02b 179299 04a5e5 209fb5 1e66f5 7287fd"
).map { row -> row.split(" ").map { Color(0xff000000L or it.toLong(16)) } }

fun accent(theme: Int?, index: Int?): Color =
    tones[(choice(theme,5)-1).coerceAtLeast(0)][choice(index,accents.size)]

fun appearance(prefs: Preferences): ColorScheme {
    val original = scheme(prefs[themeKey])
    val color = accent(prefs[themeKey],prefs[accentKey])
    val foreground = if (color.luminance() > .18f) Color.Black else Color.White
    return original.copy(primary = color, onPrimary = foreground, secondaryContainer = color, onSecondaryContainer = foreground)
}

private data class Section(val label: String, val info: String, val icon: ImageVector)
private val sections = listOf(
    listOf(Section("Appearance","Catppuccin palettes and accents",Icons.Default.Star),
        Section("Home","Layout, categories and BL priority", Icons.Default.Home)),
    listOf(Section("Extensions","Content providers and personal streams", Icons.Default.AddCircle),
        Section("Playback","Source selection, buffering and seeking",Icons.Default.PlayArrow),
        Section("Subtitles","Preview, language and styling",Icons.Default.Edit)),
    listOf(Section("Integrations","TMDB and MDBList API setup",Icons.Default.Settings),
        Section("Tracking","Import your MDBList watchlist",Icons.Default.Favorite)),
    listOf(Section("VPN & streaming","Media binding and torrent gateways",Icons.Default.Lock),
        Section("Diagnostics","Device, network and provider checks",Icons.Default.Search),
        Section("Storage","Manage playback progress",Icons.Default.Delete),
        Section("Device transfer","Pair, export or merge encrypted backups",Icons.Default.Settings),
        Section("About","Version and acknowledgements",Icons.Default.Info))
)

@Composable
fun SettingsHub(open: (String) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    Text("Settings", fontSize = 34.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 10.dp))
    OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
        shape = RoundedCornerShape(22.dp), placeholder = { Text("Search settings…") },
        colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = Color.Transparent,
            unfocusedContainerColor = panel, focusedContainerColor = panel),
        leadingIcon = { Icon(Icons.Default.Search,null) })
    val groups = sections.map { group -> group.filter { (it.label+" "+it.info).contains(query.trim(),true) } }
    if (groups.all { it.isEmpty() }) Text("No matching settings",color=quiet)
    groups.filter { it.isNotEmpty() }.forEach { group ->
        Column(Modifier.padding(top=5.dp).clip(RoundedCornerShape(24.dp)).background(panel)) {
            group.forEachIndexed { i, row ->
                if (i > 0) HorizontalDivider(Modifier.padding(start=66.dp), color=quiet.copy(.08f))
                var focus by remember { mutableStateOf(false) }
                Row(Modifier.fillMaxWidth().onFocusChanged { focus=it.isFocused }
                    .background(if (focus) pink.copy(.22f) else Color.Transparent)
                    .clickable { open(row.label) }.padding(horizontal=15.dp,vertical=13.dp),
                    verticalAlignment=Alignment.CenterVertically, horizontalArrangement=Arrangement.spacedBy(13.dp)) {
                    Box(Modifier.size(39.dp).background(pink.copy(.12f), RoundedCornerShape(13.dp)),contentAlignment=Alignment.Center) {
                        Icon(row.icon,null,tint=pink)
                    }
                    Column {
                        Text(row.label, fontWeight=FontWeight.Medium,fontSize=17.sp)
                        Text(row.info, color=quiet, fontSize=14.sp,lineHeight=19.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun PalettePicker(label: String, names: List<String>, key: Preferences.Key<Int>, prefs: Preferences, draft: Draft) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Action("$label    ·    ${names[choice(prefs[key],names.size)]}   ▾", modifier=Modifier.fillMaxWidth()) { expanded=true }
        DropdownMenu(expanded,{ expanded=false },modifier=Modifier.heightIn(max=320.dp)) {
            names.forEachIndexed { i,name ->
                DropdownMenuItem(text={ Text(name) },leadingIcon={
                    val tone = if (key==themeKey) scheme(i).background else accent(prefs[themeKey],i)
                    Box(Modifier.size(22.dp).background(tone,RoundedCornerShape(8.dp)).border(1.dp,quiet,RoundedCornerShape(8.dp)))
                },onClick={ draft.change(prefs,key,i); expanded=false })
            }
        }
    }
}

@Composable
fun SubtitlePreview(prefs: Preferences) {
    Box(Modifier.fillMaxWidth().height(156.dp)) {
        FrameArt(3,Modifier.fillMaxSize())
        val offset = listOf(12,25,38)[choice(prefs[captionPosition],3)] + (prefs[verticalShift] ?: 0)
        val size = (16f * captionScale(prefs[textScale])/100).sp
        Box(Modifier.align(Alignment.BottomCenter).padding(bottom=offset.dp)
            .background(Color(captionBackground(prefs))).padding(4.dp)) {
            val sample = "Asian dramas, without the drama."
            val family = androidx.compose.ui.text.font.FontFamily(captionFace(prefs))
            val edge = if (prefs[edgeColor] == 1) Color.White else Color.Black
            if (prefs[shadow] == true) Text(sample,Modifier.offset(2.dp,2.dp),color=edge,fontFamily=family,fontSize=size)
            else if (prefs[captionOutline]!=false) Text(sample, color=edge,fontFamily=family, fontSize=size,
                style=LocalTextStyle.current.copy(drawStyle=androidx.compose.ui.graphics.drawscope.Stroke(width=4f)))
            Text(sample,fontFamily=family,fontSize=size,color=listOf(Color.White,Color(0xfff9e2af),Color(0xfff5c2e7),Color(0xffa6e3a1))[choice(prefs[captionColor],4)])
        }
    }
}
