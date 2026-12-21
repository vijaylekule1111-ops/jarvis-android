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

class RailwayHubActivity : ComponentActivity() {
    private val ntes = "https://enquiry.indianrail.gov.in/ntes/"
    private val irctc = "https://www.irctc.co.in/nget/"
    private val pnr = "https://www.indianrail.gov.in/enquiry/PNR/PnrEnquiry.html?locale=en"
    private val railMadad = "https://railmadad.indianrailways.gov.in/madad/final/home.jsp"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            var trainNumber by remember { mutableStateOf("") }
            var pnrNumber by remember { mutableStateOf("") }
            var from by remember { mutableStateOf("") }
            var to by remember { mutableStateOf("") }
            var journeyDate by remember { mutableStateOf("") }
            val cyan = Color(0xFF45D7FF)
            MaterialTheme(colorScheme = darkColorScheme(
                background = Color(0xFF050B16), surface = Color(0xFF0B1A2B),
                primary = cyan, onBackground = Color.White, onSurface = Color.White
            )) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
                    Text("JARVIS • RAILWAY INTELLIGENCE", color = cyan, fontSize = 17.sp)
                    Text("INDIAN RAILWAYS • OFFICIAL SERVICE LINKS", color = Color(0xFF9AB4C9), fontSize = 10.sp)
                    Spacer(Modifier.height(16.dp))
                    Text("TRAIN INFORMATION", color = cyan)
                    OutlinedTextField(trainNumber, { trainNumber = it.filter(Char::isDigit).take(5) },
                        Modifier.fillMaxWidth(), label = { Text("Train number") }, singleLine = true)
                    Button(onClick = { open(ntes) }, Modifier.fillMaxWidth()) { Text("LIVE TRAIN STATUS • NTES") }
                    Spacer(Modifier.height(14.dp))
                    Text("TRAINS & SEAT AVAILABILITY", color = cyan)
                    OutlinedTextField(from, { from = it }, Modifier.fillMaxWidth(), label = { Text("From station / code") }, singleLine = true)
                    OutlinedTextField(to, { to = it }, Modifier.fillMaxWidth(), label = { Text("To station / code") }, singleLine = true)
                    OutlinedTextField(journeyDate, { journeyDate = it }, Modifier.fillMaxWidth(), label = { Text("Journey date (DD-MM-YYYY)") }, singleLine = true)
                    Button(onClick = { open(irctc) }, Modifier.fillMaxWidth()) { Text("CHECK TRAINS & SEAT AVAILABILITY • IRCTC") }
                    Button(onClick = { open(irctc) }, Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF123B57))) {
                        Text("OPEN OFFICIAL TICKET BOOKING")
                    }
                    Spacer(Modifier.height(14.dp))
                    Text("PNR STATUS", color = cyan)
                    OutlinedTextField(pnrNumber, { pnrNumber = it.filter(Char::isDigit).take(10) },
                        Modifier.fillMaxWidth(), label = { Text("10-digit PNR number") }, singleLine = true)
                    OutlinedButton(onClick = { open(pnr) }, Modifier.fillMaxWidth()) { Text("CHECK PNR STATUS • OFFICIAL RAILWAY SITE") }
                    Spacer(Modifier.height(14.dp))
                    Text("OTHER RAILWAY SERVICES", color = cyan)
                    OutlinedButton(onClick = { open(ntes) }, Modifier.fillMaxWidth()) { Text("TRAIN SCHEDULE • LIVE STATION • NTES") }
                    OutlinedButton(onClick = { open(railMadad) }, Modifier.fillMaxWidth()) { Text("RAIL MADAD • HELP & COMPLAINTS") }
                    OutlinedButton(onClick = { open("https://www.irctc.co.in/") }, Modifier.fillMaxWidth()) { Text("IRCTC OFFICIAL WEBSITE") }
                    Spacer(Modifier.height(12.dp))
                    Text("IMPORTANT: Train status and seat availability are not fetched inside JARVIS in this version. Official NTES/IRCTC pages open for live results and secure booking. Availability can change; confirm fare, class, quota and passenger details on IRCTC before payment. JARVIS does not collect IRCTC passwords, OTPs or payment details.",
                        color = Color(0xFF9AB4C9), fontSize = 10.sp)
                }
            }
        }
    }

    private fun open(url: String) {
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
            .onFailure { Toast.makeText(this, "Could not open the official railway link.", Toast.LENGTH_LONG).show() }
    }
}
