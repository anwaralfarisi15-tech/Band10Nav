package com.band10nav.app

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

object BandNotifier {
    private const val OLD_CHANNEL_ID = "band10_nav_channel"
    const val CHANNEL_ID = "band10_nav_alerts_v2"

    private val idCounter = AtomicInteger(2000)
    private var lastNotificationId: Int = -1

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.deleteNotificationChannel(OLD_CHANNEL_ID)

            val defaultSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val audioAttrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()

            val channel = NotificationChannel(
                CHANNEL_ID,
                "Navigasi Band 10 (Alert)",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Meneruskan instruksi arah Google Maps & Waze ke Huawei Band 10"
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 120)
                setSound(defaultSound, audioAttrs)
                setShowBadge(true)
            }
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

    fun sendNavigation(
        context: Context,
        title: String,
        body: String,
        direction: TurnDirection = TurnDirection.DEFAULT
    ): Boolean {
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

        val previousId = lastNotificationId
        val newId = idCounter.incrementAndGet()
        lastNotificationId = newId

        val largeIcon = createDirectionBitmap(direction)

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_nav_arrow)
            .setLargeIcon(largeIcon)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setWhen(System.currentTimeMillis())
            .setShowWhen(true)
            .setAutoCancel(true)
            .setOngoing(false)
            .setOnlyAlertOnce(false)
            .setContentIntent(pendingIntent)
            .build()

        manager.notify(newId, notification)

        if (previousId != -1 && previousId != newId) {
            manager.cancel(previousId)
        }

        val timeStr = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        NavPrefs.saveLastNavigation(context, title, body, timeStr)
        context.sendBroadcast(
            Intent(NavPrefs.ACTION_NAV_UPDATED).setPackage(context.packageName)
        )
        return true
    }

    private fun createDirectionBitmap(direction: TurnDirection): Bitmap {
        val size = 128
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = when (direction) {
                TurnDirection.ARRIVE -> Color.parseColor("#16A34A")
                TurnDirection.UTURN, TurnDirection.ROUNDABOUT -> Color.parseColor("#D97706")
                else -> Color.parseColor("#0066CC")
            }
        }
        canvas.drawCircle(size / 2f, size / 2f, size / 2f, bgPaint)

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 68f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        val yPos = (size / 2f) - ((textPaint.descent() + textPaint.ascent()) / 2f)
        canvas.drawText(direction.symbol, size / 2f, yPos, textPaint)

        return bitmap
    }

    fun sendTest(context: Context): Boolean {
        return sendNavigation(
            context = context,
            title = "→ KANAN • 150 m",
            body = "Belok kanan ke Jl. Sudirman • 12 mnt (4,2 km)",
            direction = TurnDirection.RIGHT
        )
    }

    fun clear(context: Context) {
        if (lastNotificationId != -1) {
            NotificationManagerCompat.from(context).cancel(lastNotificationId)
            lastNotificationId = -1
        }
    }
}
