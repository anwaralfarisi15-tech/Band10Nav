package com.band10nav.app

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class MapsNotificationListener : NotificationListenerService() {

    companion object {
        private val SUPPORTED_PACKAGES = setOf(
            "com.google.android.apps.maps",
            "com.waze"
        )
        private const val MIN_INTERVAL_MS = 4_000L
        private const val PERIODIC_INTERVAL_MS = 10_000L
    }

    private var lastManeuverKey: String = ""
    private var lastSentTimeMs: Long = 0L
    private var lastBucket: Int = -1
    private var lastPayload: String = ""

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        if (sbn.packageName !in SUPPORTED_PACKAGES) return
        if (!NavPrefs.isEnabled(this)) return

        val extras = sbn.notification?.extras ?: return
        val parsed = DirectionParser.parse(extras) ?: return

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
                maneuverChanged -> true
                bucketChanged && (now - lastSentTimeMs) >= MIN_INTERVAL_MS -> true
                else -> false
            }
        } else {
            maneuverChanged || (now - lastSentTimeMs) >= PERIODIC_INTERVAL_MS
        }

        if (shouldSend) {
            val sent = BandNotifier.sendNavigation(this, parsed.title, parsed.body)
            if (sent) {
                lastManeuverKey = parsed.maneuverKey
                lastSentTimeMs = now
                lastBucket = bucket
                lastPayload = payload
            }
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn == null) return
        if (sbn.packageName in SUPPORTED_PACKAGES) {
            lastManeuverKey = ""
            lastBucket = -1
            lastPayload = ""
            BandNotifier.clear(this)
        }
    }

    /**
     * Mengelompokkan jarak agar Band 10 bergetar hanya di titik penting sebelum belok:
     * <= 50m, <= 100m, <= 200m, <= 500m, <= 1000m.
     */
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
}
