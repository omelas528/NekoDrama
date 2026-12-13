package app.nekodrama

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.*
import javax.crypto.spec.GCMParameterSpec

private const val alias = "nekodrama.credentials"
fun credentialInput(raw: String): String = raw.trim().also {
    require(it.length in 1..512 && it.all { c -> c.code in 33..126 })
}

internal class Vault(context: Context) {
    private val data = context.getSharedPreferences("credentials", Context.MODE_PRIVATE)
    private fun key(create: Boolean): SecretKey = synchronized(Vault::class.java) {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = ks.getKey(alias,null) as? SecretKey
        if (existing != null) return@synchronized existing
        check(create && data.all.isEmpty())
        KeyGenerator.getInstance("AES","AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
            generateKey()
        }
    }
    fun has(service: String) = data.contains(service)
    fun forget(service: String) { check(data.edit().remove(service).commit()) }
    fun save(service: String, value: String) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE,key(true))
        cipher.updateAAD(service.toByteArray())
        val payload = cipher.doFinal(credentialInput(value).toByteArray())
        val encrypted = cipher.iv + payload
        check(data.edit().putString(service,Base64.encodeToString(encrypted,Base64.NO_WRAP)).commit())
    }
    fun read(service: String): String {
        val b = Base64.decode(requireNotNull(data.getString(service,null)),Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE,key(false),GCMParameterSpec(128,b,0,12))
        cipher.updateAAD(service.toByteArray())
        return String(cipher.doFinal(b,12,b.size-12),Charsets.UTF_8)
    }
}

private val services = OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
    .callTimeout(12,java.util.concurrent.TimeUnit.SECONDS).build()
private fun readJson(url: HttpUrl, body: JSONObject? = null): JSONObject {
    require(url.isHttps && url.host in setOf("api.themoviedb.org","api.mdblist.com","api.tvmaze.com"))
    val request = Request.Builder().url(url)
    if (body != null) {
        require(url.host == "api.mdblist.com")
        request.post(body.toString().toRequestBody("application/json".toMediaType()))
    }
    val client = if (body == null) services else services.newBuilder().retryOnConnectionFailure(false).build()
    return client.newCall(request.build()).execute().use { response ->
        if (!response.isSuccessful) throw Status(response.code)
        val source = requireNotNull(response.body).source()
        require(!source.request(2_000_001))
        JSONObject(source.readUtf8())
    }
}

private fun tmdb(key: String, endpoint: String, query: String? = null): JSONObject {
    val url = "https://api.themoviedb.org/3/$endpoint".toHttpUrl().newBuilder()
        .addQueryParameter("api_key",key)
    if (query != null) url.addQueryParameter("query",query)
    return readJson(url.build())
}
private fun watchlist(key: String, page: Int) = readJson(
    "https://api.mdblist.com/watchlist/items/show".toHttpUrl().newBuilder()
        .addQueryParameter("apikey",key).addQueryParameter("limit","20")
        .addQueryParameter("offset",(page*20).toString()).build())

fun watchIds(json: JSONObject) = json.getJSONArray("shows").objects().map {
    it.string("imdb_id").ifBlank { it.optJSONObject("ids")?.string("imdb").orEmpty() }
}.filter { it.matches(Regex("tt[0-9]{5,12}")) }.distinct()

private fun lookup(imdb: String): Drama {
    require(imdb.matches(Regex("tt[0-9]{5,12}")))
    val url = "https://api.tvmaze.com/lookup/shows?imdb=$imdb".toHttpUrl()
    val target = services.newCall(Request.Builder().url(url).build()).execute().use { r ->
        if (r.code == 200) return Drama(JSONObject(requireNotNull(r.body).string()))
        require(r.isRedirect)
        requireNotNull(url.resolve(requireNotNull(r.header("Location"))))
    }
    require(target.host == url.host && target.port == 443 && target.encodedPath.matches(Regex("/shows/[0-9]+")))
    return Drama(readJson(target))
}

@Composable
fun Integrations(section: String, store: Store) {
    val context = LocalContext.current
    val vault = remember { Vault(context) }
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var revision by remember { mutableIntStateOf(0) }
    var task by remember { mutableStateOf<Job?>(null) }
    fun run(block: suspend () -> String) {
        if (busy) return
        busy = true
        status = "Connecting…"
        task = scope.launch {
            try { status = withContext(Dispatchers.IO) { block() }; revision++ }
            catch (e: CancellationException) { status = "Cancelled"; throw e }
            catch (e: Status) { status = "Service returned HTTP ${e.code}. Check your key or retry later." }
            catch (_: Exception) { status = "Could not complete request. Check your key, connection and available identifiers." }
            finally { busy = false }
        }
    }
    Heading(section)
    if (status.isNotEmpty()) Text(status,color=pink)
    if (busy) Action("Cancel") { task?.cancel() }
    if (section=="Tracking") {
        var page by remember { mutableIntStateOf(0) }
        Text("MDBList → Library",color=pink)
        Text("Manual import. Only IMDb IDs are sent to TVmaze to match shows. Existing entries and local viewing history are preserved.")
        if (!vault.has("MDBList")) Text("Set up MDBList in Integrations first.")
        else {
            if (!busy) TrackingWrites(store) { change ->
                run {
                    val url = "https://api.mdblist.com/${change.action.path}".toHttpUrl().newBuilder()
                        .addQueryParameter("apikey",vault.read("MDBList"))
                    if (change.action == Mutation.PAUSE) url.addQueryParameter("min_progress","100")
                    val result = readJson(url.build(), change.payload())
                    if (result.optInt("not_found",0) > 0) "No matching MDBList title."
                    else "MDBList responded. Check your account for the updated state."
                }
            }
            Action("Import watchlist · page ${page+1}", true) {
                run {
                    val list = watchlist(vault.read("MDBList"),page)
                    val ids = watchIds(list)
                    var matched = 0
                    for (id in ids) {
                        delay(650)
                        val d = runCatching { lookup(id) }.getOrNull() ?: continue
                        currentCoroutineContext().ensureActive()
                        store.importWatch(Watch(d.id,d.data.toString()))
                        matched++
                    }
                    "Matched $matched of ${list.getJSONArray("shows").length()} shows · existing entries kept"
                }
            }
            if (!busy) Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                if (page>0) Action("Previous") { page-- }
                Action("Next 20") { page++ }
            }
        }
        Credit()
        return
    }
    Text("TMDB supplies metadata. MDBList supports tracking. Save keys locally with Android Keystore, then test the connection.",color=quiet)
    val window = (context as? android.app.Activity)?.window
    DisposableEffect(window) {
        val flag = android.view.WindowManager.LayoutParams.FLAG_SECURE
        val wasSecure = ((window?.attributes?.flags ?: 0) and flag) != 0
        window?.addFlags(flag)
        onDispose { if (!wasSecure) window?.clearFlags(flag) }
    }
    for (service in listOf("TMDB","MDBList")) key(service) {
        var input by remember { mutableStateOf("") }
        val saved = remember(revision) { vault.has(service) }
        Heading(service + if (saved) " · Saved locally" else "")
        val handler = androidx.compose.ui.platform.LocalUriHandler.current
        Action("Get $service key ↗") {
            runCatching { handler.openUri(if (service=="TMDB") "https://www.themoviedb.org/settings/api" else "https://mdblist.com/preferences/") }
                .onFailure { status="Open the service’s API settings in a browser." }
        }
        OutlinedTextField(input,{ if (it.length <= 512) input=it },Modifier.fillMaxWidth(),singleLine=true,
            label={ Text(if (service=="TMDB") "TMDB v3 API key" else "MDBList API key") },
            keyboardOptions=androidx.compose.foundation.text.KeyboardOptions(keyboardType=androidx.compose.ui.text.input.KeyboardType.Password), visualTransformation=PasswordVisualTransformation())
        val checked = runCatching { credentialInput(input) }.getOrNull()
        if (input.isNotBlank() && checked == null) Text("Remove spaces or invalid characters.")
        if (!busy && checked != null) Action(if (saved) "Replace saved key" else "Save key", true) {
            run {
                vault.save(service, checked)
                check(vault.read(service) == checked)
                withContext(Dispatchers.Main) { input = "" }
                "$service saved on this device. Test the connection separately."
            }
        }
        if (saved && !busy) {
            Action("Test saved $service key") {
                run {
                    val secret = vault.read(service)
                    if (service == "TMDB") require(tmdb(secret,"authentication").getBoolean("success"))
                    else readJson("https://api.mdblist.com/user".toHttpUrl().newBuilder()
                        .addQueryParameter("apikey",secret).build())
                    "$service connection verified"
                }
            }
            Action("Disconnect $service") {
                run { vault.forget(service); "$service key removed" }
            }
        }
    }
    Text("This product uses the TMDB API but is not endorsed or certified by TMDB.",color=quiet)
    if (vault.has("TMDB")) {
        var query by remember { mutableStateOf("") }
        var shows by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
        OutlinedTextField(query,{ query=it },label={ Text("Find a series on TMDB") }, singleLine=true)
        if (query.isNotBlank()) Action("Search TMDB") {
            run {
                shows=tmdb(vault.read("TMDB"),"search/tv",query).getJSONArray("results").objects()
                "${shows.size} TMDB results"
            }
        }
        shows.forEach { show ->
            Action("＋ ${show.string("name")} · ${show.string("first_air_date").take(4)}") {
                run {
                    val external=tmdb(vault.read("TMDB"),"tv/${show.getInt("id")}/external_ids")
                    val d=lookup(external.getString("imdb_id"))
                    store.importWatch(Watch(d.id,d.data.toString()))
                    "${d.title} is in your Library"
                }
            }
        }
        Text("Select a result to match its IMDb ID on TVmaze and add it to your watchlist.")
    }
}
