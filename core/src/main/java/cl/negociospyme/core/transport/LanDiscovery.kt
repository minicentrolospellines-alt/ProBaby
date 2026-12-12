package cl.negociospyme.core.transport

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Handler
import android.os.Looper
import java.net.Inet4Address
import java.net.NetworkInterface

/** Anuncia la cámara en la red local (mDNS / NSD) para que los monitores la encuentren. */
class LanAdvertiser(context: Context) {
    private val nsd = context.getSystemService(Context.NSD_SERVICE) as NsdManager
    private var listener: NsdManager.RegistrationListener? = null

    fun start(port: Int, cameraId: String, displayName: String) {
        stop()
        val info = NsdServiceInfo().apply {
            serviceName = "ProBaby-" + cameraId.take(8)
            serviceType = SERVICE_TYPE
            setPort(port)
            setAttribute("cid", cameraId)
            setAttribute("name", displayName.take(40))
        }
        val l = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(info: NsdServiceInfo) {}
            override fun onRegistrationFailed(info: NsdServiceInfo, errorCode: Int) {}
            override fun onServiceUnregistered(info: NsdServiceInfo) {}
            override fun onUnregistrationFailed(info: NsdServiceInfo, errorCode: Int) {}
        }
        listener = l
        runCatching { nsd.registerService(info, NsdManager.PROTOCOL_DNS_SD, l) }
    }

    fun stop() {
        listener?.let { runCatching { nsd.unregisterService(it) } }
        listener = null
    }

    companion object {
        const val SERVICE_TYPE = "_probaby._tcp."
    }
}

data class FoundCamera(val cameraId: String, val name: String, val host: String, val port: Int)

/** Busca cámaras ProBaby en la red local. Resuelve los servicios de a uno (limitación de Android < 14). */
class LanBrowser(context: Context, private val onFound: (FoundCamera) -> Unit) {
    private val nsd = context.getSystemService(Context.NSD_SERVICE) as NsdManager
    private val main = Handler(Looper.getMainLooper())
    private val queue = ArrayDeque<NsdServiceInfo>()
    private var resolving = false
    private var listener: NsdManager.DiscoveryListener? = null

    fun start() {
        stop()
        val l = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(serviceType: String) {}
            override fun onDiscoveryStopped(serviceType: String) {}
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {}
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
            override fun onServiceLost(info: NsdServiceInfo) {}
            override fun onServiceFound(info: NsdServiceInfo) {
                main.post { queue.addLast(info); next() }
            }
        }
        listener = l
        runCatching { nsd.discoverServices(LanAdvertiser.SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, l) }
    }

    @Suppress("DEPRECATION")
    private fun next() {
        if (resolving || listener == null) return
        val info = queue.removeFirstOrNull() ?: return
        resolving = true
        runCatching {
            nsd.resolveService(info, object : NsdManager.ResolveListener {
                override fun onResolveFailed(i: NsdServiceInfo, errorCode: Int) {
                    main.post { resolving = false; next() }
                }
                override fun onServiceResolved(i: NsdServiceInfo) {
                    val cid = i.attributes["cid"]?.let { String(it) }
                    val name = i.attributes["name"]?.let { String(it) } ?: i.serviceName
                    val host = i.host?.hostAddress
                    main.post {
                        if (cid != null && host != null) onFound(FoundCamera(cid, name, host, i.port))
                        resolving = false; next()
                    }
                }
            })
        }.onFailure { resolving = false }
    }

    fun stop() {
        listener?.let { runCatching { nsd.stopServiceDiscovery(it) } }
        listener = null
        queue.clear()
        resolving = false
    }
}

object NetUtil {
    /** IPv4 local preferida (WiFi / hotspot). */
    fun localIpv4(): String? = runCatching {
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback }
            .sortedBy { if (it.name.startsWith("wlan")) 0 else if (it.name.startsWith("ap") || it.name.startsWith("swlan")) 1 else 2 }
            .flatMap { it.inetAddresses.toList() }
            .firstOrNull { it is Inet4Address && !it.isLoopbackAddress }
            ?.hostAddress
    }.getOrNull()
}
