package com.band10nav.app

import android.content.Intent
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MapsNotificationListener : NotificationListenerService() {

    companion object {
        private val SUPPORTED_PACKAGES = setOf(
            "com.google.android.apps.maps",
            "com.waze"
        )
        private const val MIN_INTERVAL_MS = 4_000L
        private const val PERIODIC_INTERVAL_MS = 10_000L

        @Volatile
        var isConnected: Boolean = false
            private set
    }

    private var lastManeuverKey: String = ""
    private var lastSentTimeMs: Long = 0L
    private var lastBucket: Int = -1
    private var lastPayload: String = ""

    override fun onListenerConnected() {
        super.onListenerConnected()
        isConnected = true
        logDebug("Listener terhubung ke Android. Memeriksa navigasi aktif...")
        notifyUi()

        // Cek kalau Google Maps / Waze sudah sedang jalan sebelum service terhubung
        try {
            activeNotifications?.forEach { sbn ->
                if (sbn.packageName in SUPPORTED_PACKAGES) {
                    handleNotification(sbn)
                }
            }
        } catch (_: Throwable) {
        }
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        isConnected = false
        logDebug("Listener terputus dari Android.")
        notifyUi()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        if (sbn.packageName !in SUPPORTED_PACKAGES) return
        handleNotification(sbn)
    }

    private fun handleNotification(sbn: StatusBarNotification) {
        val notification = sbn.notification ?: return

        if (!NavPrefs.isEnabled(this)) {
            logDebug("Maps terdeteksi (${sbn.packageName}), tapi saklar Band10 Nav sedang OFF.")
            return
        }

        val parsed = DirectionParser.parse(this, sbn.packageName, notification)
        if (parsed == null) {
            logDebug("Maps terdeteksi (${sbn.packageName}), tapi teks navigasi kosong/non-navigasi.")
            return
        }

        val now = System.currentTimeMillis()
        val payload = "${parsed.title}|${parsed.body}"
        if (payload == lastPayload && (now - lastSentTimeMs) < PERIODIC_INTERVAL_MS) {
            return
        }

        val smartMode = NavPrefs.isSmartThrottle(this)
        val maneuverChanged = parsed.maneuverKey != lastManeuverKey
        val bucket = distanceBucket(parsed.distanceMeters)
        val bucketChanged = bucket != -1 && bucket != lastBucket

        val shouldSend = if (smartMode) {
            when {
                lastSentTimeMs == 0L -> true
                maneuverChanged -> true
                bucketChanged && (now - lastSentTimeMs) >= MIN_INTERVAL_MS -> true
                (now - lastSentTimeMs) >= 25_000L -> true
                else -> false
            }
        } else {
            maneuverChanged || (now - lastSentTimeMs) >= PERIODIC_INTERVAL_MS
        }

        if (shouldSend) {
            val sent = BandNotifier.sendNavigation(this, parsed.title, parsed.body, parsed.direction)
            if (sent) {
                lastManeuverKey = parsed.maneuverKey
                lastSentTimeMs = now
                lastBucket = bucket
                lastPayload = payload
                logDebug("Terkirim dari Maps: ${parsed.rawSummary}")
            } else {
                logDebug("Gagal kirim: Izin POST_NOTIFICATIONS belum aktif.")
            }
        } else {
            logDebug("Ditahan (hemat getar): ${parsed.rawSummary}")
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn == null) return
        if (sbn.packageName in SUPPORTED_PACKAGES) {
            lastManeuverKey = ""
            lastBucket = -1
            lastPayload = ""
            lastSentTimeMs = 0L
            BandNotifier.clear(this)
            logDebug("Navigasi Maps selesai.")
        }
    }

    private fun distanceBucket(meters: Int): Int {
        if (meters < 0) return -1
        return when {
            meters <= 50 -> 50
            meters <= 100 -> 100
            meters <= 200 -> 200
            meters <= 500 -> 500
            meters <= 1000 -> 1000
            else -> 2000
        }
    }

    private fun logDebug(message: String) {
        val time = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        NavPrefs.saveLastDebug(this, "[$time] $message")
        notifyUi()
    }

    private fun notifyUi() {
        sendBroadcast(Intent(NavPrefs.ACTION_NAV_UPDATED).setPackage(packageName))
    }
}
