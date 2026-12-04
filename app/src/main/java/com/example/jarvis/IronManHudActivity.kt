package com.example.jarvis

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import android.speech.RecognizerIntent
import androidx.activity.compose.setContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val HudBlack = Color(0xFF020711)
private val HudBlue = Color(0xFF28C8FF)
private val HudCyan = Color(0xFF8CEBFF)
private val HudDim = Color(0xFF397F9F)

class IronManHudActivity : ComponentActivity() {
    private val speechLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == RESULT_OK) {
                val command = result.data
                    ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                    ?.firstOrNull()
                if (!command.isNullOrBlank()) {
                    startActivity(
                        Intent(this, MainActivity::class.java)
                            .putExtra(MainActivity.EXTRA_VOICE_COMMAND, command)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    )
                    finish()
                }
            }
        }

    private fun listenForCommand() {
        val listenIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "en-IN")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Listening, Sir. Give your command.")
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        try {
            speechLauncher.launch(listenIntent)
        } catch (_: Exception) {
            // Keep the HUD visible if speech recognition is unavailable.
        }
    }
    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                or View.SYSTEM_UI_FLAG_FULLSCREEN
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            )
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                primary = HudBlue,
                background = HudBlack,
                surface = Color(0xFF071727),
                onBackground = Color.White,
                onSurface = Color.White
            )) {
                IronManHudScreen(
                    onOpenConsole = {
                        startActivity(
                            Intent(this, MainActivity::class.java)
                                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
                        )
                        finish()
                    },
                    onDismiss = { finish() }
                )
            }
        }
        // Start command capture as soon as the wake-word HUD appears.
        window.decorView.post { listenForCommand() }
    }
}

@Composable
private fun IronManHudScreen(onOpenConsole: () -> Unit, onDismiss: () -> Unit) {
    val transition = rememberInfiniteTransition(label = "hud")
    val rotation by transition.animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(9000, easing = LinearEasing)),
        label = "rotation"
    )
    val pulse by transition.animateFloat(
        initialValue = 0.88f, targetValue = 1.12f,
        animationSpec = infiniteRepeatable(tween(1400), repeatMode = RepeatMode.Reverse),
        label = "pulse"
    )
    val scan by transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2200, easing = LinearEasing)),
        label = "scan"
    )

    Box(
        modifier = Modifier.fillMaxSize().background(HudBlack),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height * 0.43f
            val base = size.minDimension * 0.25f
            drawCircle(HudBlue.copy(alpha = 0.06f), radius = base * 1.9f * pulse, center = Offset(cx, cy))
            drawCircle(HudBlue.copy(alpha = 0.13f), radius = base * 1.48f, center = Offset(cx, cy), style = Stroke(width = 2.dp.toPx()))
            drawCircle(HudDim.copy(alpha = 0.8f), radius = base * 1.28f, center = Offset(cx, cy), style = Stroke(width = 1.dp.toPx()))
            drawCircle(HudCyan.copy(alpha = 0.75f), radius = base * pulse, center = Offset(cx, cy), style = Stroke(width = 3.dp.toPx()))
            drawCircle(HudBlue.copy(alpha = 0.28f), radius = base * 0.78f, center = Offset(cx, cy))
            drawCircle(HudCyan.copy(alpha = 0.95f), radius = base * 0.48f * pulse, center = Offset(cx, cy), style = Stroke(width = 3.dp.toPx()))
            drawCircle(HudBlue.copy(alpha = 0.22f), radius = base * 0.34f, center = Offset(cx, cy))
            drawArc(
                color = HudCyan,
                startAngle = rotation,
                sweepAngle = 82f,
                useCenter = false,
                topLeft = Offset(cx - base * 1.62f, cy - base * 1.62f),
                size = androidx.compose.ui.geometry.Size(base * 3.24f, base * 3.24f),
                style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
            )
            drawArc(
                color = HudBlue.copy(alpha = 0.85f),
                startAngle = -rotation * 1.35f,
                sweepAngle = 48f,
                useCenter = false,
                topLeft = Offset(cx - base * 1.82f, cy - base * 1.82f),
                size = androidx.compose.ui.geometry.Size(base * 3.64f, base * 3.64f),
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
            )
            val scanY = cy - base * 1.35f + (base * 2.7f * scan)
            drawLine(HudCyan.copy(alpha = 0.42f), Offset(cx - base * 1.12f, scanY), Offset(cx + base * 1.12f, scanY), strokeWidth = 1.5.dp.toPx())
            for (i in 0 until 48) {
                val angle = Math.toRadians((i * 7.5 + rotation * 0.15).toDouble())
                val inner = base * 1.9f
                val outer = inner + if (i % 4 == 0) 15.dp.toPx() else 6.dp.toPx()
                val start = Offset(cx + kotlin.math.cos(angle).toFloat() * inner, cy + kotlin.math.sin(angle).toFloat() * inner)
                val end = Offset(cx + kotlin.math.cos(angle).toFloat() * outer, cy + kotlin.math.sin(angle).toFloat() * outer)
                drawLine(HudDim.copy(alpha = if (i % 4 == 0) 0.9f else 0.45f), start, end, strokeWidth = if (i % 4 == 0) 2.dp.toPx() else 1.dp.toPx())
            }
            drawLine(HudBlue.copy(alpha = 0.35f), Offset(0f, cy + base * 2.15f), Offset(size.width, cy + base * 2.15f), strokeWidth = 1.dp.toPx())
        }

        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 30.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("STARK-INSPIRED INTERFACE", color = HudDim, fontSize = 10.sp, letterSpacing = 3.sp)
                Spacer(Modifier.height(8.dp))
                Text("J.A.R.V.I.S.", color = HudCyan, fontSize = 27.sp, fontWeight = FontWeight.Light, letterSpacing = 7.sp)
                Text("PERSONAL AI SYSTEM  •  ONLINE", color = HudBlue, fontSize = 9.sp, letterSpacing = 2.sp)
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("SYSTEM ACTIVATED", color = HudCyan, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 3.sp)
                Spacer(Modifier.height(7.dp))
                Text("I'M LISTENING, SIR", color = Color.White, fontSize = 12.sp, letterSpacing = 2.sp)
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Button(
                    onClick = onOpenConsole,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF075078), contentColor = Color.White)
                ) {
                    Text("OPEN JARVIS CONSOLE", letterSpacing = 1.sp)
                }
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF102333), contentColor = HudCyan)
                ) {
                    Text("DISMISS")
                }
                Spacer(Modifier.height(8.dp))
                Text("VOICE CONTROL READY", color = HudDim, fontSize = 9.sp, letterSpacing = 2.sp, textAlign = TextAlign.Center)
            }
        }
    }
}
