package com.kn.explorer.web

import android.content.Context
import android.net.wifi.WifiManager
import java.net.InetAddress
import javax.jmdns.JmDNS
import javax.jmdns.ServiceInfo

/**
 * Announces the phone on the Wi-Fi as "kn-explorer.local" (mDNS, like printers do),
 * so the PC can open http://kn-explorer.local:8080 without knowing the IP.
 */
object LocalName {

    const val HOST = "kn-explorer"
    @Volatile private var jmdns: JmDNS? = null
    @Volatile private var lock: WifiManager.MulticastLock? = null

    /** Blocking (a second or two): call from a background thread. Returns the name actually used. */
    fun start(context: Context, ip: String, port: Int): String? = runCatching {
        stop()
        val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        lock = wifi.createMulticastLock("KNExplorer:mdns").apply { setReferenceCounted(false); acquire() }
        val dns = JmDNS.create(InetAddress.getByName(ip), HOST)
        dns.registerService(ServiceInfo.create("_http._tcp.local.", "KN Explorer", port, "path=/"))
        jmdns = dns
        dns.hostName.removeSuffix(".") // e.g. "kn-explorer.local"
    }.getOrNull()

    fun stop() {
        val dns = jmdns
        jmdns = null
        if (dns != null) Thread { runCatching { dns.unregisterAllServices(); dns.close() } }.start()
        runCatching { if (lock?.isHeld == true) lock?.release() }
        lock = null
    }
}
