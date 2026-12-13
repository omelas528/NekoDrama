package app.nekodrama

import android.os.Bundle
import androidx.compose.ui.res.painterResource
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import org.json.JSONArray
import org.json.JSONObject
import androidx.compose.ui.platform.LocalContext
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.datastore.preferences.core.emptyPreferences
import androidx.lifecycle.compose.collectAsStateWithLifecycle



const val deviceTV = false
@Composable
fun DeviceLayout(page: Int, navigate: (Int) -> Unit, prefs: androidx.datastore.preferences.core.Preferences, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
        Box(Modifier.weight(1f).fillMaxWidth().padding(bottom = 8.dp)) { content() }
        Row(Modifier.fillMaxWidth().background(panel).padding(vertical = 5.dp)) {
            tabs.forEachIndexed { index, name ->
                val tint by animateColorAsState(if (page == index) pink else quiet, tween(160), label = "tab")
                Column(Modifier.weight(1f).selectable(page == index, role = Role.Tab) { navigate(index) }
                    .heightIn(min = 56.dp), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center) {
                    if (index == 3) Avatar(prefs, Modifier.size(23.dp)) else Icon(icons[index], null, Modifier.size(22.dp), tint = tint)
                    Text(name, fontSize = 11.sp, maxLines = 1, color = tint, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
fun Action(text: String, selected: Boolean, modifier: Modifier = Modifier, click: () -> Unit) {

        Button(onClick = click, modifier = modifier.heightIn(min = 48.dp).padding(vertical = 4.dp),
            shape = RoundedCornerShape(13.dp), colors = ButtonDefaults.buttonColors(
            containerColor = if (selected) pink else panel, contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else ink
        ), contentPadding = PaddingValues(horizontal = 13.dp, vertical = 6.dp)) { Text(text) }
}
