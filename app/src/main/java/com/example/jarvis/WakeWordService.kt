package com.example.jarvis

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import com.openwakeword.OpenWakeWord

class WakeWordService : Service() {

    private var detector: OpenWakeWord? = null
    private var isListening = false
    private var batteryPercent = 100
    private var foregroundStarted = false

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != Intent.ACTION_BATTERY_CHANGED) return
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            if (level >= 0 && scale > 0) {
                batteryPercent = (level * 100) / scale
                if (batteryPercent <= LOW_BATTERY_LIMIT) {
                    stopDetection()
                    if (foregroundStarted) updateServiceNotification("Paused: battery is at $batteryPercent%")
                } else if (foregroundStarted) {
                    startDetectionIfAllowed()
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
        val stickyBattery = registerReceiver(
            batteryReceiver,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        )
        stickyBattery?.let { batteryReceiver.onReceive(this, it) }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopDetection()
            foregroundStarted = false
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = serviceNotification("Starting wake-word listener…")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                SERVICE_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            startForeground(SERVICE_NOTIFICATION_ID, notification)
        }

        foregroundStarted = true
        if (batteryPercent <= LOW_BATTERY_LIMIT) {
            updateServiceNotification("Paused: battery is at $batteryPercent%")
        } else {
            startDetectionIfAllowed()
        }
        return START_STICKY
    }

    private fun startDetectionIfAllowed() {
        if (isListening || batteryPercent <= LOW_BATTERY_LIMIT) return
        try {
            if (detector == null) {
                detector = OpenWakeWord.Builder(this)
                    .setModel(OpenWakeWord.BuiltInModel.HEY_JARVIS)
                    .setThreshold(0.5f)
                    .build()
            }
            detector?.start {
                showWakeDetectedNotification()
            }
            isListening = true
            updateServiceNotification("Listening for “Hey JARVIS” • Battery $batteryPercent%")
        } catch (_: Exception) {
            updateServiceNotification("Could not start microphone listening")
        }
    }

    private fun stopDetection() {
        if (!isListening) return
        detector?.stop()
        isListening = false
    }

    private fun showWakeDetectedNotification() {
        val openIntent = PendingIntent.getActivity(
            this,
            2,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = Notification.Builder(this, ALERT_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("JARVIS heard you")
            .setContentText("Tap to open JARVIS.")
            .setContentIntent(openIntent)
            .setAutoCancel(true)
            .setPriority(Notification.PRIORITY_DEFAULT)
            .build()
        getSystemService(NotificationManager::class.java)
            .notify(WAKE_NOTIFICATION_ID, notification)
    }

    private fun serviceNotification(message: String): Notification {
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, WakeWordService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, SERVICE_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_silent_mode_off)
            .setContentTitle("JARVIS background listener")
            .setContentText(message)
            .setOngoing(true)
            .addAction(android.R.drawable.ic_media_pause, "Stop", stopIntent)
            .build()
    }

    private fun updateServiceNotification(message: String) {
        getSystemService(NotificationManager::class.java)
            .notify(SERVICE_NOTIFICATION_ID, serviceNotification(message))
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(
                NotificationChannel(
                    SERVICE_CHANNEL_ID,
                    "JARVIS background listening",
                    NotificationManager.IMPORTANCE_LOW
                ).apply { description = "Shows when JARVIS is listening for its wake phrase." }
            )
            manager.createNotificationChannel(
                NotificationChannel(
                    ALERT_CHANNEL_ID,
                    "JARVIS wake alerts",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply { description = "Alerts when JARVIS hears “Hey JARVIS”." }
            )
        }
    }

    override fun onDestroy() {
        stopDetection()
        detector?.release()
        detector = null
        try {
            unregisterReceiver(batteryReceiver)
        } catch (_: IllegalArgumentException) {
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_START = "com.example.jarvis.action.START_WAKE_WORD"
        const val ACTION_STOP = "com.example.jarvis.action.STOP_WAKE_WORD"
        private const val LOW_BATTERY_LIMIT = 20
        private const val SERVICE_NOTIFICATION_ID = 4101
        private const val WAKE_NOTIFICATION_ID = 4102
        private const val SERVICE_CHANNEL_ID = "jarvis_listener"
        private const val ALERT_CHANNEL_ID = "jarvis_wake_alerts"
    }
}
