package com.kn.explorer.data.smb

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket

/** A PC or NAS found on the Wi-Fi with Windows file sharing (port 445) open. */
data class FoundHost(val ip: String, val name: String?)

object NetScanner {

    /** Checks every address of the phone's /24 network (e.g. 192.168.1.1–254). Takes a few seconds. */
    suspend fun scan(myIp: String, onFound: (FoundHost) -> Unit): List<FoundHost> = withContext(Dispatchers.IO) {
        val prefix = myIp.substringBeforeLast('.')
        val gate = Semaphore(64)
        coroutineScope {
            (1..254).map { "$prefix.$it" }.filter { it != myIp }.map { ip ->
                async {
                    gate.withPermit {
                        if (open445(ip)) FoundHost(ip, netbiosName(ip)).also(onFound) else null
                    }
                }
            }.awaitAll().filterNotNull()
        }
    }

    private fun open445(ip: String): Boolean = runCatching {
        Socket().use { it.connect(InetSocketAddress(ip, 445), 350); true }
    }.getOrDefault(false)

    /** Asks the host for its Windows computer name (NetBIOS node status, UDP 137). */
    fun netbiosName(ip: String): String? = runCatching {
        val q = ByteArray(50)
        q[0] = 0x4B; q[1] = 0x4E          // transaction id
        q[5] = 1                          // one question
        q[12] = 0x20                      // name length 32: "*" padded, first-level encoded
        q[13] = 'C'.code.toByte(); q[14] = 'K'.code.toByte()
        for (i in 15 until 45) q[i] = 'A'.code.toByte()
        q[45] = 0
        q[47] = 0x21                      // type NBSTAT
        q[49] = 0x01                      // class IN
        DatagramSocket().use { sock ->
            sock.soTimeout = 700
            sock.send(DatagramPacket(q, q.size, InetAddress.getByName(ip), 137))
            val buf = ByteArray(1024)
            val p = DatagramPacket(buf, buf.size)
            sock.receive(p)
            val count = buf[56].toInt() and 0xFF
            for (i in 0 until count) {
                val off = 57 + i * 18
                if (off + 18 > p.length) break
                val suffix = buf[off + 15].toInt() and 0xFF
                val group = (buf[off + 16].toInt() and 0x80) != 0
                if (suffix == 0x20 || (suffix == 0 && !group)) {
                    return@runCatching String(buf, off, 15, Charsets.US_ASCII).trim()
                }
            }
            null
        }
    }.getOrNull()
}
