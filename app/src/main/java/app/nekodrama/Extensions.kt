package app.nekodrama

import android.content.Context
import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okio.ByteString.Companion.decodeBase64
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyFactory
import java.security.Signature
import java.security.interfaces.RSAPublicKey
import java.security.spec.X509EncodedKeySpec

const val BUNDLED = "Built-in reference"
const val SIGNED = "Extension · "
const val PACKAGE_LIMIT = 256000L

@Entity data class Repository(@PrimaryKey val url: String, val fingerprint: String)
@Entity data class Installed(@PrimaryKey val id: String, val origin: String, val document: String, val enabled: Boolean)
@Entity data class Watch(@PrimaryKey val id: Int, val json: String)

data class Episode(val title: String, val year: Int, val season: Int, val episode: Int,
    val stream: String, val subtitle: String = "", val tvmazeId: Int? = null) {
    val display get() = "$title · S$season E$episode"
}

interface DramaProvider {
    fun search(query: String): List<String>
    fun details(name: String): Episode?
    fun episodes(name: String): List<Episode>
    fun streams(episode: Episode): List<String>
    fun subtitles(episode: Episode): List<String>
}

data class Pack(val id: String, val name: String, val version: Int, val hosts: Set<String>,
    val entries: List<Episode>) : DramaProvider {
    override fun search(query: String) = entries.map { it.title }.distinct().filter { it.contains(query, true) }
    override fun details(name: String) = entries.find { it.title == name }
    override fun episodes(name: String) = entries.filter { it.title == name }
    override fun streams(episode: Episode) = listOf(episode.stream)
    override fun subtitles(episode: Episode) = listOf(episode.subtitle).filter(String::isNotEmpty)
    fun titles(rows: List<Title>) = entries.map { ep ->
        val previous = rows.find { it.url == ep.stream && it.category == SIGNED + id }
        Title(ep.stream, ep.display, SIGNED + id, ep.subtitle, previous?.saved ?: false,
            previous?.position ?: 0, previous?.duration ?: 0, previous?.updated ?: 0, previous?.watched ?: false, previous?.hidden ?: false)
    }
}

class Incompatible : IllegalArgumentException()
data class SignedIndex(val document: String, val fingerprint: String, val packs: List<Pack>)

fun JSONArray.objects() = List(length()) { getJSONObject(it) }
private fun JSONObject.fields(vararg allowed: String) = require(keys().asSequence().all { it in allowed })
private fun JSONObject.text(key: String) = (get(key) as String).also { s ->
    require(s.isNotBlank() && s.length <= 128 && s.none { it.isISOControl() || it in '\u202a'..'\u202e' })
}

private fun validatePack(p: JSONObject): Pack {
    p.fields("id","name","version","hosts","episodes")
    val id = p.text("id")
    require(id.matches(Regex("[a-z][a-z0-9.-]{2,79}")))
    val version = p.get("version") as Int
    require(version > 0)
    val hosts = p.getJSONArray("hosts").let { h ->
        require(h.length() in 1..8)
        List(h.length()) { h.getString(it) }.toSet().also { list ->
            require(list.all { publicUrl("https://$it/").host == it })
        }
    }
    fun link(value: String, suffix: Set<String>): String {
        val u = publicUrl(value)
        require(u.host in hosts && u.encodedPath.substringAfterLast('.').lowercase() in suffix)
        require(u.query == null)
        return u.toString()
    }
    val data = p.getJSONArray("episodes")
    require(data.length() in 1..250)
    val episodes = data.objects().map {
        it.fields("title","year","season","episode","url","subtitle","tvmaze")
        val year = it.get("year") as Int
        val season = it.get("season") as Int
        val number = it.get("episode") as Int
        val maze = if (it.has("tvmaze")) it.get("tvmaze") as Int else null
        require(year in 1888..2200 && season in 0..999 && number in 1..99999 && (maze == null || maze > 0))
        Episode(it.text("title"), year, season, number,
            link(it.getString("url"), setOf("mp4","mkv","m3u8","mpd")),
            if (it.has("subtitle")) link(it.getString("subtitle"), setOf("srt","vtt")) else "", maze)
    }
    require(episodes.distinctBy { it.stream }.size == episodes.size)
    return Pack(id, p.text("name"), version, hosts, episodes)
}

fun verifyIndex(raw: String, expected: String? = null): SignedIndex {
    require(raw.toByteArray().size <= PACKAGE_LIMIT)
    val envelope = JSONObject(raw)
    envelope.fields("key","payload","signature","sha256")
    fun bytes(field: String) = requireNotNull(envelope.getString(field).decodeBase64())
    val key = bytes("key")
    require(key.size in 250..1024)
    val fingerprint = key.sha256().hex()
    if (expected != null && fingerprint != expected) throw SecurityException()
    val publicKey = KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(key.toByteArray())) as RSAPublicKey
    require(publicKey.modulus.bitLength() in 2048..4096)
    val body = bytes("payload")
    if (body.sha256().hex() != envelope.getString("sha256")) throw SecurityException()
    val valid = Signature.getInstance("SHA256withRSA").run {
        initVerify(publicKey)
        update(body.toByteArray())
        verify(bytes("signature").toByteArray())
    }
    if (!valid) throw SecurityException()
    val root = JSONObject(body.utf8())
    root.fields("api","providers")
    if (root.get("api") != 1) throw Incompatible()
    val providers = root.getJSONArray("providers")
    require(providers.length() in 1..16)
    val packs = providers.objects().map(::validatePack)
    require(packs.distinctBy { it.id }.size == packs.size)
    return SignedIndex(raw, fingerprint, packs)
}

suspend fun loadIndex(context: Context, address: String, pin: String? = null) = withContext(Dispatchers.IO) {
    val raw = if (address == BUNDLED) context.assets.open("repository.json").bufferedReader().use { it.readText() }
    else {
        require(publicUrl(address).query == null)
        fetchText(address, PACKAGE_LIMIT)
    }
    verifyIndex(raw, pin)
}
