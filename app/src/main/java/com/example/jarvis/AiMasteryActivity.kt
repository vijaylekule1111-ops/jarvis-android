package com.example.jarvis

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

private data class MasteryLevel(
    val number: Int,
    val title: String,
    val subtitle: String,
    val outcome: String,
    val lessons: List<String>,
    val practice: List<String>
)

class AiMasteryActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("jarvis_ai_mastery", MODE_PRIVATE)
        setContent {
            val levels = remember {
                listOf(
                    MasteryLevel(1, "AI Research", "संशोधन आणि योग्य प्रश्न", "AI कडून अचूक, पडताळता येणारी उत्तरे मिळवणे.",
                        listOf("स्पष्ट prompt लिहिणे", "उत्तरातील तथ्ये व स्रोत पडताळणे", "मोठ्या विषयाचा सारांश व तुलना तयार करणे"),
                        listOf("आजचा एक विषय निवडून 3 प्रश्न विचारा", "उत्तरातील किमान 2 दावे पडताळा")),
                    MasteryLevel(2, "AI Tools", "कनेक्टेड टूल्स आणि सेवा", "AI ला परवानगी दिलेल्या साधनांशी सुरक्षितपणे जोडणे.",
                        listOf("Gmail, Drive आणि calendar सारख्या connectors समजून घेणे", "फाइल शोधणे व माहिती काढणे", "परवानगी आणि गोपनीयता तपासणे"),
                        listOf("एक connector निवडून read-only चाचणी करा", "कोणती माहिती शेअर होते ते तपासा")),
                    MasteryLevel(3, "AI Skills", "पुनर्वापर करता येणारी कौशल्ये", "वारंवार होणारे काम ठरावीक पद्धतीने पूर्ण करणे.",
                        listOf("कामासाठी स्पष्ट workflow लिहिणे", "Input → Process → Output निश्चित करणे", "निकाल तपासण्यासाठी acceptance criteria ठेवणे"),
                        listOf("एक छोटा daily workflow लिहा", "त्यासाठी अपेक्षित output आणि तपासणी निकष ठरवा")),
                    MasteryLevel(4, "AI App Builder", "Apps, websites आणि tools", "गरजेनुसार app किंवा automation तयार करून चाचणी करणे.",
                        listOf("Requirement आणि screen flow तयार करणे", "Prototype तयार करून वापरून पाहणे", "त्रुटी, सुरक्षा आणि accessibility तपासणे"),
                        listOf("JARVIS साठी एका छोट्या feature ची specification लिहा", "Feature branch मध्ये build आणि test करा")),
                    MasteryLevel(5, "AI Employee", "मानवी देखरेखीखाली workflows", "स्पष्ट नियम, मर्यादा आणि मंजुरींसह multi-step कामे चालवणे.",
                        listOf("कामाचे टप्पे व dependencies परिभाषित करणे", "कृतीपूर्वी approval gates ठेवणे", "Logs, retries आणि failure alerts जोडणे"),
                        listOf("एक सुरक्षित workflow निवडा", "कृतीपूर्वी confirmation आणि audit log निश्चित करा"))
                )
            }
            val completed = remember {
                mutableStateListOf<String>().apply {
                    addAll(prefs.getStringSet("completed", emptySet()) ?: emptySet())
                }
            }
            var expanded by remember { mutableIntStateOf(1) }
            var trainerQuestion by remember { mutableStateOf("") }
            var trainerAnswer by remember { mutableStateOf("") }
            var trainerError by remember { mutableStateOf("") }
            var trainerLoading by remember { mutableStateOf(false) }
            val totalTasks = levels.sumOf { it.practice.size }
            val doneCount = completed.size
            val cyan = Color(0xFF42D9FF)
            val bg = Color(0xFF030B17)
            MaterialTheme(colorScheme = darkColorScheme(primary = cyan, background = bg, surface = Color(0xFF0B1B2C))) {
                Column(Modifier.fillMaxSize().background(bg).verticalScroll(rememberScrollState()).padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("‹", color = cyan, fontSize = 32.sp, modifier = Modifier.clickable { finish() }.padding(end = 12.dp))
                        Column {
                            Text("JARVIS NEXUS", color = Color(0xFF8BA9BC), fontSize = 11.sp, letterSpacing = 2.sp)
                            Text("AI MASTERY FRAMEWORK", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF0B1B2C)), shape = RoundedCornerShape(18.dp)) {
                        Column(Modifier.padding(16.dp)) {
                            Text("तुमची AI प्रगती", color = Color.White, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(8.dp))
                            LinearProgressIndicator(progress = { if (totalTasks == 0) 0f else doneCount.toFloat() / totalTasks }, modifier = Modifier.fillMaxWidth(), color = cyan, trackColor = Color(0xFF20384A))
                            Spacer(Modifier.height(6.dp))
                            Text("$doneCount / $totalTasks सराव पूर्ण", color = cyan, fontSize = 13.sp)
                            Text("शिका → सराव करा → पडताळा → मगच automation चालवा.", color = Color(0xFF9CB4C6), fontSize = 12.sp)
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    if (expanded == 1) {
                        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF0A1929)), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth().border(1.dp, cyan.copy(alpha = .7f), RoundedCornerShape(16.dp))) {
                            Column(Modifier.padding(14.dp)) {
                                Text("LEVEL 1 • AI TRAINER", color = cyan, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                Text("मराठीत प्रश्न विचारा. JARVIS तुम्हाला prompt लिहिणे, संशोधन आणि तथ्य पडताळणी शिकवेल.", color = Color(0xFFD4E5F0), fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp, bottom = 10.dp))
                                OutlinedTextField(
                                    value = trainerQuestion,
                                    onValueChange = { trainerQuestion = it },
                                    modifier = Modifier.fillMaxWidth(),
                                    label = { Text("तुमचा प्रश्न लिहा", color = Color(0xFF9CB4C6)) },
                                    minLines = 2,
                                    colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White, focusedBorderColor = cyan, unfocusedBorderColor = Color(0xFF315064), cursorColor = cyan)
                                )
                                Button(
                                    onClick = {
                                        val question = trainerQuestion.trim()
                                        if (question.isNotEmpty() && !trainerLoading) {
                                            trainerLoading = true
                                            trainerError = ""
                                            trainerAnswer = ""
                                            thread {
                                                var result = ""
                                                var error = ""
                                                try {
                                                    val connection = (URL("https://jarvis-android-sigma.vercel.app/api/chat").openConnection() as HttpURLConnection).apply {
                                                        requestMethod = "POST"
                                                        connectTimeout = 15000
                                                        readTimeout = 45000
                                                        doOutput = true
                                                        setRequestProperty("Content-Type", "application/json")
                                                    }
                                                    val prompt = "तुम्ही JARVIS AI Mastery Level 1 चे वैयक्तिक प्रशिक्षक आहात. वापरकर्त्याला मराठीत सोप्या टप्प्यांत शिकवा. त्याच्या प्रश्नाचे उत्तर देताना योग्य prompt कसा लिहावा, माहिती/दावे कसे पडताळावेत आणि छोटा practical सराव द्या. अप्रमाणित गोष्ट तथ्य म्हणून सांगू नका. प्रश्न: $question"
                                                    val payload = JSONObject().put("assistant", "jarvis").put("max_tokens", 600)
                                                        .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", prompt)))
                                                    connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
                                                    val code = connection.responseCode
                                                    val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                                                    val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                                                    val json = JSONObject(body)
                                                    if (code in 200..299) result = json.optString("reply") else error = json.optString("error", "AI सेवा सध्या उपलब्ध नाही.")
                                                    connection.disconnect()
                                                } catch (e: Exception) {
                                                    error = "कनेक्शन समस्या. इंटरनेट तपासा आणि पुन्हा प्रयत्न करा."
                                                }
                                                runOnUiThread {
                                                    trainerAnswer = result
                                                    trainerError = error
                                                    trainerLoading = false
                                                }
                                            }
                                        }
                                    },
                                    enabled = trainerQuestion.isNotBlank() && !trainerLoading,
                                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                                ) {
                                    if (trainerLoading) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                    else Text("JARVIS ला विचारा")
                                }
                                if (trainerError.isNotBlank()) Text(trainerError, color = Color(0xFFFFA6A6), fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp))
                                if (trainerAnswer.isNotBlank()) {
                                    Text("JARVIS TRAINER", color = cyan, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 12.dp))
                                    Text(trainerAnswer, color = Color(0xFFD4E5F0), fontSize = 14.sp, modifier = Modifier.padding(top = 5.dp))
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                    }
                    levels.forEach { level ->
                        val levelTasks = level.practice.mapIndexed { index, _ -> "L${level.number}_${index}" }
                        val levelDone = levelTasks.count { completed.contains(it) }
                        Card(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp).border(1.dp, if (expanded == level.number) cyan.copy(alpha = .65f) else Color(0xFF20394B), RoundedCornerShape(16.dp)),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF0A1929)),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Column(Modifier.clickable { expanded = if (expanded == level.number) 0 else level.number }.padding(14.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(42.dp).background(Color(0xFF102B40), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                                        Text("0${level.number}", color = cyan, fontWeight = FontWeight.Bold)
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text("LEVEL ${level.number}  •  ${level.title}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                        Text(level.subtitle, color = Color(0xFF91AFC2), fontSize = 12.sp)
                                    }
                                    Text("$levelDone/2", color = cyan, fontSize = 12.sp)
                                }
                                if (expanded == level.number) {
                                    Spacer(Modifier.height(12.dp))
                                    Text("उद्दिष्ट", color = cyan, fontWeight = FontWeight.SemiBold)
                                    Text(level.outcome, color = Color(0xFFD4E5F0), fontSize = 13.sp)
                                    Spacer(Modifier.height(8.dp))
                                    Text("शिकण्याचे मुद्दे", color = cyan, fontWeight = FontWeight.SemiBold)
                                    level.lessons.forEach { Text("• $it", color = Color(0xFFD4E5F0), fontSize = 13.sp, modifier = Modifier.padding(top = 3.dp)) }
                                    Spacer(Modifier.height(8.dp))
                                    Text("प्रॅक्टिकल मिशन्स", color = cyan, fontWeight = FontWeight.SemiBold)
                                    level.practice.forEachIndexed { index, task ->
                                        val key = "L${level.number}_${index}"
                                        Row(Modifier.fillMaxWidth().clickable {
                                            if (completed.contains(key)) completed.remove(key) else completed.add(key)
                                            prefs.edit().putStringSet("completed", completed.toSet()).apply()
                                        }.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Checkbox(checked = completed.contains(key), onCheckedChange = { checked ->
                                                if (checked) completed.add(key) else completed.remove(key)
                                                prefs.edit().putStringSet("completed", completed.toSet()).apply()
                                            })
                                            Text(task, color = Color(0xFFD4E5F0), fontSize = 13.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text("सुरक्षा नियम: पैसे खर्च करणारी, संदेश पाठवणारी, खाते बदलणारी किंवा बाह्य कृती करणारी automation स्पष्ट मानवी मंजुरीशिवाय चालवू नका.", color = Color(0xFFFFC978), fontSize = 12.sp)
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
}
