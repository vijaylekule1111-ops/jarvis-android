package com.example.jarvis

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Process

/**
 * Lightweight, signature-protected transport for live team status probes.
 * It deliberately does not launch an Activity, so Android background-activity
 * launch restrictions cannot interrupt the status round-trip.
 */
class TeamStatusIpcReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_PROBE || BuildConfig.FLAVOR == "jarvis") return

        val messageId = intent.getStringExtra(EXTRA_MESSAGE_ID)?.takeIf { it.isNotBlank() } ?: return
        val replyTo = intent.getStringExtra(EXTRA_REPLY_TO)?.takeIf { it == JARVIS_PACKAGE } ?: return

        val assistant = when (BuildConfig.FLAVOR) {
            "ultron" -> "ULTRON"
            "maya" -> "MAYA"
            "bijli" -> "BIJLI"
            else -> return
        }
        val receivedAt = System.currentTimeMillis()
        val reply = "$assistant status: ACTIVE. Message ID: $messageId. Processed at epoch-ms $receivedAt. PID: ${Process.myPid()}."

        val response = Intent(ACTION_REPLY).apply {
            setPackage(replyTo)
            putExtra(EXTRA_MESSAGE_ID, messageId)
            putExtra(EXTRA_SENDER_PACKAGE, BuildConfig.APPLICATION_ID)
            putExtra(EXTRA_REPLY_TEXT, reply)
            putExtra(EXTRA_PROCESSED_AT, receivedAt)
            putExtra(EXTRA_PROCESS_ID, Process.myPid())
        }
        context.sendBroadcast(response, INTERASSISTANT_PERMISSION)
    }

    companion object {
        const val ACTION_PROBE = "com.example.jarvis.TEAM_STATUS_PROBE"
        const val ACTION_REPLY = "com.example.jarvis.TEAM_STATUS_REPLY"
        const val EXTRA_MESSAGE_ID = "com.example.jarvis.EXTRA_MESSAGE_ID"
        const val EXTRA_REPLY_TO = "com.example.jarvis.EXTRA_REPLY_TO"
        const val EXTRA_SENDER_PACKAGE = "com.example.jarvis.EXTRA_SENDER_PACKAGE"
        const val EXTRA_REPLY_TEXT = "com.example.jarvis.EXTRA_REPLY_TEXT"
        const val EXTRA_PROCESSED_AT = "com.example.jarvis.EXTRA_PROCESSED_AT"
        const val EXTRA_PROCESS_ID = "com.example.jarvis.EXTRA_PROCESS_ID"
        const val INTERASSISTANT_PERMISSION = "com.example.jarvis.permission.INTERASSISTANT"
        private const val JARVIS_PACKAGE = "com.example.jarvis"
    }
}
