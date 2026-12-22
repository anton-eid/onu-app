package com.hg8145v5.manager.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.hg8145v5.manager.MainActivity
import com.hg8145v5.manager.net.RouterApi
import com.hg8145v5.manager.net.WriteResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Keeps the per-device time budgets counting and enforcing while the app is closed.
 *
 * Every minute it reads the router's own per-device "connected for N minutes" counters, adds the
 * difference to the on-phone ledger in [LimitStore], and puts a device into (or takes it out of)
 * the router's MAC filter when its budget is used up or has freed again. The same ledger and the
 * same "last seen" counters are shared with the app's own polling, so the two never double count.
 *
 * While the app is on screen the ViewModel does this work itself and this service stands down
 * ([appVisible]) — the router accepts only one admin session at a time.
 */
class LimitService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
        val n = NotificationCompat.Builder(this, CHANNEL)
            .setContentTitle("Petro Router")
            .setContentText("Watching the hours you set for each device")
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(
                PendingIntent.getActivity(
                    this, 0, Intent(this, MainActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIF_ID, n)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        scope.launch {
            while (isActive) {
                runCatching { if (!appVisible) tick() }
                delay(60_000L)
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL) != null) return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Device time limits", NotificationManager.IMPORTANCE_LOW)
        )
    }

    /** One pass: add the connected time the router counted, then enforce every budget. */
    private fun tick() {
        val store = LimitStore(this)
        val budgets = store.budgets()
        if (budgets.isEmpty()) return
        val creds = CredStore(this).load() ?: return
        val api = RouterApi(creds.ip, creds.user, creds.pass)
        if (!api.login()) return
        try {
            val stats = runCatching { api.deviceStats() }.getOrDefault(emptyMap())
            for ((mac, st) in stats) {
                if (!st.online) continue
                val key = mac.uppercase()
                val prev = store.lastRouterMinutes(key)
                if (prev != null && st.onlineMinutes > prev) {
                    store.addSeconds(key, (st.onlineMinutes - prev).toLong() * 60L)
                }
                if (prev == null || st.onlineMinutes != prev) store.setRouterMinutes(key, st.onlineMinutes)
            }
            for ((mac, hours) in budgets) {
                val over = store.usedSeconds(mac) >= hours * 3600L
                if (over == store.isOurs(mac)) continue
                val mine = api.macFilterList()
                    .firstOrNull { it.mac == mac && it.alias.equals(LimitStore.LIMIT_ALIAS, true) }
                if (over) {
                    if (mine != null) { store.setOurs(mac, true); continue }
                    if (api.macFilterIsWhitelist()) continue
                    api.htmlWrite("set.cgi", "InternetGatewayDevice.X_HW_Security",
                        RouterApi.MAC_FILTER_PAGE, mapOf("x.MacFilterRight" to "1"))
                    val r = api.htmlWrite("add.cgi", "InternetGatewayDevice.X_HW_Security.MacFilter",
                        RouterApi.MAC_FILTER_PAGE,
                        mapOf("x.SourceMACAddress" to mac, "x.DeviceAlias" to LimitStore.LIMIT_ALIAS))
                    if (r is WriteResult.Success) store.setOurs(mac, true)
                } else {
                    if (mine == null) store.setOurs(mac, false)
                    else if (api.delMacFilter(mine.domain) is WriteResult.Success) store.setOurs(mac, false)
                }
            }
        } finally {
            runCatching { api.logoutNow() }
        }
    }

    companion object {
        private const val CHANNEL = "petro_limits"
        private const val NOTIF_ID = 4711

        /** True while the app is on screen; the ViewModel polls the router itself then. */
        @Volatile
        var appVisible: Boolean = false
    }
}
