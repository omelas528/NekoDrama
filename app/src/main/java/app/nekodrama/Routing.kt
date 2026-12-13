package app.nekodrama

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.datastore.preferences.core.*
import okhttp3.*
import java.io.IOException
import java.net.InetAddress
import java.net.UnknownHostException

val vpnOnly = booleanPreferencesKey("vpn_only")
val gateway = booleanPreferencesKey("gateway_mode")
val wifiOnly = booleanPreferencesKey("gateway_unmetered")
val gatewayBuffer = intPreferencesKey("gateway_buffer")

fun requiresBinding(vpn: Boolean, personal: Boolean, mode: Boolean) = vpn || personal && mode
fun Context.vpnNetwork(unmetered: Boolean): android.net.Network? {
    val manager = getSystemService(ConnectivityManager::class.java)
    val active = manager.activeNetwork ?: return null
    val caps = manager.getNetworkCapabilities(active) ?: return null
    return active.takeIf { caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) &&
        (!unmetered || caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)) }
}

fun boundClient(client: OkHttpClient, context: Context, unmetered: Boolean, restricted: Boolean): OkHttpClient {
    val vpn = context.vpnNetwork(unmetered)
    val builder = client.newBuilder().connectionPool(ConnectionPool()).proxy(java.net.Proxy.NO_PROXY)
        .addInterceptor { chain ->
            if (vpn == null || vpn != context.vpnNetwork(unmetered)) throw IOException("VPN unavailable")
            chain.proceed(chain.request())
        }
    if (vpn != null) {
        builder.socketFactory(vpn.socketFactory).dns(object : Dns {
            override fun lookup(hostname: String): List<InetAddress> {
                if (vpn != context.vpnNetwork(unmetered)) throw UnknownHostException()
                return vpn.getAllByName(hostname).toList().also {
                    if (restricted && !it.all(::publicAddress)) throw UnknownHostException()
                }
            }
        })
    }
    return builder.build()
}

@Composable
fun RoutingOptions(prefs: Preferences, store: Store) {
    val context = LocalContext.current
    var status by remember { mutableStateOf("") }
    Option("Require VPN for playback and downloads",prefs[vpnOnly]==true) { store.toggle(vpnOnly,it) }
    Text("Applies to new media sessions. Metadata, images and diagnostics use the system network. For device-wide protection use Android always-on VPN with blocking.",color=quiet)
    Action("Open Android VPN settings") {
        runCatching { context.startActivity(android.content.Intent("android.net.vpn.SETTINGS")) }
            .onFailure { status = "Open VPN in your device network settings." }
    }
    Action("Check active VPN") {
        status = if (context.vpnNetwork(false)!=null) "Android reports an active VPN" else "No active VPN detected"
    }
    if (status.isNotEmpty()) Text(status)
    Heading("Torrent gateway")
    Text("For authorised personal HTTPS streams served by an external torrent client. The gateway manages peers, seeding and its own VPN. This app does not open magnets or .torrent files.",color=quiet)
    Option("Gateway mode for personal links",prefs[gateway]==true) { store.toggle(gateway,it) }
    if (prefs[gateway]==true) {
        Text("Requires a VPN for personal streams and downloads.",color=pink)
        Option("Require unmetered VPN",prefs[wifiOnly]!=false) { store.toggle(wifiOnly,it) }
        val i=choice(prefs[gatewayBuffer] ?: 3,bufferNames.size)
        Action("Gateway buffer · ${bufferNames[i]}") { store.number(gatewayBuffer,(i+1)%bufferNames.size) }
    }
}
