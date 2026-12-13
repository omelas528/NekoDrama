package app.nekodrama

import android.content.Context
import android.net.*
import android.os.Build
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay
import okhttp3.*
import java.io.IOException
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap

enum class PathType { Default, VPN, Direct }
data class RouteIdentity(val handle: Long, val iface: String, val vpn: Boolean, val unmetered: Boolean,
    val addresses: Set<String>, val dns: Set<String>, val routes: Set<String>)

fun permitted(path: PathType, actual: RouteIdentity?, unmetered: Boolean): Boolean =
    actual != null && actual.iface.isNotBlank() &&
        actual.addresses.isNotEmpty() && actual.routes.isNotEmpty() && (!unmetered || actual.unmetered) &&
        when (path) {
            PathType.Default -> true
            PathType.VPN -> actual.vpn && actual.dns.isNotEmpty()
            PathType.Direct -> !actual.vpn
        }

fun ConnectivityManager.identity(): RouteIdentity? {
    val n = activeNetwork ?: return null
    val caps = getNetworkCapabilities(n) ?: return null
    val lp = getLinkProperties(n) ?: return null
    val vpn = caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
    if (vpn == caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)) return null
    if (activeNetwork != n) return null
    return RouteIdentity(n.networkHandle,lp.interfaceName.orEmpty(),vpn,
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED),
        lp.linkAddresses.map { it.toString() }.toSet(), lp.dnsServers.map { it.hostAddress.orEmpty() }.toSet(),
        lp.routes.map { it.toString() }.toSet())
}

class RouteLatch(private val original: RouteIdentity?, private val path: PathType, private val unmetered: Boolean) {
    @Volatile private var closed = !permitted(path,original,unmetered)
    @Synchronized fun accepts(current: RouteIdentity?): Boolean {
        if (current != original || !permitted(path,current,unmetered)) closed=true
        return !closed
    }
    @Synchronized fun revoke() { closed=true }
}

// One monitor per client. The last response body closing unregisters the callback.
class RouteGuard(context: Context, val path: PathType, unmetered: Boolean=false) {
    private val cm = context.getSystemService(ConnectivityManager::class.java)
    private val network = cm.activeNetwork
    val original = cm.identity()?.takeIf { it.handle==network?.networkHandle }
    private val latch = RouteLatch(original,path,unmetered)
    private val calls = java.util.Collections.newSetFromMap(ConcurrentHashMap<Call,Boolean>())
    private var watching = false
    fun valid() = latch.accepts(runCatching { cm.identity() }.getOrNull())
    private fun stop() {
        latch.revoke()
        calls.forEach { it.cancel() }
    }
    private val changes = object : ConnectivityManager.NetworkCallback() {
        override fun onLost(n: Network) { if (network==n) stop() }
        override fun onAvailable(n: Network) {
            if ((Build.VERSION.SDK_INT>=24 && n!=network) || !valid()) stop()
        }
        override fun onCapabilitiesChanged(n: Network, c: NetworkCapabilities) { if (!valid()) stop() }
        override fun onLinkPropertiesChanged(n: Network, p: LinkProperties) { if (!valid()) stop() }
        override fun onBlockedStatusChanged(n: Network, blocked: Boolean) { if (blocked && network==n) stop() }
    }
    @Synchronized private fun attach(call: Call) {
        calls.add(call)
        if (!watching) try {
            if (Build.VERSION.SDK_INT>=24) cm.registerDefaultNetworkCallback(changes)
            else cm.registerNetworkCallback(NetworkRequest.Builder().removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build(),changes)
            watching=true
        } catch (_: Exception) { stop() }
        if (!valid()) stop()
    }
    @Synchronized private fun detach(call: Call) {
        calls.remove(call)
        if (calls.isEmpty() && watching) {
            runCatching { cm.unregisterNetworkCallback(changes) }
            watching=false
        }
    }
    fun client(base: OkHttpClient, restricted: Boolean): OkHttpClient {
        val builder = base.newBuilder().connectionPool(ConnectionPool()).proxy(java.net.Proxy.NO_PROXY)
            .retryOnConnectionFailure(false)
            .eventListener(object : EventListener() {
                override fun callStart(call: Call) = attach(call)
                override fun callEnd(call: Call) = detach(call)
                override fun callFailed(call: Call, ioe: IOException) = detach(call)
            })
            .addInterceptor { chain ->
                if (!valid()) throw IOException("Network protection unavailable")
                chain.proceed(chain.request())
            }
            .addNetworkInterceptor { chain ->
                if (!valid()) throw IOException("Route changed")
                chain.proceed(chain.request())
            }
        if (network!=null) {
            builder.socketFactory(network.socketFactory)
            builder.dns(object: Dns {
                override fun lookup(hostname: String): List<InetAddress> {
                    if (!valid()) throw UnknownHostException()
                    val found = network.getAllByName(hostname).toList()
                    if (!valid() || found.isEmpty() || restricted && !found.all(::publicAddress)) throw UnknownHostException()
                    return found
                }
            })
        }
        return builder.build()
    }
}

@Composable
fun VpnStatus() {
    val cm = LocalContext.current.getSystemService(ConnectivityManager::class.java)
    var label by remember { mutableStateOf("Checking VPN…") }
    LaunchedEffect(cm) {
        var last: RouteIdentity? = null
        while (true) {
            val current=runCatching { cm.identity() }.getOrNull()
            label=when {
                current==null || current.iface.isBlank() -> "Protection unavailable"
                !current.vpn -> "VPN disconnected"
                current!=last -> "VPN reconnecting · checking route"
                else -> "VPN connected · ${current.iface}"
            }
            last=current
            delay(1000)
        }
    }
    Text(label,color=pink)
}
