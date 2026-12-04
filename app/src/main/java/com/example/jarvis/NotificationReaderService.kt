package com.example.jarvis

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.speech.tts.TextToSpeech
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

/**
 * Keeps a small, on-device history of notifications so JARVIS can read them
 * when the user explicitly asks. Notification text is not sent to the AI server here.
 */
class NotificationReaderService : NotificationListenerService() {
    private var callAnnouncer: TextToSpeech? = null
    private var ttsReady = false
    private var lastCallAnnouncementAt = 0L

    override fun onCreate() {
        super.onCreate()
        callAnnouncer = TextToSpeech(this) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
            if (ttsReady) callAnnouncer?.language = Locale.forLanguageTag("en-IN")
        }
    }

    override fun onDestroy() {
        callAnnouncer?.stop()
        callAnnouncer?.shutdown()
        callAnnouncer = null
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        announceIncomingCall(sbn)
        if (sbn.packageName == packageName) return

        val extras = sbn.notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
            ?.takeIf { it.isNotBlank() }
            ?: extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()

        if (title.isBlank() && text.isBlank()) return

        synchronized(LOCK) {
            val prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
            val oldItems = try {
                JSONArray(prefs.getString(KEY_ITEMS, "[]") ?: "[]")
            } catch (_: Exception) {
                JSONArray()
            }

            val updated = JSONArray()
            updated.put(
                JSONObject()
                    .put("app", sbn.packageName)
                    .put("title", title.take(200))
                    .put("text", text.take(1500))
                    .put("time", sbn.postTime)
            )

            // Retain only the most recent 30 notifications.
            val start = (oldItems.length() - 29).coerceAtLeast(0)
            for (i in start until oldItems.length()) {
                val item = oldItems.optJSONObject(i) ?: continue
                if (item.optString("app") != sbn.packageName ||
                    item.optString("title") != title ||
                    item.optString("text") != text) {
                    updated.put(item)
                }
            }

            prefs.edit().putString(KEY_ITEMS, updated.toString()).apply()
        }
    }

    private fun announceIncomingCall(sbn: StatusBarNotification) {
        val notification = sbn.notification
        if (notification.category != Notification.CATEGORY_CALL) return

        val extras = notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val combined = "$title $text".lowercase(Locale.ROOT)
        if (combined.contains("missed call") || combined.contains("ongoing call")) return

        val now = System.currentTimeMillis()
        if (now - lastCallAnnouncementAt < 20000L) return
        lastCallAnnouncementAt = now

        val caller = title.takeIf {
            it.isNotBlank() && !it.equals("incoming call", ignoreCase = true)
        }
        val announcement = if (caller != null) {
            "Sir, incoming call from $caller."
        } else {
            "Sir, you have an incoming call."
        }
        if (ttsReady) {
            callAnnouncer?.speak(announcement, TextToSpeech.QUEUE_FLUSH, null, "jarvis-incoming-call")
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        // Keep the short history even after a notification disappears.
    }

    companion object {
        private const val LOCK = "jarvis_notification_lock"
        private const val PREFS_NAME = "jarvis_private_notification_store"
        private const val KEY_ITEMS = "recent_notifications"

        fun getRecentNotifications(context: android.content.Context): List<String> {
            val raw = context.getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                .getString(KEY_ITEMS, "[]") ?: "[]"
            return try {
                val items = JSONArray(raw)
                (0 until items.length()).mapNotNull { index ->
                    val item = items.optJSONObject(index) ?: return@mapNotNull null
                    val packageName = item.optString("app")
                    val appName = try {
                        val info = context.packageManager.getApplicationInfo(packageName, 0)
                        context.packageManager.getApplicationLabel(info).toString()
                    } catch (_: Exception) {
                        packageName
                    }
                    val title = item.optString("title")
                    val text = item.optString("text")
                    val detail = listOf(title, text).filter { it.isNotBlank() }
                        .distinct().joinToString(": ")
                    if (detail.isBlank()) null else "$appName: $detail"
                }
            } catch (_: Exception) {
                emptyList()
            }
        }
    }
}
