package com.kn.explorer.web

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiManager
import android.os.Build
import android.os.PowerManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * "Start Web Access automatically on Wi-Fi". Android wakes WifiReceiver whenever a Wi-Fi network
 * becomes available (even if the app is closed); it starts the server if the network is allowed.
 */
object AutoStart {

    private const val PREFS = "web_access"
    private const val KEY_ON = "auto_start"
    private const val KEY_SSIDS = "auto_ssids"

    data class Settings(val enabled: Boolean = false, val networks: List<String> = emptyList())

    private val _settings = MutableStateFlow(Settings())
    val settings: StateFlow<Settings> = _settings

    fun load(context: Context): Settings {
        val p = context.getSharedPreferences(PREFS, 0)
        val s = Settings(
            p.getBoolean(KEY_ON, false),
            (p.getStringSet(KEY_SSIDS, emptySet()) ?: emptySet()).sorted(),
        )
        _settings.value = s
        return s
    }

    private fun save(context: Context, s: Settings) {
        context.getSharedPreferences(PREFS, 0).edit()
            .putBoolean(KEY_ON, s.enabled)
            .putStringSet(KEY_SSIDS, s.networks.toSet())
            .apply()
        _settings.value = s
        sync(context)
    }

    fun setEnabled(context: Context, on: Boolean) = save(context, load(context).copy(enabled = on))
    fun addNetwork(context: Context, ssid: String) = load(context).let { save(context, it.copy(networks = (it.networks + ssid).distinct())) }
    fun removeNetwork(context: Context, ssid: String) = load(context).let { save(context, it.copy(networks = it.networks - ssid)) }

    /** Name of the current Wi-Fi, or null (needs the location permission and location turned on). */
    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    fun currentSsid(context: Context): String? {
        val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        val raw = runCatching { wifi.connectionInfo?.ssid }.getOrNull() ?: return null
        val s = raw.removePrefix("\"").removeSuffix("\"")
        return s.takeIf { it.isNotBlank() && it != "<unknown ssid>" && it != "0x" }
    }

    fun isBatteryExempt(context: Context): Boolean =
        (context.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(context.packageName)

    private fun pendingIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context, 42, Intent(context, WifiReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0),
    )

    /** Registers / unregisters the Wi-Fi watcher to match the setting. Safe to call often. */
    fun sync(context: Context) {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val pi = pendingIntent(context)
        runCatching { cm.unregisterNetworkCallback(pi) }
        if (load(context).enabled) {
            val req = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build()
            runCatching { cm.registerNetworkCallback(req, pi) }
        }
    }

    /** Called when Wi-Fi becomes available. */
    fun onWifi(context: Context) {
        val s = load(context)
        if (!s.enabled || WebAccess.status.value.running) return
        if (s.networks.isNotEmpty()) {
            val ssid = currentSsid(context) ?: return
            if (ssid !in s.networks) return
        }
        runCatching {
            context.startForegroundService(Intent(context, WebAccessService::class.java).putExtra(WebAccessService.EXTRA_AUTO, true))
        }
    }
}

class WifiReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // Give the network a moment to get its IP address
        val pending = goAsync()
        Thread {
            Thread.sleep(2500)
            AutoStart.onWifi(context.applicationContext)
            pending.finish()
        }.start()
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        AutoStart.sync(context.applicationContext)
    }
}
