package com.band10nav.app

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object BandNotifier {
    const val CHANNEL_ID = "band10_nav_channel"
    private const val NAV_NOTIFICATION_ID = 1010

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Navigasi Huawei Band 10",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Meneruskan instruksi arah Google Maps ke Huawei Band 10"
                enableVibration(false)
                setSound(null, null)
            }
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun sendNavigation(context: Context, title: String, body: String): Boolean {
        if (!hasNotificationPermission(context)) return false
        ensureChannel(context)

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val manager = NotificationManagerCompat.from(context)

        // Cancel dulu agar Huawei Health menganggap ini notifikasi baru & menggetarkan Band 10
        manager.cancel(NAV_NOTIFICATION_ID)

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_nav_arrow)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setAutoCancel(true)
            .setOngoing(false)
            .setOnlyAlertOnce(false)
            .setContentIntent(pendingIntent)
            .build()

        manager.notify(NAV_NOTIFICATION_ID, notification)

        val timeStr = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        NavPrefs.saveLastNavigation(context, title, body, timeStr)
        context.sendBroadcast(
            Intent(NavPrefs.ACTION_NAV_UPDATED).setPackage(context.packageName)
        )
        return true
    }

    fun sendTest(context: Context): Boolean {
        return sendNavigation(
            context = context,
            title = "➡️ 150 m",
            body = "Belok kanan ke Jl. Sudirman • 12 mnt (4,2 km)"
        )
    }

    fun clear(context: Context) {
        NotificationManagerCompat.from(context).cancel(NAV_NOTIFICATION_ID)
    }
}
