package fr.m3ds.remote

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.net.Inet4Address

/**
 * Cherche les TV Android du réseau local : elles annoncent le service
 * « _androidtvremote2._tcp » (mDNS). Les résultats arrivent sur le thread principal.
 */
class TvDiscovery(context: Context, private val onUpdate: (List<FoundTv>) -> Unit) {

    /** [bt] : adresse Bluetooth, quand la TV l'annonce. */
    data class FoundTv(val name: String, val host: String, val bt: String? = null)

    private val nsd = context.applicationContext.getSystemService(Context.NSD_SERVICE) as NsdManager
    private val main = Handler(Looper.getMainLooper())
    private val found = LinkedHashMap<String, FoundTv>()
    private val queue = ArrayDeque<NsdServiceInfo>()
    private var resolving = false
    private var listener: NsdManager.DiscoveryListener? = null

    fun start() {
        if (listener != null) return
        found.clear()
        publish()
        val l = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(serviceType: String) {}
            override fun onDiscoveryStopped(serviceType: String) {}
            override fun onServiceFound(info: NsdServiceInfo) {
                main.post {
                    queue.addLast(info)
                    resolveNext()
                }
            }
            override fun onServiceLost(info: NsdServiceInfo) {
                main.post {
                    found.remove(info.serviceName)
                    publish()
                }
            }
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                Log.w(TAG, "Recherche impossible ($errorCode)")
                main.post { listener = null }
            }
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
        }
        listener = l
        try {
            nsd.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, l)
        } catch (e: Exception) {
            Log.w(TAG, "Recherche impossible : ${e.message}")
            listener = null
        }
    }

    fun stop() {
        val l = listener ?: return
        listener = null
        queue.clear()
        resolving = false
        runCatching { nsd.stopServiceDiscovery(l) }
    }

    /** Un seul « resolve » à la fois (limite d'Android avant la version 14). */
    @Suppress("DEPRECATION")
    private fun resolveNext() {
        if (resolving || listener == null) return
        val info = queue.removeFirstOrNull() ?: return
        resolving = true
        try {
            nsd.resolveService(info, object : NsdManager.ResolveListener {
                override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                    main.post {
                        resolving = false
                        resolveNext()
                    }
                }

                override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                    main.post {
                        val addr = serviceInfo.host
                        if (addr != null && listener != null) {
                            val ip = addr.hostAddress
                            // On garde de préférence l'adresse IPv4.
                            val old = found[serviceInfo.serviceName]
                            if (ip != null && (old == null || addr is Inet4Address)) {
                                found[serviceInfo.serviceName] = FoundTv(
                                    serviceInfo.serviceName, ip,
                                    serviceInfo.attributes["bt"]?.let { BtAddress.find(String(it)) } ?: old?.bt,
                                )
                                publish()
                            }
                        }
                        resolving = false
                        resolveNext()
                    }
                }
            })
        } catch (e: Exception) {
            resolving = false
            main.post { resolveNext() }
        }
    }

    private fun publish() = onUpdate(found.values.toList())

    private companion object {
        const val SERVICE_TYPE = "_androidtvremote2._tcp"
        const val TAG = "M3DSRemote"
    }
}
