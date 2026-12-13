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




const val deviceTV = true
@Composable
fun DeviceLayout(page: Int, navigate: (Int) -> Unit, prefs: androidx.datastore.preferences.core.Preferences, content: @Composable () -> Unit) {
    val initial = remember { FocusRequester() }
    Row(Modifier.safeDrawingPadding().padding(16.dp)) {
        Column(Modifier.width(156.dp).background(panel, RoundedCornerShape(22.dp)).verticalScroll(rememberScrollState()).padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Spacer(Modifier.height(26.dp))
            tabs.forEachIndexed { index, name ->
                Action(name, page == index, Modifier.fillMaxWidth()
                    .then(if (index == page.coerceIn(0,3)) Modifier.focusRequester(initial) else Modifier)) { navigate(index) }
            }
        }
        Box(Modifier.weight(1f)) { content() }
    }
    LaunchedEffect(page) { initial.requestFocus() }
}

@Composable
fun Action(text: String, selected: Boolean, modifier: Modifier = Modifier, click: () -> Unit) {

    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(12.dp)
    val fill = if (focused) ink else if (selected) pink else panel
    val textColor = if (focused) base else if (selected) MaterialTheme.colorScheme.onPrimary else ink
    Box(modifier.onFocusChanged { focused = it.isFocused }
        .background(fill, shape)
        .border(2.dp, if (focused) pink else Color.Transparent, shape)
        .clickable(role = Role.Button, onClick = click)
        .heightIn(min = 44.dp).padding(horizontal = 14.dp, vertical = 9.dp),
        contentAlignment = Alignment.CenterStart) {
        Text(text, color = textColor, fontSize = 16.sp, lineHeight = 20.sp)
    }
}
