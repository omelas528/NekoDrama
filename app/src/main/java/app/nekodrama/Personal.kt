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
import coil.imageLoader
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.ui.BiasAlignment
import kotlinx.coroutines.*
import okhttp3.Request
import okio.ByteString.Companion.encodeUtf8
import java.io.File

val picture = stringPreferencesKey("avatar")
val cropX = intPreferencesKey("avatar_x")
val cropY = intPreferencesKey("avatar_y")
val avatarTint = intPreferencesKey("avatarTint")
@Composable
fun Avatar(prefs: Preferences, modifier: Modifier) {
    val uri = prefs[picture]
    val colors = listOf(pink, lavender, androidx.compose.ui.graphics.Color(0xff94e2d5))
    AsyncImage(model = uri ?: R.drawable.brand, contentDescription = "Profile picture",
        error = androidx.compose.ui.res.painterResource(R.drawable.brand),
        modifier = modifier.clip(CircleShape).background(colors[choice(prefs[avatarTint],3)].copy(.25f)),
        alignment = BiasAlignment((prefs[cropX] ?: 0).coerceIn(-100,100)/100f,
            (prefs[cropY] ?: 0).coerceIn(-100,100)/100f),
        contentScale = ContentScale.Crop)
}

@Composable
fun Profile(store: Store, prefs: Preferences, settings: () -> Unit) {
    val context = LocalContext.current
    var message by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && uri.scheme == "content") scope.launch {
            try {
                val photo = withContext(Dispatchers.IO) {
                    val request = coil.request.ImageRequest.Builder(context).data(uri)
                        .size(512,512).scale(coil.size.Scale.FIT).allowHardware(false)
                        .memoryCachePolicy(coil.request.CachePolicy.DISABLED)
                        .diskCachePolicy(coil.request.CachePolicy.DISABLED).build()
                    val result = context.imageLoader.execute(request) as coil.request.SuccessResult
                    val bitmap = result.drawable.toBitmap()
                    val file = File(context.filesDir,"avatar-${java.util.UUID.randomUUID()}.jpg")
                    file.outputStream().use { check(bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG,88,it)) }
                    Uri.fromFile(file).toString()
                }
                store.photo(photo)
                message = "Picture saved on this device"
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { message = "Could not open picture. Try a smaller local image." }
        }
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
    if (prefs[picture] != null) DiagnosticCard("Position photo") {
        for ((label,key) in listOf("Horizontal" to cropX,"Vertical" to cropY)) {
            var value by remember(key) { mutableFloatStateOf((prefs[key] ?: 0).toFloat()) }
            Text(label)
            Slider(value, { value = it }, valueRange = -100f..100f,
                onValueChangeFinished = { store.number(key, value.toInt()) })
        }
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

// A weak ETag cannot establish byte-for-byte identity across range requests.
fun strongTag(value: String?) = value?.takeIf { it.matches(Regex("\"[!#-~]{1,512}\"")) }

fun rangeMatches(header: String?, offset: Long, total: Long, length: Long): Boolean =
    offset in 1 until total && length == total - offset && header == "bytes $offset-${total-1}/$total"

private fun partial(target: File) = File(target.path + ".neko-part")
private fun validator(target: File) = File(target.path + ".neko-tag")
private fun clearPartial(target: File) {
    partial(target).delete()
    validator(target).delete()
}

class Downloads(private val context: Context, private val scope: CoroutineScope) {
    var current by mutableStateOf<String?>(null)
    var status by mutableStateOf("")
    var revision by mutableIntStateOf(0)
    private var job: Job? = null
    init {
        scope.launch(Dispatchers.IO) {
            val cutoff = System.currentTimeMillis() - 7L * 86400000
            context.noBackupFilesDir.listFiles()?.filter { it.name.endsWith(".neko-part") && it.lastModified() < cutoff }
                ?.forEach { part ->
                    val target = File(part.path.removeSuffix(".neko-part"))
                    if (current == null && part.lastModified() < cutoff) clearPartial(target)
                }
        }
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
        clearPartial(context.offline(item))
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
        val part = partial(target)
        val tagFile = validator(target)
        val saved = if (!sub && part.isFile && tagFile.length() in 1..600) tagFile.readLines() else emptyList()
        val tag = strongTag(saved.getOrNull(0))
        val expected = saved.getOrNull(1)?.toLongOrNull() ?: 0
        val offset = part.length().takeIf { tag != null && it in 1 until expected } ?: 0L
        val request = Request.Builder().url(address).header("Accept-Encoding","identity")
        if (offset > 0) request.header("Range","bytes=$offset-").header("If-Range",requireNotNull(tag))
        val call = route.newCall(request.build())
        activeCall = call
        var retain = offset > 0
        try {
            currentCoroutineContext().ensureActive()
            call.execute().use { response ->
                require(response.header("Content-Encoding","identity").equals("identity",true))
                val body = requireNotNull(response.body)
                val nextTag = strongTag(response.header("ETag"))
                val append = response.code == 206
                if (append) {
                    retain = false
                    require(tag != null && tag == nextTag &&
                        rangeMatches(response.header("Content-Range"),offset,expected,body.contentLength()))
                    retain = true
                } else {
                    if (response.code == 416) retain = false
                    require(response.code == 200)
                    retain = false
                    clearPartial(target)
                    require(!part.exists() && !tagFile.exists())
                }
                val length = if (append) expected else body.contentLength()
                val limit = if (sub) 8L * 1048576 else target.parentFile!!.usableSpace - 128L * 1048576
                require(body.contentLength() <= limit && limit > 0)
                val input = body.byteStream()
                val buf = ByteArray(65536)
                var total = if (append) offset else 0L
                if (!append && !sub && nextTag != null && length > 0) {
                    tagFile.writeText("$nextTag\n$length")
                    retain = true
                }
                val budget = total + limit
                java.io.FileOutputStream(part,append).use { output ->
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        while (paused) {
                            check(!call.isCanceled())
                            delay(100)
                        }
                        val n = input.read(buf)
                        if (n == -1) break
                        total += n
                        require(total <= budget && (length < 0 || total <= length))
                        output.write(buf,0,n)
                        if (total % 1048576 < n) withContext(Dispatchers.Main) {
                            status = "${total / 1048576} MiB" + if (length > 0) " · ${total*100/length}%" else ""
                        }
                    }
                }
                require(total > 0 && (length < 0 || total == length))
                retain = false
                if (!sub) {
                    val header = part.inputStream().use { it.readBytesPrefix() }
                    require(videoHeader(header))
                }
                currentCoroutineContext().ensureActive()
                check(part.renameTo(target))
            }
        } finally {
            if (!retain || !currentCoroutineContext().isActive) clearPartial(target)
        }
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
    val pending = remember(item.url, downloads.revision) { partial(context.offline(item)).length() > 0 }
    var confirm by remember(item.url) { mutableStateOf(false) }
    when {
        ready -> Action(if (confirm) "Confirm delete download" else "Delete offline copy") {
            if (confirm) { downloads.remove(item); confirm = false } else confirm = true
        }
        downloads.current == item.url -> {
            Action(if (downloads.paused) "Resume transfer" else "Pause transfer") { downloads.togglePause() }
            Action("Cancel download") { downloads.cancel() }
            if (downloads.paused) Text("Paused. Reopen this title after a disconnect to resume supported downloads.")
        }
        downloads.current == null -> Action(if (confirm) "I have permission · Download" else if (pending) "Resume interrupted download" else "Download for offline viewing") {
            if (confirm) { downloads.start(item,prefs); confirm = false } else confirm = true
        }
    }
    if (pending && !ready && downloads.current == null) Action("Discard partial file") { downloads.remove(item) }
    if (confirm && !ready) Text("Only save files you have permission to download. Keep the app open until complete.", color = quiet)
    if (downloads.status.isNotBlank()) Text(downloads.status, color = quiet)
}
