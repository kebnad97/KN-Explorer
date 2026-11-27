package com.kn.explorer.web

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.net.Inet4Address
import java.net.NetworkInterface
import java.security.MessageDigest
import java.security.SecureRandom

/** A browser that ticked "Remember this PC". Only a hash of its token is stored. */
data class RememberedDevice(val tokenHash: String, val label: String, val added: Long)

/** Web Access state shared by the service, the server and the UI. */
object WebAccess {

    data class Status(
        val running: Boolean = false,
        val url: String? = null,
        /** e.g. http://kn-explorer.local:8080 once the name is announced. */
        val localUrl: String? = null,
        val pin: String = "",
        val auto: Boolean = false,
        val error: String? = null,
    )

    private val _status = MutableStateFlow(Status())
    val status: StateFlow<Status> = _status
    internal fun setStatus(s: Status) { _status.value = s }

    private val _devices = MutableStateFlow<List<RememberedDevice>>(emptyList())
    val devices: StateFlow<List<RememberedDevice>> = _devices

    private const val PREFS = "web_access"
    private const val KEY_DEVICES = "devices"
    private const val KEY_IDLE = "idle_minutes"
    private val random = SecureRandom()

    fun start(context: Context) {
        ContextCompat.startForegroundService(context, Intent(context, WebAccessService::class.java))
    }

    fun stop(context: Context) {
        context.startService(Intent(context, WebAccessService::class.java).setAction(WebAccessService.ACTION_STOP))
    }

    fun newPin(): String = (0 until 6).joinToString("") { random.nextInt(10).toString() }

    fun newToken(): String {
        val b = ByteArray(32)
        random.nextBytes(b)
        return b.joinToString("") { "%02x".format(it) }
    }

    private fun hash(token: String): String =
        MessageDigest.getInstance("SHA-256").digest(token.toByteArray()).joinToString("") { "%02x".format(it) }

    /** Wi-Fi (or hotspot) IPv4 address of this phone, e.g. 192.168.1.15. */
    fun localIp(): String? = runCatching {
        val candidates = NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback }
            .flatMap { nif -> nif.inetAddresses.toList().filterIsInstance<Inet4Address>().map { nif.name to it } }
            .filter { (_, a) -> a.isSiteLocalAddress }
        // Prefer Wi-Fi, then hotspot interfaces, then anything private
        (candidates.firstOrNull { it.first.startsWith("wlan") }
            ?: candidates.firstOrNull { it.first.startsWith("ap") || it.first.startsWith("swlan") }
            ?: candidates.firstOrNull())?.second?.hostAddress
    }.getOrNull()

    // ---------- Idle auto-stop ----------
    fun idleMinutes(context: Context): Int = context.getSharedPreferences(PREFS, 0).getInt(KEY_IDLE, 30)
    fun setIdleMinutes(context: Context, minutes: Int) {
        context.getSharedPreferences(PREFS, 0).edit().putInt(KEY_IDLE, minutes).apply()
    }

    // ---------- Remembered PCs ----------
    fun loadDevices(context: Context): List<RememberedDevice> {
        val raw = context.getSharedPreferences(PREFS, 0).getString(KEY_DEVICES, "[]") ?: "[]"
        val list = runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                RememberedDevice(o.getString("h"), o.getString("l"), o.getLong("t"))
            }
        }.getOrDefault(emptyList())
        _devices.value = list
        return list
    }

    private fun saveDevices(context: Context, list: List<RememberedDevice>) {
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("h", it.tokenHash).put("l", it.label).put("t", it.added)) }
        context.getSharedPreferences(PREFS, 0).edit().putString(KEY_DEVICES, arr.toString()).apply()
        _devices.value = list
    }

    @Synchronized
    fun remember(context: Context, token: String, label: String) {
        saveDevices(context, loadDevices(context) + RememberedDevice(hash(token), label, System.currentTimeMillis()))
    }

    fun isRemembered(context: Context, token: String): Boolean {
        val h = hash(token)
        return loadDevices(context).any { it.tokenHash == h }
    }

    @Synchronized
    fun forget(context: Context, tokenHash: String) {
        saveDevices(context, loadDevices(context).filter { it.tokenHash != tokenHash })
    }

    fun forgetAll(context: Context) = saveDevices(context, emptyList())

    /** "Chrome on Windows" from a User-Agent header. */
    fun labelFromUserAgent(ua: String?): String {
        val u = ua ?: return "Browser"
        val browser = when {
            "Edg/" in u -> "Edge"
            "OPR/" in u || "Opera" in u -> "Opera"
            "Firefox/" in u -> "Firefox"
            "Chrome/" in u -> "Chrome"
            "Safari/" in u -> "Safari"
            else -> "Browser"
        }
        val os = when {
            "Windows" in u -> "Windows"
            "Mac OS X" in u && "iPhone" !in u && "iPad" !in u -> "Mac"
            "iPhone" in u -> "iPhone"
            "iPad" in u -> "iPad"
            "Android" in u -> "Android"
            "Linux" in u -> "Linux"
            else -> "?"
        }
        return "$browser · $os"
    }
}
