package com.kn.explorer.web

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.kn.explorer.MainActivity
import com.kn.explorer.R
import fi.iki.elonen.NanoHTTPD
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.IOException

/** Keeps the Web Access server alive while the app is in the background. */
class WebAccessService : Service() {

    companion object {
        const val ACTION_STOP = "com.kn.explorer.web.STOP"
        const val EXTRA_AUTO = "auto"
        private const val CHANNEL = "web_access"
        private const val NOTIFICATION_ID = 8080
    }

    private var server: KnWebServer? = null
    private var wifiLock: WifiManager.WifiLock? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var idleJob: Job? = null
    private var auto = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        createChannel()
        ServiceCompat.startForeground(
            this, NOTIFICATION_ID, notification(getString(R.string.web_starting), null),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0,
        )
        if (server == null) {
            auto = intent?.getBooleanExtra(EXTRA_AUTO, false) == true
            startServer()
        }
        return START_NOT_STICKY
    }

    private fun startServer() {
        val ip = WebAccess.localIp()
        if (ip == null) {
            WebAccess.setStatus(WebAccess.Status(error = getString(R.string.web_no_wifi)))
            stopSelf()
            return
        }
        val pin = WebAccess.newPin()
        var started: KnWebServer? = null
        for (port in 8080..8090) {
            try {
                started = KnWebServer(applicationContext, port, pin).apply { start(NanoHTTPD.SOCKET_READ_TIMEOUT, false) }
                break
            } catch (e: IOException) {
                // port busy, try the next one
            }
        }
        val s = started ?: run {
            WebAccess.setStatus(WebAccess.Status(error = getString(R.string.web_port_error)))
            stopSelf()
            return
        }
        server = s
        val url = "http://$ip:${s.listeningPort}"
        WebAccess.loadDevices(this)
        WebAccess.setStatus(WebAccess.Status(running = true, url = url, pin = pin, auto = auto))
        acquireLocks()
        // Announce "kn-explorer.local" in the background (takes a second)
        val port = s.listeningPort
        Thread {
            val name = LocalName.start(applicationContext, ip, port)
            if (name != null && server === s) {
                val local = "http://$name:$port"
                WebAccess.setStatus(WebAccess.status.value.copy(localUrl = local))
                getSystemService(NotificationManager::class.java)
                    .notify(NOTIFICATION_ID, notification(local, getString(R.string.web_pin_line, pin)))
            }
        }.start()
        getSystemService(NotificationManager::class.java)
            .notify(NOTIFICATION_ID, notification(url, getString(R.string.web_pin_line, pin)))
        watchIdle(s)
    }

    /**
     * Stops the server after the chosen idle time, or when the Wi-Fi changes.
     * When it was started automatically on Wi-Fi, it stays on as long as that Wi-Fi is there.
     */
    private fun watchIdle(s: KnWebServer) {
        idleJob?.cancel()
        val startIp = WebAccess.localIp()
        idleJob = scope.launch {
            while (isActive) {
                delay(30_000)
                if (WebAccess.localIp() != startIp) {
                    stopSelf()
                    break
                }
                val minutes = WebAccess.idleMinutes(this@WebAccessService)
                if (!auto && minutes > 0 && System.currentTimeMillis() - s.lastActivity > minutes * 60_000L) {
                    stopSelf()
                    break
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun acquireLocks() {
        val wifi = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        wifiLock = wifi.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "KNExplorer:web").apply { acquire() }
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "KNExplorer:web").apply { acquire(6 * 60 * 60 * 1000L) }
    }

    override fun onDestroy() {
        idleJob?.cancel()
        scope.cancel()
        LocalName.stop()
        runCatching { server?.stop() }
        server = null
        runCatching { if (wifiLock?.isHeld == true) wifiLock?.release() }
        runCatching { if (wakeLock?.isHeld == true) wakeLock?.release() }
        val err = WebAccess.status.value.error
        WebAccess.setStatus(WebAccess.Status(error = err))
        super.onDestroy()
    }

    private fun createChannel() {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, getString(R.string.web_access), NotificationManager.IMPORTANCE_LOW)
            )
        }
    }

    private fun notification(title: String, text: String?): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, WebAccessService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_web)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setColor(0xFF40E0D0.toInt())
            .addAction(0, getString(R.string.web_stop), stop)
            .build()
    }
}
