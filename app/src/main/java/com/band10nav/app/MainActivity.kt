package com.band10nav.app

import android.Manifest
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.os.CountDownTimer
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.band10nav.app.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private var delayedTestTimer: CountDownTimer? = null

    private val requestNotifPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            Toast.makeText(this, "Izin notifikasi aktif", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(
                this,
                "Izin notifikasi dibutuhkan agar arah bisa dikirim ke Band 10",
                Toast.LENGTH_LONG
            ).show()
        }
        refreshStatus()
    }

    private val navReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            refreshPreview()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        BandNotifier.ensureChannel(this)
        setupControls()
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
        refreshPreview()

        val filter = IntentFilter(NavPrefs.ACTION_NAV_UPDATED)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(navReceiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(navReceiver, filter)
        }
    }

    override fun onPause() {
        super.onPause()
        try {
            unregisterReceiver(navReceiver)
        } catch (_: IllegalArgumentException) {
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        delayedTestTimer?.cancel()
    }

    private fun setupControls() {
        binding.switchEnableNav.isChecked = NavPrefs.isEnabled(this)
        binding.switchEnableNav.setOnCheckedChangeListener { _, isChecked ->
            NavPrefs.setEnabled(this, isChecked)
            if (!isChecked) {
                BandNotifier.clear(this)
            }
        }

        binding.switchSmartThrottle.isChecked = NavPrefs.isSmartThrottle(this)
        binding.switchSmartThrottle.setOnCheckedChangeListener { _, isChecked ->
            NavPrefs.setSmartThrottle(this, isChecked)
        }

        binding.btnGrantListener.setOnClickListener {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }

        binding.btnGrantNotif.setOnClickListener {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                requestNotifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                refreshStatus()
            }
        }

        binding.btnTestNav.setOnClickListener {
            if (!ensureNotifPermissionOrAsk()) return@setOnClickListener
            BandNotifier.sendTest(this)
            Toast.makeText(
                this,
                "Notifikasi tes dikirim! Jika Band 10 tidak bergetar, coba tombol Tes Tunda 5 Detik.",
                Toast.LENGTH_LONG
            ).show()
        }

        binding.btnTestDelayed.setOnClickListener {
            if (!ensureNotifPermissionOrAsk()) return@setOnClickListener
            delayedTestTimer?.cancel()
            binding.btnTestDelayed.isEnabled = false
            Toast.makeText(
                this,
                "Segera kunci/matikan layar HP sekarang! Notifikasi dikirim dalam 5 detik.",
                Toast.LENGTH_LONG
            ).show()

            delayedTestTimer = object : CountDownTimer(5_000L, 1_000L) {
                override fun onTick(millisUntilFinished: Long) {
                    val sec = (millisUntilFinished / 1_000L) + 1
                    binding.btnTestDelayed.text = "Kunci layar HP... ($sec dtk)"
                }

                override fun onFinish() {
                    BandNotifier.sendTest(applicationContext)
                    binding.btnTestDelayed.isEnabled = true
                    binding.btnTestDelayed.text = "Tes Tunda 5 Detik (Kunci Layar HP)"
                }
            }.start()
        }

        binding.btnOpenHuaweiHealth.setOnClickListener {
            val launchIntent = packageManager.getLaunchIntentForPackage("com.huawei.health")
            if (launchIntent != null) {
                startActivity(launchIntent)
            } else {
                Toast.makeText(
                    this,
                    "Aplikasi Huawei Health tidak ditemukan di HP ini.",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    private fun ensureNotifPermissionOrAsk(): Boolean {
        if (!BandNotifier.hasNotificationPermission(this)) {
            Toast.makeText(this, "Aktifkan izin kirim notifikasi dulu ya", Toast.LENGTH_SHORT).show()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                requestNotifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            return false
        }
        return true
    }

    private fun refreshStatus() {
        val listenerGranted = isNotificationListenerEnabled()
        val notifGranted = BandNotifier.hasNotificationPermission(this)

        if (listenerGranted && !MapsNotificationListener.isConnected) {
            try {
                NotificationListenerService.requestRebind(
                    ComponentName(this, MapsNotificationListener::class.java)
                )
            } catch (_: Throwable) {
            }
        }

        binding.tvListenerStatus.text = when {
            listenerGranted && MapsNotificationListener.isConnected ->
                "🟢 Aktif & Terhubung (Siap baca Google Maps & Waze)"
            listenerGranted ->
                "🟡 Izin aktif, menyambung ulang service... (jika tetap kuning, matikan & nyalakan ulang izin)"
            else ->
                "🔴 Belum aktif — klik tombol di bawah"
        }
        binding.tvListenerStatus.setTextColor(
            ContextCompat.getColor(
                this,
                if (listenerGranted && MapsNotificationListener.isConnected) R.color.status_ok else R.color.status_warn
            )
        )
        binding.btnGrantListener.text = if (listenerGranted) "Buka Pengaturan Akses" else "Aktifkan Akses Notifikasi"

        binding.tvNotifStatus.text = if (notifGranted) {
            "Aktif (Siap kirim ke Huawei Health)"
        } else {
            "Belum aktif — klik tombol di bawah"
        }
        binding.tvNotifStatus.setTextColor(
            ContextCompat.getColor(this, if (notifGranted) R.color.status_ok else R.color.status_warn)
        )
        binding.btnGrantNotif.isEnabled = !notifGranted
        binding.btnGrantNotif.text = if (notifGranted) "Izin Sudah Aktif" else "Izinkan Kirim Notifikasi"
    }

    private fun refreshPreview() {
        val title = NavPrefs.getLastTitle(this)
        val body = NavPrefs.getLastBody(this)
        val time = NavPrefs.getLastTime(this)
        val debug = NavPrefs.getLastDebug(this)

        if (title.isEmpty()) {
            binding.tvPreviewTitle.text = "🧭 Belum ada navigasi aktif"
            binding.tvPreviewBody.text = "Mulai navigasi di Google Maps atau klik tombol Tes di atas."
            binding.tvPreviewTime.text = ""
        } else {
            binding.tvPreviewTitle.text = title
            binding.tvPreviewBody.text = body
            binding.tvPreviewTime.text = "Terakhir dikirim: $time"
        }

        binding.tvDebugLog.text = if (debug.isEmpty()) {
            "Log Maps: Menunggu notifikasi dari Google Maps / Waze..."
        } else {
            "Log Maps: $debug"
        }
    }

    private fun isNotificationListenerEnabled(): Boolean {
        val enabledListeners = Settings.Secure.getString(
            contentResolver,
            "enabled_notification_listeners"
        ) ?: return false
        val expected = ComponentName(this, MapsNotificationListener::class.java).flattenToString()
        return enabledListeners.split(":").any {
            it.equals(expected, ignoreCase = true) || it.contains(packageName)
        }
    }
}
