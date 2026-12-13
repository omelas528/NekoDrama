package app.nekodrama

import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.*
import okhttp3.HttpUrl.Companion.toHttpUrl
import java.io.IOException
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

fun publicAddress(ip: InetAddress): Boolean {
    if (ip.isLoopbackAddress || ip.isAnyLocalAddress || ip.isSiteLocalAddress ||
        ip.isLinkLocalAddress || ip.isMulticastAddress) return false
    val bytes = ip.address.map { it.toInt() and 255 }
    if (bytes.size == 16) return bytes[0] in 32..63 && !(bytes[0] == 32 && bytes[1] == 2)
    return bytes[0] in 1..223 && !(bytes[0] == 100 && bytes[1] in 64..127) &&
        !(bytes[0] == 198 && bytes[1] in 18..19)
}

fun publicUrl(raw: String): HttpUrl {
    val url = secureUrl(raw).toHttpUrl()
    require(url.port == 443 && '.' in url.host && url.host.none { it == ':' })
    require(url.host.last().isLetter() && !url.host.endsWith(".local"))
    return url
}

internal val safeClient = OkHttpClient.Builder()
    .dns(object : Dns {
        override fun lookup(hostname: String): List<InetAddress> =
            Dns.SYSTEM.lookup(hostname).also {
                if (it.isEmpty() || !it.all(::publicAddress)) throw UnknownHostException("Non-public destination")
            }
    })
    .followRedirects(false).followSslRedirects(false)
    .connectTimeout(6, TimeUnit.SECONDS).readTimeout(8, TimeUnit.SECONDS)
    .callTimeout(12, TimeUnit.SECONDS).build()

fun mediaClient(hosts: Set<String>) = safeClient.newBuilder()
    .callTimeout(0, TimeUnit.SECONDS)
    .addInterceptor { chain ->
        val u = chain.request().url
        if (u.host !in hosts || !u.isHttps || u.port != 443 || u.username.isNotEmpty() || u.password.isNotEmpty())
            throw IOException("Blocked by provider permissions")
        chain.proceed(chain.request())
    }.build()

class Status(val code: Int) : IOException()

suspend fun <T> request(url: String, client: OkHttpClient = safeClient, read: (ResponseBody) -> T): T {
    val req = Request.Builder().url(publicUrl(url)).header("User-Agent", "NekoDrama/0.7.0 (Android)").build()
    return suspendCancellableCoroutine { task ->
        val call = client.newCall(req)
        task.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) = task.resumeWithException(e)
            override fun onResponse(call: Call, response: Response) {
                try {
                    val result = response.use {
                        if (!it.isSuccessful) throw Status(it.code)
                        read(it.body ?: throw IOException())
                    }
                    task.resume(result)
                } catch (e: Exception) { task.resumeWithException(e) }
            }
        })
    }
}

suspend fun fetchText(url: String, max: Long = 512_000): String = request(url) { body ->
    require(body.contentLength() <= max)
    val stream = body.source()
    require(!stream.request(max + 1))
    stream.readUtf8()
}

fun messageFor(e: Throwable) = when (e) {
    is Status -> if (e.code == 429) "Rate limit reached. Try again later." else "HTTP ${e.code}. Check availability."
    is java.net.SocketTimeoutException -> "Request timed out. Retry later."
    is IOException -> "Connection failed. Check network and server."
    is SecurityException -> "Signature or publisher changed. Verify the publisher."
    is Incompatible -> "Unsupported API version. Install a compatible release."
    else -> "Invalid data. Check HTTPS address, format and permissions."
}
