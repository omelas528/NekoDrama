package app.nekodrama

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.*
import coil.compose.AsyncImage
import kotlinx.coroutines.*
import okhttp3.Request
import okio.ByteString.Companion.encodeUtf8
import java.io.File

val picture = stringPreferencesKey("avatar")
val avatarTint = intPreferencesKey("avatarTint")
@Composable
fun Avatar(prefs: Preferences, modifier: Modifier) {
    val uri = prefs[picture]
    val colors = listOf(pink, lavender, androidx.compose.ui.graphics.Color(0xff94e2d5))
    AsyncImage(model = uri ?: R.drawable.brand, contentDescription = "Profile picture",
        error = androidx.compose.ui.res.painterResource(R.drawable.brand),
        modifier = modifier.clip(CircleShape).background(colors[choice(prefs[avatarTint],3)].copy(.25f)),
        contentScale = ContentScale.Crop)
}

@Composable
fun Profile(store: Store, prefs: Preferences, settings: () -> Unit) {
    val context = LocalContext.current
    var message by remember { mutableStateOf("") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) try {
            require(uri.scheme == "content")
            context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            store.photo(uri.toString())
        } catch (_: Exception) { message = "Choose an image from a local document provider." }
    }
    Avatar(prefs, Modifier.size(100.dp))
    var name by remember(prefs[profileName]) { mutableStateOf(prefs[profileName].orEmpty()) }
    OutlinedTextField(name, { name = it.take(40) }, singleLine = true, label = { Text("Profile name") })
    if (name != prefs[profileName].orEmpty()) Action("Save name") { store.name(name) }
    if (prefs[picture] != null) Action("Remove picture") { store.photo(null) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Action("Choose picture") {
            try { picker.launch(arrayOf("image/*")) }
            catch (_: android.content.ActivityNotFoundException) { message = "No file picker installed. Choose a cat colour instead." }
        }
        Action("Cat colour") { store.photo(null); store.number(avatarTint, ((prefs[avatarTint] ?: 0)+1)%3) }
    }
    if (message.isNotBlank()) Text(message)
    Action("Settings   ›", true, Modifier.fillMaxWidth(), settings)
    Text("Appearance, Home, extensions, playback and diagnostics", color = quiet)
}

fun downloadable(item: Title) = item.category in genres &&
    item.url.substringBefore('?').substringAfterLast('.').lowercase() in listOf("mp4","mkv")

fun Context.offline(item: Title) = File(noBackupFilesDir,
    item.url.encodeUtf8().sha256().hex() + "." + item.url.substringBefore('?').substringAfterLast('.').lowercase().takeIf { it in listOf("mp4","mkv") })
fun Context.caption(item: Title) = File(offline(item).path + ".caption")

fun downloadPath(prefs: Preferences): PathType? = when {
    prefs[vpnOnly] == true || prefs[gateway] == true -> PathType.VPN
    prefs[onlyUnmetered] == 1 -> PathType.Default
    else -> null
}

class Downloads(private val context: Context, private val scope: CoroutineScope) {
    var current by mutableStateOf<String?>(null)
    var status by mutableStateOf("")
    var revision by mutableIntStateOf(0)
    private var job: Job? = null
    init {
        context.noBackupFilesDir.listFiles()?.filter { it.name.endsWith(".neko-part") }?.forEach { it.delete() }
    }
    @Volatile private var activeCall: okhttp3.Call? = null
    var paused by mutableStateOf(false)
        private set
    fun cancel() {
        job?.cancel()
        activeCall?.cancel()
    }
    fun togglePause() { paused = !paused }
    fun remove(item: Title) {
        if (current == item.url) return
        context.offline(item).delete()
        context.caption(item).delete()
        revision++
    }
    fun start(item: Title, prefs: Preferences) {
        if (current != null || !downloadable(item)) return
        current = item.url
        status = "Connecting…"
        job = scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    // The subtitle and video share a single route snapshot and terminal latch.
                    val guard = downloadPath(prefs)?.let {
                        RouteGuard(context, it, prefs[onlyUnmetered] == 1 ||
                            (prefs[gateway] == true && prefs[wifiOnly] != false))
                    }
                    if (item.subtitle.isNotBlank()) fetch(item.subtitle, context.caption(item), true, guard)
                    fetch(item.url, context.offline(item), false, guard)
                }
                status = "Available offline"
            } catch (e: CancellationException) { status = "Cancelled"; throw e }
            catch (_: Exception) { status = "Download failed. Check VPN settings, free space and the direct HTTPS link." }
            finally {
                if (!context.offline(item).exists()) context.caption(item).delete()
                paused = false
                activeCall = null
                current = null
                revision++
            }
        }
    }
    private suspend fun fetch(url: String, target: File, sub: Boolean, guard: RouteGuard?) {
        val address = publicUrl(url)
        val client = mediaClient(setOf(address.host))
        val route = guard?.client(client, true) ?: client
        val call = route.newCall(Request.Builder().url(address).build())
        activeCall = call
        val part = File(target.path + ".neko-part")
        try {
            currentCoroutineContext().ensureActive()
            call.execute().use { response ->
                require(response.code == 200)
                val body = requireNotNull(response.body)
                val length = body.contentLength()
                val limit = if (sub) 8L * 1048576 else target.parentFile!!.usableSpace - 128L * 1048576
                require(length <= limit && limit > 0)
                val input = body.byteStream()
                val buf = ByteArray(65536)
                var total = 0L
                part.outputStream().use { output ->
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        while (paused) {
                            check(!call.isCanceled())
                            delay(100)
                        }
                        val n = input.read(buf)
                        if (n == -1) break
                        total += n
                        require(total <= limit)
                        output.write(buf,0,n)
                        if (total % 1048576 < n) withContext(Dispatchers.Main) {
                            status = "${total / 1048576} MiB" + if (length > 0) " · ${total*100/length}%" else ""
                        }
                    }
                }
                require(total > 0 && (length < 0 || total == length))
                if (!sub) {
                    val header = part.inputStream().use { it.readBytesPrefix() }
                    require(videoHeader(header))
                }
                currentCoroutineContext().ensureActive()
                check(part.renameTo(target))
            }
        } finally { part.delete() }
    }
}

private fun java.io.InputStream.readBytesPrefix(): ByteArray = ByteArray(12).also { java.io.DataInputStream(this).readFully(it) }
fun videoHeader(b: ByteArray) = b.size >= 12 && (String(b,4,4,Charsets.US_ASCII) in listOf("ftyp","moov","mdat","free") ||
    b.take(4).map { it.toInt() and 255 } == listOf(26,69,223,163))

@Composable
fun DownloadButton(item: Title, downloads: Downloads, prefs: Preferences) {
    if (!downloadable(item)) return
    val context = LocalContext.current
    val ready = remember(item.url, downloads.revision) { context.offline(item).isFile }
    var confirm by remember(item.url) { mutableStateOf(false) }
    when {
        ready -> Action(if (confirm) "Confirm delete download" else "Delete offline copy") {
            if (confirm) { downloads.remove(item); confirm = false } else confirm = true
        }
        downloads.current == item.url -> {
            Action(if (downloads.paused) "Resume transfer" else "Pause transfer") { downloads.togglePause() }
            Action("Cancel download") { downloads.cancel() }
            if (downloads.paused) Text("Paused in memory. If the connection closes, restart the download.")
        }
        downloads.current == null -> Action(if (confirm) "I have permission · Download" else "Download for offline viewing") {
            if (confirm) { downloads.start(item,prefs); confirm = false } else confirm = true
        }
    }
    if (confirm && !ready) Text("Only save files you have permission to download. Keep the app open until complete.", color = quiet)
    if (downloads.status.isNotBlank()) Text(downloads.status, color = quiet)
}
