package com.example.jarvis

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private data class Ride(val date: String, val destination: String, val fare: String)

class BookMyCarActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { BookMyCarHome() }
    }
}

@Composable
private fun BookMyCarHome() {
    var driver by remember { mutableStateOf("") }
    var customer by remember { mutableStateOf("") }
    var destination by remember { mutableStateOf("") }
    var fare by remember { mutableStateOf("") }
    var selectedDate by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("नोंदी या आवृत्तीत फक्त या उपकरणावर राहतात.") }
    val rides = remember { mutableStateListOf<Ride>() }
    val navy = Color(0xFF07182E)
    MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFF42D6FF), background = navy, surface = Color(0xFF102B49))) {
        Surface(Modifier.fillMaxSize(), color = navy) {
            LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item {
                    Text("BOOK MY CAR", fontSize = 26.sp, color = Color(0xFF42D6FF))
                    Text("मराठी वाहन भाडे व कॅलेंडर", color = Color.LightGray)
                    Text("पाचवे स्वतंत्र JARVIS NEXUS APK", color = Color(0xFF8CAFC8), fontSize = 12.sp)
                }
                item {
                    Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF102B49))) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("भाड्याची नोंद", color = Color.White, fontSize = 18.sp)
                            OutlinedTextField(driver, { driver = it }, label = { Text("ड्रायव्हरचे नाव") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(customer, { customer = it }, label = { Text("ग्राहकाचे नाव / मोबाईल") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(selectedDate, { selectedDate = it }, label = { Text("तारीख (DD-MM-YYYY)") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(destination, { destination = it }, label = { Text("Destination / जाण्याचे ठिकाण") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(fare, { fare = it }, label = { Text("भाडे (₹)") }, modifier = Modifier.fillMaxWidth())
                            Button(onClick = {
                                if (driver.isBlank() || destination.isBlank() || selectedDate.isBlank() || fare.isBlank()) {
                                    message = "ड्रायव्हर, तारीख, Destination आणि भाडे भरा."
                                } else {
                                    rides.add(0, Ride(selectedDate, destination, "₹$fare"))
                                    message = "नोंद या स्क्रीनच्या तात्पुरत्या यादीत जोडली."
                                    customer = ""; destination = ""; fare = ""
                                }
                            }, modifier = Modifier.fillMaxWidth()) { Text("भाडे सेव्ह करा") }
                            Text(message, color = Color(0xFFFFD166), fontSize = 12.sp)
                        }
                    }
                }
                item { Text("अलीकडील नोंदी", color = Color.White, fontSize = 18.sp) }
                if (rides.isEmpty()) item { Text("अजून भाड्याची नोंद नाही.", color = Color.LightGray) }
                items(rides) { ride ->
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF102B49))) {
                        Column(Modifier.fillMaxWidth().padding(12.dp)) {
                            Text(ride.destination, color = Color.White)
                            Text("${ride.date}  •  ${ride.fare}", color = Color(0xFF42D6FF))
                        }
                    }
                }
                item {
                    Text("टीप: Login, Cloud Sync, RLS, GPS Live Tracking आणि ग्राहक लिंक पुढील टप्प्यात जोडायचे आहेत. ही प्रारंभिक UI चाचणी आवृत्ती आहे.", color = Color(0xFF9FB3C8), fontSize = 12.sp)
                }
            }
        }
    }
}
