package com.example.jarvis

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class UltronCommandReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val command = intent.getStringExtra("com.example.ultron.EXTRA_COMMAND") ?: return
        val launch = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            if (command != "__ACTIVATE__") putExtra(MainActivity.EXTRA_VOICE_COMMAND, command)
        }
        try { context.startActivity(launch) } catch (_: Exception) { }
    }
}
