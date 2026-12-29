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
import android.os.Handler
import android.os.Looper
import android.media.AudioRecord
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.animation.ValueAnimator
import android.view.animation.LinearInterpolator
import kotlin.math.min
import com.openwakeword.OpenWakeWord

class WakeWordService : Service() {

    private var detector: OpenWakeWord? = null
    private var isListening = false
    private var batteryPercent = 100
    @Volatile private var lastWakeScore = Float.NaN
    private var foregroundStarted = false
    private var orbView: View? = null
    private var orbAnimator: ValueAnimator? = null
    private var windowManager: WindowManager? = null
    private var orbParams: WindowManager.LayoutParams? = null
    private var orbState = STATE_IDLE
    private val diagnosticHandler = Handler(Looper.getMainLooper())
    private val detectorWatchdog = object : Runnable {
        override fun run() {
            if (!isListening || detector == null) return
            try {
                val threadField = detector!!::class.java.getDeclaredField("processingThread")
                threadField.isAccessible = true
                val worker = threadField.get(detector) as? Thread
                if (worker == null || !worker.isAlive) {
                    isListening = false
                    updateServiceNotification("Wake engine stopped: audio/model processing thread is not running")
                    android.util.Log.e("JARVIS_WAKE", "Detector worker thread is not alive")
                    return
                }

                val audioField = detector!!::class.java.getDeclaredField("audioRecord")
                audioField.isAccessible = true
                val recorder = audioField.get(detector) as? AudioRecord
                if (recorder == null || recorder.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                    updateServiceNotification("Wake engine error: microphone recorder is not recording")
                    android.util.Log.e("JARVIS_WAKE", "Detector worker alive but AudioRecord is not recording")
                    return
                }
                val predictionField = detector!!::class.java.getDeclaredField("predictionCount")
                predictionField.isAccessible = true
                val predictions = predictionField.getInt(detector)
                val samplesField = detector!!::class.java.getDeclaredField("rawTotalWritten")
                samplesField.isAccessible = true
                val samples = samplesField.getLong(detector)
                android.util.Log.d("JARVIS_WAKE", "Pipeline diagnostic: worker=" + worker.state + ", samples=" + samples + ", predictions=" + predictions)
                val confidence = if (lastWakeScore.isNaN()) "waiting" else "%.3f".format(java.util.Locale.US, lastWakeScore)
                updateServiceNotification("Mic active • score: $confidence • predictions: $predictions • Battery $batteryPercent%")
            } catch (error: Exception) {
                android.util.Log.e("JARVIS_WAKE", "Wake engine diagnostic check failed", error)
                updateServiceNotification("Wake engine diagnostic error: ${error.javaClass.simpleName}")
                return
            }
            diagnosticHandler.postDelayed(this, 10000L)
        }
    }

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
        if (intent?.action == ACTION_SET_STATE) {
            orbState = intent.getStringExtra(EXTRA_ORB_STATE) ?: STATE_IDLE
            (orbView as? View)?.invalidate()
            return START_STICKY
        }
        if (intent?.action == ACTION_SHOW_ORB) {
            if (!foregroundStarted) {
                val notification = serviceNotification("Floating JARVIS interface active")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    startForeground(SERVICE_NOTIFICATION_ID, notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
                } else startForeground(SERVICE_NOTIFICATION_ID, notification)
                foregroundStarted = true
            }
            showFloatingOrb()
            return START_STICKY
        }
        if (intent?.action == ACTION_STOP) {
            stopDetection()
            removeFloatingOrb()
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

    private fun showFloatingOrb() {
        if (orbView != null) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !android.provider.Settings.canDrawOverlays(this)) {
            updateServiceNotification("Allow display over other apps to show the floating orb")
            return
        }
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        val size = (76 * resources.displayMetrics.density).toInt()
        val params = WindowManager.LayoutParams(
            size, size,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (resources.displayMetrics.widthPixels - size - 18)
            y = (resources.displayMetrics.heightPixels / 3)
        }
        val orb = object : View(this) {
            private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            private var phase = 0f
            override fun onDraw(canvas: Canvas) {
                super.onDraw(canvas)
                val phase = (tag as? Float) ?: 0f
                val cx = width / 2f
                val cy = height / 2f
                val radius = min(width, height) * 0.30f
                val pulse = (kotlin.math.sin(phase * 2f) + 1f) / 2f
                val accent = when (orbState) {
                    STATE_LISTENING -> android.graphics.Color.rgb(70, 255, 190)
                    STATE_THINKING -> android.graphics.Color.rgb(160, 115, 255)
                    STATE_SPEAKING -> android.graphics.Color.rgb(65, 205, 255)
                    else -> android.graphics.Color.rgb(65, 190, 255)
                }
                paint.color = accent
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 2.5f * resources.displayMetrics.density
                val outerScale = when (orbState) {
                    STATE_LISTENING -> 1f + 0.22f * pulse
                    STATE_THINKING -> 1f + 0.08f * pulse
                    STATE_SPEAKING -> 1f + 0.16f * pulse
                    else -> 1f + 0.06f * pulse
                }
                canvas.drawCircle(cx, cy, radius * outerScale, paint)
                paint.strokeWidth = 1.8f * resources.displayMetrics.density
                val sweep = if (orbState == STATE_THINKING) 115f else 235f
                val rotation = if (orbState == STATE_THINKING) phase * 150f else phase * 55f
                canvas.drawArc(cx-radius*1.38f, cy-radius*1.38f, cx+radius*1.38f, cy+radius*1.38f,
                    rotation, sweep, false, paint)
                paint.style = Paint.Style.FILL
                paint.color = android.graphics.Color.argb(45, 25, 170, 255)
                canvas.drawCircle(cx, cy, radius * 0.82f, paint)
                if (orbState == STATE_SPEAKING) {
                    paint.color = accent
                    val barWidth = 3.2f * resources.displayMetrics.density
                    for (i in -2..2) {
                        val h = (7f + 12f * kotlin.math.abs(kotlin.math.sin(phase * 2f + i))) * resources.displayMetrics.density
                        canvas.drawRoundRect(cx + i * 7f * resources.displayMetrics.density - barWidth/2,
                            cy-h, cx + i * 7f * resources.displayMetrics.density + barWidth/2,
                            cy+h, barWidth, barWidth, paint)
                    }
                } else {
                    paint.color = accent
                    canvas.drawCircle(cx, cy, radius * (if (orbState == STATE_LISTENING) 0.22f + pulse*0.08f else 0.19f), paint)
                }
            }
        }
        orb.setOnTouchListener(object : View.OnTouchListener {
            private var downX = 0f
            private var downY = 0f
            private var startX = 0
            private var startY = 0
            private var moved = false
            override fun onTouch(view: View, event: MotionEvent): Boolean {
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        downX = event.rawX; downY = event.rawY
                        startX = params.x; startY = params.y; moved = false
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = (event.rawX - downX).toInt()
                        val dy = (event.rawY - downY).toInt()
                        if (kotlin.math.abs(dx) + kotlin.math.abs(dy) > 8) moved = true
                        params.x = startX + dx; params.y = startY + dy
                        windowManager?.updateViewLayout(view, params)
                        return true
                    }
                    MotionEvent.ACTION_UP -> {
                        if (!moved) {
                            val launch = Intent(this@WakeWordService, IronManHudActivity::class.java)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                            startActivity(launch)
                        }
                        return true
                    }
                }
                return true
            }
        })
        try {
            windowManager?.addView(orb, params)
            orbView = orb
            orbParams = params
            orbAnimator = ValueAnimator.ofFloat(0f, 4f).apply {
                duration = if (orbState == STATE_THINKING) 1100 else 2400
                repeatCount = ValueAnimator.INFINITE
                interpolator = LinearInterpolator()
                addUpdateListener { value -> (orbView as? View)?.apply { tag = value.animatedValue; invalidate() } }
                start()
            }
            updateServiceNotification("Floating JARVIS orb is visible")
        } catch (_: Exception) {
            orbView = null
            updateServiceNotification("Could not display floating JARVIS orb")
        }
    }

    private fun removeFloatingOrb() {
        orbAnimator?.cancel()
        orbAnimator = null
        try { orbView?.let { windowManager?.removeView(it) } } catch (_: Exception) {}
        orbView = null
        orbParams = null
    }

    private fun startDetectionIfAllowed() {
        if (isListening || batteryPercent <= LOW_BATTERY_LIMIT) return
        try {
            updateServiceNotification("Loading Hey JARVIS wake-word model…")
            if (detector == null) {
                detector = OpenWakeWord.Builder(this)
                    .setModel(OpenWakeWord.BuiltInModel.HEY_JARVIS)
                    .setThreshold(0.01f)
                    .setDebounceMs(3000L)
                    .build()
            }
            updateServiceNotification("Model loaded. Starting microphone detector…")
            lastWakeScore = Float.NaN
            detector?.setScoreListener { score -> lastWakeScore = score }
            detector?.start { score ->
                android.util.Log.d("JARVIS_WAKE", "Hey JARVIS confidence: $score")
                // Route the wake event through Android's currently selected assistant.
                // The assistant service calls showSession(), then the session opens the HUD.
                sendBroadcast(
                    Intent(JarvisVoiceInteractionService.ACTION_SHOW_JARVIS_HUD)
                        .setPackage(packageName)
                )
                showWakeDetectedNotification(score)
            }
            isListening = true
            updateServiceNotification("Listening for “Hey JARVIS” • checking microphone capture…")
            diagnosticHandler.removeCallbacks(detectorWatchdog)
            diagnosticHandler.postDelayed(detectorWatchdog, 5000L)
        } catch (error: Exception) {
            isListening = false
            android.util.Log.e("JARVIS_WAKE", "Wake-word detector failed to start", error)
            val detail = error.message?.take(90) ?: error.javaClass.simpleName
            updateServiceNotification("Wake detector error: ${error.javaClass.simpleName}: $detail")
        }
    }

    private fun stopDetection() {
        diagnosticHandler.removeCallbacks(detectorWatchdog)
        if (!isListening) return
        detector?.stop()
        isListening = false
    }

    private fun showWakeDetectedNotification(score: Float) {
        val openIntent = PendingIntent.getActivity(
            this,
            2,
            Intent(this, IronManHudActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = Notification.Builder(this, ALERT_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("JARVIS is awake")
            .setContentText("Wake phrase detected (confidence %.2f). Tap to open JARVIS.".format(java.util.Locale.US, score))
            .setContentIntent(openIntent)
            .setAutoCancel(true)
            .setPriority(Notification.PRIORITY_HIGH)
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
        removeFloatingOrb()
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
        const val ACTION_SHOW_ORB = "com.example.jarvis.action.SHOW_FLOATING_ORB"
        const val ACTION_SET_STATE = "com.example.jarvis.action.SET_ORB_STATE"
        const val EXTRA_ORB_STATE = "orb_state"
        const val STATE_IDLE = "idle"
        const val STATE_LISTENING = "listening"
        const val STATE_THINKING = "thinking"
        const val STATE_SPEAKING = "speaking"
        private const val LOW_BATTERY_LIMIT = 20
        private const val SERVICE_NOTIFICATION_ID = 4101
        private const val WAKE_NOTIFICATION_ID = 4102
        private const val SERVICE_CHANNEL_ID = "jarvis_listener"
        private const val ALERT_CHANNEL_ID = "jarvis_wake_alerts"
    }
}
