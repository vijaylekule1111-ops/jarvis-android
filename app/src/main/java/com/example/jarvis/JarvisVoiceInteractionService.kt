package com.example.jarvis

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.service.voice.VoiceInteractionService

class JarvisVoiceInteractionService : VoiceInteractionService() {
    private val wakeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == ACTION_SHOW_JARVIS_HUD) {
                // Ask Android's active assistant framework to show the session.
                // This avoids launching an Activity directly from a background service.
                showSession(null, 0)
            }
        }
    }

    private var receiverRegistered = false

    override fun onReady() {
        super.onReady()
        if (!receiverRegistered) {
            val filter = IntentFilter(ACTION_SHOW_JARVIS_HUD)
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(wakeReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                registerReceiver(wakeReceiver, filter)
            }
            receiverRegistered = true
        }
    }

    override fun onDestroy() {
        if (receiverRegistered) {
            try { unregisterReceiver(wakeReceiver) } catch (_: IllegalArgumentException) {}
            receiverRegistered = false
        }
        super.onDestroy()
    }

    companion object {
        const val ACTION_SHOW_JARVIS_HUD = "com.example.jarvis.action.SHOW_ASSISTANT_HUD"
    }
}
