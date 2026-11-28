package com.kn.explorer.data.transfer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.kn.explorer.MainActivity
import com.kn.explorer.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Keeps the transfer queue running while the app is in the background. Stopped by the queue when nothing is left to do. */
class TransferService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureChannel()
        val n = build(getString(R.string.transfers_title), null, 0, true)
        if (Build.VERSION.SDK_INT >= 29) ServiceCompat.startForeground(this, ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        else startForeground(ID, n)
        scope.launch {
            TransferQueue.jobs.collect { list ->
                val j = list.firstOrNull { it.state == JobState.RUNNING || it.state == JobState.PAUSED }
                val waiting = list.count { it.state == JobState.QUEUED }
                if (j != null) {
                    val text = (if (j.current.isNotEmpty()) j.current else j.title) + if (waiting > 0) "  (+$waiting)" else ""
                    getSystemService(NotificationManager::class.java).notify(ID, build(j.title, text, (j.fraction * 100).toInt(), j.state == JobState.RUNNING && j.totalBytes <= 0))
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() { scope.cancel(); super.onDestroy() }

    private fun ensureChannel() {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.transfers_title), NotificationManager.IMPORTANCE_LOW))
        }
    }

    private fun build(title: String, text: String?, percent: Int, indeterminate: Boolean): Notification {
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_web)
            .setContentTitle(title).setContentText(text)
            .setContentIntent(open).setOngoing(true).setOnlyAlertOnce(true)
            .setColor(0xFF40E0D0.toInt())
            .setProgress(100, percent, indeterminate)
            .build()
    }

    companion object {
        private const val CHANNEL = "transfers"
        private const val ID = 8081
    }
}
