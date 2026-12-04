package com.example.jarvis

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build

class BootStartupReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return

        val manager = context.getSystemService(NotificationManager::class.java)
        val channelId = "jarvis_boot_start"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(
                    channelId,
                    "JARVIS startup",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Lets you start JARVIS listening after your phone restarts."
                }
            )
        }

        val startListening = PendingIntent.getForegroundService(
            context,
            7101,
            Intent(context, WakeWordService::class.java).setAction(WakeWordService.ACTION_START),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val openJarvis = PendingIntent.getActivity(
            context,
            7102,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = Notification.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("JARVIS is ready")
            .setContentText("Tap START LISTENING to activate Hey JARVIS.")
            .setContentIntent(openJarvis)
            .addAction(android.R.drawable.ic_btn_speak_now, "START LISTENING", startListening)
            .setAutoCancel(true)
            .setPriority(Notification.PRIORITY_HIGH)
            .build()

        manager.notify(7101, notification)
    }
}
