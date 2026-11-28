package com.kn.explorer.data.smb

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress

/** Wake-on-LAN: sends the "magic packet" that switches on a sleeping PC. */
object Wol {

    fun parseMac(text: String): ByteArray? {
        val hex = text.filter { it.isLetterOrDigit() }
        if (hex.length != 12 || !hex.all { it in '0'..'9' || it.lowercaseChar() in 'a'..'f' }) return null
        return ByteArray(6) { hex.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
    }

    /** Nice form AA:BB:CC:DD:EE:FF, or null if [text] isn't a MAC address. */
    fun normalize(text: String): String? = parseMac(text)?.joinToString(":") { "%02X".format(it) }

    /** Sends the packet to the local broadcast address, the router broadcast and (if known) the PC itself. Returns true if something was sent. */
    suspend fun wake(mac: String, hostHint: String? = null, myIp: String? = null): Boolean = withContext(Dispatchers.IO) {
        val m = parseMac(mac) ?: return@withContext false
        val payload = ByteArray(6) { 0xFF.toByte() } + ByteArray(16 * 6) { m[it % 6] }
        val targets = LinkedHashSet<String>()
        targets.add("255.255.255.255")
        myIp?.takeIf { it.count { c -> c == '.' } == 3 }?.let { targets.add(it.substringBeforeLast('.') + ".255") }
        hostHint?.takeIf { Regex("""\d+\.\d+\.\d+\.\d+""").matches(it) }?.let { targets.add(it.substringBeforeLast('.') + ".255") }
        var sent = false
        DatagramSocket().use { sock ->
            sock.broadcast = true
            for (t in targets) for (port in intArrayOf(9, 7)) {
                runCatching { sock.send(DatagramPacket(payload, payload.size, InetAddress.getByName(t), port)); sent = true }
            }
        }
        sent
    }

    /** Looks the PC's MAC address up in the phone's neighbour table (works only on older Android versions; newer ones hide it). */
    fun macFromArp(ip: String): String? = runCatching {
        File("/proc/net/arp").readLines().drop(1).map { it.trim().split(Regex("\\s+")) }
            .firstOrNull { it.size >= 4 && it[0] == ip && it[3] != "00:00:00:00:00:00" }?.get(3)?.uppercase()
    }.getOrNull()
}
