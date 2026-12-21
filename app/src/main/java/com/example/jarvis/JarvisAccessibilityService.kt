package com.example.jarvis

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.content.Intent
import android.graphics.Path
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.os.Build
import android.util.DisplayMetrics
import android.view.WindowManager

/**
 * User-enabled accessibility bridge for explicit JARVIS navigation commands.
 *
 * It deliberately does not inspect, copy, or transmit screen text or window content.
 * The user must enable this service manually in Android Accessibility settings.
 */
class JarvisAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        activeService = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Intentionally no screen scraping or event-content collection.
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        if (activeService === this) activeService = null
        super.onDestroy()
    }

    fun navigate(action: NavigationAction): Boolean {
        val globalAction = when (action) {
            NavigationAction.BACK -> GLOBAL_ACTION_BACK
            NavigationAction.HOME -> GLOBAL_ACTION_HOME
            NavigationAction.RECENT_APPS -> GLOBAL_ACTION_RECENTS
            NavigationAction.NOTIFICATIONS -> GLOBAL_ACTION_NOTIFICATIONS
            NavigationAction.QUICK_SETTINGS -> GLOBAL_ACTION_QUICK_SETTINGS
        }
        return performGlobalAction(globalAction)
    }

    /**
     * Dispatches a single tap in normalized 0..1000 screen coordinates.
     * Callers must obtain explicit user intent before invoking this method.
     */
    fun tapNormalized(x: Int, y: Int): Boolean {
        if (x !in 0..1000 || y !in 0..1000) return false
        val (width, height) = screenSize()
        val path = Path().apply {
            moveTo(width * (x / 1000f), height * (y / 1000f))
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 90L))
            .build()
        return dispatchGesture(gesture, null, null)
    }

    /**
     * Dispatches a swipe in normalized 0..1000 screen coordinates.
     * Callers must obtain explicit user intent before invoking this method.
     */
    fun swipeNormalized(startX: Int, startY: Int, endX: Int, endY: Int, durationMs: Long = 350L): Boolean {
        if (listOf(startX, startY, endX, endY).any { it !in 0..1000 }) return false
        val (width, height) = screenSize()
        val path = Path().apply {
            moveTo(width * (startX / 1000f), height * (startY / 1000f))
            lineTo(width * (endX / 1000f), height * (endY / 1000f))
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, durationMs.coerceIn(100L, 1500L)))
            .build()
        return dispatchGesture(gesture, null, null)
    }

    @Suppress("DEPRECATION")
    private fun screenSize(): Pair<Float, Float> {
        val metrics = DisplayMetrics()
        val manager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = manager.currentWindowMetrics.bounds
            return bounds.width().toFloat() to bounds.height().toFloat()
        }
        manager.defaultDisplay.getRealMetrics(metrics)
        return metrics.widthPixels.toFloat() to metrics.heightPixels.toFloat()
    }

    enum class NavigationAction { BACK, HOME, RECENT_APPS, NOTIFICATIONS, QUICK_SETTINGS }

    companion object {
        @Volatile private var activeService: JarvisAccessibilityService? = null

        fun isEnabled(context: Context): Boolean {
            val expected = android.content.ComponentName(context, JarvisAccessibilityService::class.java).flattenToString()
            val enabled = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ).orEmpty()
            return enabled.split(':').any { it.equals(expected, ignoreCase = true) }
        }

        fun openAccessibilitySettings(context: Context) {
            context.startActivity(
                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }

        fun performNavigation(action: NavigationAction): Boolean =
            activeService?.navigate(action) == true

        fun performTap(x: Int, y: Int): Boolean =
            activeService?.tapNormalized(x, y) == true

        fun performSwipe(startX: Int, startY: Int, endX: Int, endY: Int, durationMs: Long = 350L): Boolean =
            activeService?.swipeNormalized(startX, startY, endX, endY, durationMs) == true
    }
}
