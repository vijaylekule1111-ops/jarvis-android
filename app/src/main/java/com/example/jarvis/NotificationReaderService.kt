package com.example.jarvis

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import org.json.JSONArray
import org.json.JSONObject

/**
 * Keeps a small, on-device history of notifications so JARVIS can read them
 * when the user explicitly asks. Notification text is not sent to the AI server here.
 */
class NotificationReaderService : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification) {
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

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        // Keep the short history even after a notification disappears.
    }

    companion object {
        private const val LOCK = "jarvis_notification_lock"
        private const val PREFS_NAME = "jarvis_private_notification_store"
        private const val KEY_ITEMS = "recent_notifications"
    }
}
