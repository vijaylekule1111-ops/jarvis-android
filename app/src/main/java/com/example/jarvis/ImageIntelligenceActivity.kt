package com.example.jarvis

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.util.Base64
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val IMAGE_API = "https://jarvis-android-sigma.vercel.app/api/image-intelligence"
private const val HISTORY_PREFS = "jarvis_image_history"
private const val HISTORY_KEY = "items"
private const val RETENTION_MS = 30L * 24 * 60 * 60 * 1000

class ImageIntelligenceActivity : ComponentActivity() {
    private var selectedBitmap by mutableStateOf<Bitmap?>(null)
    private var selectedOrigin by mutableStateOf("")

    private val cameraLauncher = registerForActivityResult(ActivityResultContracts.TakePicturePreview()) { bitmap ->
        if (bitmap != null) {
            selectedBitmap = bitmap
            selectedOrigin = "CAMERA"
        }
    }

    private val galleryLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) loadGalleryImage(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            var query by remember { mutableStateOf("") }
            var question by remember { mutableStateOf("या फोटोमध्ये नेमके काय दिसते? मजकूर, वस्तू आणि महत्त्वाचे तपशील सांगा.") }
            var busy by remember { mutableStateOf(false) }
            var status by remember { mutableStateOf("IMAGE INTELLIGENCE READY") }
            var answer by remember { mutableStateOf("") }
            var searchResults by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
            var history by remember { mutableStateOf(readHistory()) }
            val cyan = Color(0xFF45D7FF)
            MaterialTheme(colorScheme = darkColorScheme(
                background = Color(0xFF050B16), surface = Color(0xFF0B1A2B),
                primary = cyan, onBackground = Color.White, onSurface = Color.White
            )) {
                Column(Modifier.fillMaxSize().padding(16.dp)) {
                    Text("JARVIS • IMAGE INTELLIGENCE", color = cyan, fontSize = 17.sp)
                    Text(status, color = Color(0xFF9AB4C9), fontSize = 10.sp)
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { cameraLauncher.launch(null) }, modifier = Modifier.weight(1f)) { Text("📷 CAMERA") }
                        OutlinedButton(onClick = { galleryLauncher.launch("image/*") }, modifier = Modifier.weight(1f)) { Text("＋ GALLERY") }
                    }
                    selectedBitmap?.let { bitmap ->
                        Spacer(Modifier.height(10.dp))
                        Image(bitmap.asImageBitmap(), "Selected image", Modifier.fillMaxWidth().heightIn(max = 210.dp), contentScale = ContentScale.Fit)
                        Text("SOURCE: $selectedOrigin", color = cyan, fontSize = 10.sp)
                        OutlinedTextField(question, { question = it }, Modifier.fillMaxWidth(), label = { Text("Ask about this image") })
                        Button(onClick = {
                            busy = true; status = "ANALYZING IMAGE…"
                            Thread {
                                val result = runCatching { analyzeImage(bitmap, question) }
                                runOnUiThread {
                                    busy = false
                                    result.onSuccess { response ->
                                        answer = response.optString("reply")
                                        status = "ANALYSIS COMPLETE • DEVICE HISTORY SAVED"
                                        saveHistory(bitmap, selectedOrigin, question, answer)
                                        history = readHistory()
                                    }.onFailure { error ->
                                        status = "ANALYSIS FAILED • DETAILS SHOWN BELOW"
                                        answer = "IMAGE ANALYSIS ERROR\n" + formatDiagnostic(error)
                                    }
                                }
                            }.start()
                        }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text(if (busy) "ANALYZING…" else "ANALYZE IMAGE") }
                    }
                    if (answer.isNotBlank()) {
                        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color(0xFF0B1A2B))) {
                            Text(answer, Modifier.padding(12.dp).heightIn(max = 190.dp).verticalScroll(rememberScrollState()), color = Color.White)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text("WEB IMAGE SEARCH", color = cyan, fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(query, { query = it }, Modifier.weight(1f), singleLine = true, placeholder = { Text("Search images…") })
                        Button(onClick = {
                            if (query.isNotBlank()) {
                                busy = true; status = "SEARCHING IMAGES…"
                                Thread {
                                    val result = runCatching { searchImages(query) }
                                    runOnUiThread {
                                        busy = false
                                        result.onSuccess { data ->
                                            val items = data.optJSONArray("results") ?: JSONArray()
                                            searchResults = (0 until items.length()).mapNotNull { items.optJSONObject(it) }
                                            status = "IMAGE SEARCH • ${searchResults.size} RESULTS"
                                        }.onFailure { error ->
                                            status = "IMAGE SEARCH FAILED • DETAILS SHOWN BELOW"
                                            answer = "IMAGE SEARCH ERROR\n" + formatDiagnostic(error)
                                        }
                                    }
                                }.start()
                            }
                        }, enabled = !busy) { Text("SEARCH") }
                    }
                    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(searchResults) { item ->
                            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF0B1A2B))) {
                                Column(Modifier.padding(10.dp)) {
                                    Text(item.optString("title"), color = Color.White)
                                    Text(item.optString("source"), color = cyan, fontSize = 10.sp)
                                    Text("OPEN SOURCE ↗", color = cyan, fontSize = 11.sp,
                                        modifier = Modifier.padding(top = 5.dp).then(Modifier))
                                    Text(item.optString("sourceUrl"), color = Color(0xFF9AB4C9), fontSize = 9.sp)
                                    TextButton(onClick = { openUrl(item.optString("sourceUrl")) }) { Text("OPEN ORIGINAL SOURCE") }
                                }
                            }
                        }
                        item {
                            Spacer(Modifier.height(8.dp))
                            Row {
                                Text("IMAGE HISTORY • 30 DAYS", color = cyan, modifier = Modifier.weight(1f))
                                TextButton(onClick = { clearHistory(); history = emptyList(); answer = "" }) { Text("CLEAR ALL") }
                            }
                        }
                        items(history) { entry ->
                            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF0B1A2B))) {
                                Column(Modifier.padding(10.dp)) {
                                    Text(entry.optString("date"), color = cyan, fontSize = 10.sp)
                                    Text(entry.optString("origin") + " • " + entry.optString("question"), color = Color.White, fontSize = 11.sp)
                                    Text(entry.optString("answer"), color = Color(0xFFD8EAF2), fontSize = 11.sp)
                                    TextButton(onClick = { deleteHistoryEntry(entry.optString("id")); history = readHistory() }) { Text("DELETE ENTRY") }
                                }
                            }
                        }
                    }
                    Text("Images and history remain on this device. Images are sent to the AI provider only when you tap ANALYZE. Search results belong to their original publishers.",
                        color = Color(0xFF9AB4C9), fontSize = 9.sp)
                }
            }
        }
    }


    private fun formatDiagnostic(error: Throwable): String {
        val parts = mutableListOf<String>()
        var current: Throwable? = error
        var depth = 0
        while (current != null && depth < 4) {
            val detail = current.message?.takeIf { it.isNotBlank() } ?: "(no message)"
            parts += current.javaClass.simpleName + ": " + detail
            current = current.cause
            depth++
        }
        return parts.joinToString("\\nCaused by: ")
    }

    private fun loadGalleryImage(uri: Uri) {
        runCatching { contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } }
            .onSuccess { bitmap ->
                if (bitmap != null) { selectedBitmap = bitmap; selectedOrigin = "GALLERY" }
                else Toast.makeText(this, "Could not read that image.", Toast.LENGTH_LONG).show()
            }
            .onFailure { Toast.makeText(this, "Could not open image: ${it.message}", Toast.LENGTH_LONG).show() }
    }

    private fun analyzeImage(bitmap: Bitmap, question: String): JSONObject {
        // Vercel Functions reject request bodies above 4.5 MB before the handler runs.
        // Base64 adds ~33% overhead, so resize and compress to keep the full JSON body safely below that limit.
        val maxDimension = 1280
        val scale = minOf(1f, maxDimension.toFloat() / maxOf(bitmap.width, bitmap.height))
        val uploadBitmap = if (scale < 1f) {
            Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt().coerceAtLeast(1),
                (bitmap.height * scale).toInt().coerceAtLeast(1), true)
        } else bitmap
        val bytes = ByteArrayOutputStream().use { out ->
            var quality = 76
            do {
                out.reset()
                uploadBitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
                quality -= 8
            } while (out.size() > 2_500_000 && quality >= 44)
            out.toByteArray()
        }
        require(bytes.size <= 2_500_000) {
            "Image could not be compressed below the safe upload limit. Choose a smaller image."
        }
        val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
        val body = JSONObject().put("action", "analyze").put("mime", "image/jpeg")
            .put("image", "data:image/jpeg;base64,$encoded").put("question", question)
        return post(body)
    }

    private fun searchImages(query: String): JSONObject =
        post(JSONObject().put("action", "search").put("query", query))

    private fun post(body: JSONObject): JSONObject {
        val connection = URL(IMAGE_API).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 20000
            connection.readTimeout = 90000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val response = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty().trim()
            if (response.isBlank()) {
                throw IllegalStateException("Image service returned an empty response (HTTP $code).")
            }

            // The API normally returns a JSON object. Some proxy/runtime failures return
            // plain text (for example, a Vercel error page); never force-cast that to JSONObject.
            val parsed = runCatching { JSONTokener(response).nextValue() }.getOrElse {
                throw IllegalStateException("Image service returned an unreadable response (HTTP $code).")
            }
            val json = when (parsed) {
                is JSONObject -> parsed
                is String -> {
                    if (code !in 200..299) {
                        throw IllegalStateException(parsed.take(300).ifBlank { "Image service failed (HTTP $code)." })
                    }
                    if (body.optString("action") == "analyze") {
                        // Accept a plain-text model response as the analysis reply.
                        JSONObject().put("reply", parsed)
                    } else {
                        throw IllegalStateException("Image search returned a non-JSON response. Please try again.")
                    }
                }
                is JSONArray -> throw IllegalStateException("Image service returned a JSON array; an object was expected.")
                else -> throw IllegalStateException("Image service returned an unsupported response type.")
            }

            if (code !in 200..299) {
                val message = json.optString("error").ifBlank { "Image service failed (HTTP $code)." }
                throw IllegalStateException(message.take(300))
            }
            return json
        } finally { connection.disconnect() }
    }

    private fun readHistory(): List<JSONObject> {
        val now = System.currentTimeMillis()
        val prefs = getSharedPreferences(HISTORY_PREFS, MODE_PRIVATE)
        val old = runCatching { JSONArray(prefs.getString(HISTORY_KEY, "[]")) }.getOrElse { JSONArray() }
        val fresh = JSONArray()
        val list = mutableListOf<JSONObject>()
        for (i in 0 until old.length()) {
            val item = old.optJSONObject(i) ?: continue
            if (now - item.optLong("timestamp") <= RETENTION_MS) {
                fresh.put(item); list.add(item)
            } else File(filesDir, item.optString("file")).delete()
        }
        prefs.edit().putString(HISTORY_KEY, fresh.toString()).apply()
        return list.reversed()
    }

    private fun saveHistory(bitmap: Bitmap, origin: String, question: String, answer: String) {
        val directory = File(filesDir, "image-history").apply { mkdirs() }
        val id = System.currentTimeMillis().toString()
        val file = File(directory, "$id.jpg")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 78, it) }
        val items = JSONArray()
        readHistory().asReversed().forEach { items.put(it) }
        items.put(JSONObject().put("id", id).put("file", "image-history/$id.jpg")
            .put("timestamp", System.currentTimeMillis())
            .put("date", SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()).format(Date()))
            .put("origin", origin).put("question", question.take(500)).put("answer", answer.take(6000)))
        getSharedPreferences(HISTORY_PREFS, MODE_PRIVATE).edit().putString(HISTORY_KEY, items.toString()).apply()
        readHistory()
    }

    private fun deleteHistoryEntry(id: String) {
        val old = JSONArray(getSharedPreferences(HISTORY_PREFS, MODE_PRIVATE).getString(HISTORY_KEY, "[]"))
        val keep = JSONArray()
        for (i in 0 until old.length()) {
            val item = old.optJSONObject(i) ?: continue
            if (item.optString("id") == id) File(filesDir, item.optString("file")).delete() else keep.put(item)
        }
        getSharedPreferences(HISTORY_PREFS, MODE_PRIVATE).edit().putString(HISTORY_KEY, keep.toString()).apply()
    }

    private fun clearHistory() {
        File(filesDir, "image-history").deleteRecursively()
        getSharedPreferences(HISTORY_PREFS, MODE_PRIVATE).edit().remove(HISTORY_KEY).apply()
    }

    private fun openUrl(url: String) {
        if (!url.startsWith("https://")) return
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
            .onFailure { Toast.makeText(this, "Could not open source.", Toast.LENGTH_SHORT).show() }
    }
}
