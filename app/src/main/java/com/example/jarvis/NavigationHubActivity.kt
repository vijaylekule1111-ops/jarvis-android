package com.example.jarvis

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

class NavigationHubActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            var destination by remember { mutableStateOf("") }
            var mode by remember { mutableStateOf("driving") }
            val cyan = Color(0xFF45D7FF)
            MaterialTheme(colorScheme = darkColorScheme(
                background = Color(0xFF050B16), surface = Color(0xFF0B1A2B),
                primary = cyan, onBackground = Color.White, onSurface = Color.White
            )) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
                    Text("JARVIS • LOCATION & NAVIGATION", color = cyan, fontSize = 17.sp)
                    Text("GOOGLE MAPS • DESTINATION GUIDANCE", color = Color(0xFF9AB4C9), fontSize = 10.sp)
                    Spacer(Modifier.height(16.dp))
                    OutlinedTextField(
                        value = destination,
                        onValueChange = { destination = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Where do you want to go?") },
                        placeholder = { Text("Place, address, landmark or business") }
                    )
                    Spacer(Modifier.height(10.dp))
                    Text("TRAVEL MODE", color = cyan, fontSize = 11.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        listOf("driving" to "CAR", "walking" to "WALK", "bicycling" to "BIKE", "transit" to "TRANSIT").forEach { (value, label) ->
                            FilterChip(selected = mode == value, onClick = { mode = value }, label = { Text(label, fontSize = 10.sp) })
                        }
                    }
                    Button(
                        onClick = { navigate(destination, mode) },
                        enabled = destination.isNotBlank(),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("NAVIGATE WITH GOOGLE MAPS") }
                    OutlinedButton(
                        onClick = { openCurrentLocation() },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("SHOW MY CURRENT LOCATION") }
                    OutlinedButton(
                        onClick = { openMapsSearch(destination) },
                        enabled = destination.isNotBlank(),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("FIND DESTINATION ON GOOGLE MAPS") }
                    Spacer(Modifier.height(16.dp))
                    Text("LOCATION PRIVACY", color = cyan)
                    Text(
                        "JARVIS does not continuously track or store your location in this version. Google Maps uses your phone's location permission to set your current position, calculate routes, show traffic and provide turn-by-turn navigation. Allow location access in Google Maps when prompted. You can stop navigation or revoke location permission at any time.",
                        color = Color(0xFF9AB4C9), fontSize = 11.sp
                    )
                }
            }
        }
    }

    private fun navigate(destination: String, mode: String) {
        val encoded = Uri.encode(destination.trim())
        val uri = Uri.parse("google.navigation:q=$encoded&mode=$mode")
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            setPackage("com.google.android.apps.maps")
        }
        try {
            startActivity(intent)
        } catch (_: Exception) {
            val fallback = "https://www.google.com/maps/dir/?api=1&destination=" +
                URLEncoder.encode(destination.trim(), StandardCharsets.UTF_8.name()) +
                "&travelmode=$mode"
            openUrl(fallback)
        }
    }

    private fun openCurrentLocation() {
        openUrl("https://www.google.com/maps/@?api=1&map_action=map")
    }

    private fun openMapsSearch(query: String) {
        openUrl("https://www.google.com/maps/search/?api=1&query=" +
            URLEncoder.encode(query.trim(), StandardCharsets.UTF_8.name()))
    }

    private fun openUrl(url: String) {
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
            .onFailure { Toast.makeText(this, "Could not open Google Maps.", Toast.LENGTH_LONG).show() }
    }
}
