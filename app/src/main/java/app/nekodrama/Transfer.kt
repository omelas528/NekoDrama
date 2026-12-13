package app.nekodrama

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.datastore.preferences.core.*
import java.security.SecureRandom
import java.util.Date
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.*
import okio.ByteString.Companion.decodeHex
import okio.ByteString.Companion.encodeUtf8
import okio.ByteString.Companion.toByteString
import org.json.JSONArray
import org.json.JSONObject

private const val slot = "manual_exchange_v1"
val lastMerge = longPreferencesKey("last_manual_merge")
private val portable = (sectionKeys.values.flatten() + listOf(profileName, avatarTint, cropX, cropY))
    .filterNot { it in listOf(reduced, autoLandscape, fontFile, bufferMode) }

fun transferKey(): String = ByteArray(16).also { SecureRandom().nextBytes(it) }.toByteString().hex()
fun cryptTransfer(key: String, data: ByteArray, encrypt: Boolean): ByteArray {
    require(key.matches(Regex("[a-f0-9]{32}")))
    require(data.size in 1..8388608)
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    val secret = SecretKeySpec(key.decodeHex().toByteArray(), "AES")
    if (encrypt) {
        require(data.size <= 8388608 - 28)
        cipher.init(Cipher.ENCRYPT_MODE, secret)
    } else {
        require(data.size > 28)
        cipher.init(Cipher.DECRYPT_MODE, secret, GCMParameterSpec(128, data, 0, 12))
    }
    cipher.updateAAD("NekoDrama transfer 1".toByteArray())
    return if (encrypt) cipher.iv + cipher.doFinal(data) else cipher.doFinal(data,12,data.size-12)
}

fun portableSettings(p: Preferences): JSONObject = JSONObject().apply {
    for (k in portable) {
        if (k == fontChoice && p[fontChoice] == 4) continue
        p[k]?.let { put(k.name, it) }
    }
}

fun applyPortable(p: MutablePreferences, values: JSONObject) {
    for (k in portable) {
        val v = values.opt(k.name) ?: continue
        when (k) {
            customRows -> { require(v is String && v.length <= 32768); p[customRows] = v }
            profileName, rowOrder -> p[stringPreferencesKey(k.name)] = (v as String).take(160)
            cropX, cropY -> { require(v is Int && v in -100..100); p[intPreferencesKey(k.name)] = v }
            themeKey, accentKey, avatarTint, rowLimit, posterSize, fontChoice, shadeAlpha,
            verticalShift, edgeColor, captionColor, captionPosition, textScale, seekSeconds -> {
                require(v is Int && v in -6..200)
                p[intPreferencesKey(k.name)] = v
            }
            else -> p[booleanPreferencesKey(k.name)] = v as Boolean
        }
    }
}

fun progressId(item: Title) = item.url.encodeUtf8().sha256().hex()
fun mergeProgress(local: Title, remote: JSONObject): Title {
    val stamp = remote.getLong("updated")
    if (stamp <= local.updated) return local
    val duration = remote.getLong("duration")
    val position = remote.getLong("position")
    require(duration >= 0 && position >= 0 && (duration == 0L || position <= duration))
    return local.copy(updated=stamp, duration=duration, position=position,
        watched=remote.getBoolean("watched"), hidden=remote.getBoolean("hidden"))
}

fun snapshot(p: Preferences, rows: List<Title>, watches: List<Watch>): JSONObject {
    val progress = JSONObject()
    rows.filter { it.category != SAMPLE }.forEach {
        progress.put(progressId(it), JSONObject().put("updated",it.updated).put("position",it.position)
            .put("duration",it.duration).put("watched",it.watched).put("hidden",it.hidden))
    }
    return JSONObject().put("format",1).put("preferences",portableSettings(p))
        .put("progress",progress).put("watchlist",JSONArray(watches.map { JSONObject(it.json) }))
}

@Composable
fun Exchange(store: Store, prefs: Preferences) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val vault = remember { Vault(context) }
    val window = (context as? android.app.Activity)?.window
    DisposableEffect(window) {
        val flag = android.view.WindowManager.LayoutParams.FLAG_SECURE
        val was = ((window?.attributes?.flags ?: 0) and flag) != 0
        window?.addFlags(flag)
        onDispose { if (!was) window?.clearFlags(flag) }
    }
    var paired by remember { mutableStateOf(vault.has(slot)) }
    var code by remember { mutableStateOf("") }
    var reveal by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var incoming by remember { mutableStateOf<JSONObject?>(null) }
    var settings by remember { mutableStateOf(false) }
    fun work(block: suspend () -> String) {
        if (busy) return
        busy = true
        scope.launch {
            try { status = withContext(Dispatchers.IO) { block() } }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { status = "Transfer failed. Check the document, pairing code and available space." }
            finally { busy = false; paired = vault.has(slot) }
        }
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) work {
            val encrypted = cryptTransfer(vault.read(slot), store.exportData().toString().toByteArray(), true)
            requireNotNull(context.contentResolver.openOutputStream(uri,"wt")).use { it.write(encrypted) }
            "Encrypted file saved. Keep the pairing code separately."
        }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) work {
            val bytes = requireNotNull(context.contentResolver.openInputStream(uri)).use { stream ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(16384)
                while (true) {
                    val n = stream.read(buf)
                    if (n < 0) break
                    require(out.size() + n <= 8388608)
                    out.write(buf,0,n)
                }
                out.toByteArray()
            }
            val doc = JSONObject(String(cryptTransfer(vault.read(slot), bytes, false), Charsets.UTF_8))
            require(doc.getInt("format") == 1)
            val count = doc.getJSONArray("watchlist").length()
            withContext(Dispatchers.Main) { incoming = doc; settings = false }
            "$count watchlist entries. Newer progress wins for matching links. Existing watchlist entries stay."
        }
    }
    Heading("Device transfer")
    Text("Manual encrypted files only. Use the same private code on both devices. Anyone with the code and file can read your data.")
    prefs[lastMerge]?.let { Text("Last import · ${Date(it)}") }
    Text("Includes watchlist, matching progress, compatible settings and app-managed profile photos. No API keys or playback links.")
    if (status.isNotBlank()) Text(status)
    if (busy) { LinearProgressIndicator(); return }
    if (!paired) {
        Action("Generate pairing code") { code = transferKey(); reveal = code }
        OutlinedTextField(code,{ code = it.trim().lowercase(); reveal = "" },singleLine=true,
            label={ Text("32-character pairing code") },visualTransformation=PasswordVisualTransformation())
        if (code.matches(Regex("[a-f0-9]{32}"))) Action("Save code on this device") {
            val value = code
            work { vault.save(slot,value); "Ready for manual transfer" }
        }
    } else {
        Action("Show code") { work {
            val value = vault.read(slot)
            withContext(Dispatchers.Main) { reveal = value }
            "Keep this code private."
        } }
        Action("Export encrypted backup") {
            runCatching { export.launch("NekoDrama.neko") }.onFailure { status="Document picker unavailable." }
        }
        Action("Import encrypted file") {
            incoming = null
            runCatching { importer.launch(arrayOf("*/*")) }.onFailure { status="Document picker unavailable." }
        }
        incoming?.let { data ->
            Option("Replace compatible preferences, profile name and included photo",settings) { settings = it }
            Action("Merge watchlist and progress",true) {
                val include = settings
                work {
                    store.mergeData(data,include)
                    withContext(Dispatchers.Main) { incoming = null }
                    "Import complete"
                }
            }
            Action("Cancel import") { incoming = null }
        }
        Action("Unlink this device") {
            incoming = null; reveal = ""; code = ""
            work { vault.forget(slot); "Code removed locally. Existing files still require the original code." }
        }
    }
    if (reveal.isNotEmpty()) {
        Text(reveal.chunked(4).joinToString(" "))
        Action("Hide code") { reveal = "" }
    }
}
