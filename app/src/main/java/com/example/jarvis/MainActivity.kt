package com.example.jarvis

import android.Manifest
import android.app.role.RoleManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import android.content.pm.PackageManager
import android.provider.ContactsContract
import android.os.Bundle
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.os.Build
import android.widget.Toast
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.*
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import java.util.Locale
import java.text.SimpleDateFormat
import java.util.Date
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONArray
import org.json.JSONObject
import com.example.jarvis.security.KeystoreMacManager
import com.example.jarvis.security.SharedContextLedger

private val Navy = Color(0xFF050B16)
private val Panel = Color(0xFF0B1A2B)
private val Cyan = Color(0xFF45D7FF)
private val Muted = Color(0xFF9AB4C9)
private const val JARVIS_API_URL = "https://jarvis-android-sigma.vercel.app/api/chat"

class MainActivity : ComponentActivity(), TextToSpeech.OnInitListener {
    companion object {
        const val EXTRA_VOICE_COMMAND = "com.example.jarvis.EXTRA_VOICE_COMMAND"
        const val EXTRA_REPLY_TO_PACKAGE = "com.example.jarvis.EXTRA_REPLY_TO_PACKAGE"
        const val EXTRA_MESSAGE_ID = "com.example.jarvis.EXTRA_MESSAGE_ID"
        const val EXTRA_SENDER_ID = "com.example.jarvis.EXTRA_SENDER_ID"
        const val EXTRA_TEAM_SCRIPT = "com.example.jarvis.EXTRA_TEAM_SCRIPT"
        const val EXTRA_TEAM_INDEX = "com.example.jarvis.EXTRA_TEAM_INDEX"
    }
    private var offlineQwen: OfflineQwenEngine? = null
    private val contextLedger by lazy { SharedContextLedger(this) }
    private var pendingExternalCommand by mutableStateOf<String?>(null)
    private var pendingIncomingReplyTo: String? = null
    private var pendingIncomingMessageId: String? = null
    private var pendingExternalMessageId: String? = null
    private var pendingExternalSender: String? = null
    private var pendingTeamScript: String? = null
    private var pendingTeamIndex: Int = 0
    private var teamLanguageTag: String = "hi-IN"
    private var councilTranscript by mutableStateOf<List<Pair<String, String>>>(emptyList())
    private var activeTeamSpeaker by mutableStateOf<String?>(null)
    private val pendingTeamQuestionIds = mutableMapOf<String, String>()
    private var teamQuestionReceived = 0
    private var activeTeamQuestion: String? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var startupAudioTrack: AudioTrack? = null
    private var languageTag = "mr-IN"
    private var onVoiceResult: ((String) -> Unit)? = null
    private var pendingContactsPermissionAction: (() -> Unit)? = null

    private val contactsPermissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) pendingContactsPermissionAction?.invoke()
        else Toast.makeText(this, "JARVIS needs Contacts permission to search contacts.", Toast.LENGTH_LONG).show()
        pendingContactsPermissionAction = null
    }

    private val speechLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == RESULT_OK) {
                val text = result.data
                    ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                    ?.firstOrNull()
                setOrbState(WakeWordService.STATE_IDLE)
                if (!text.isNullOrBlank()) onVoiceResult?.invoke(text)
            }
        }

    private val micPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) launchSpeech()
        }

    private val wakePermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
            val micGranted = grants[Manifest.permission.RECORD_AUDIO]
                ?: (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
            val notificationsGranted = Build.VERSION.SDK_INT < 33 ||
                (grants[Manifest.permission.POST_NOTIFICATIONS]
                    ?: (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED))
            if (micGranted && notificationsGranted) {
                startWakeWordService()
            } else {
                Toast.makeText(this, "Microphone and notification permissions are needed for Hey JARVIS.", Toast.LENGTH_LONG).show()
            }
        }

    private fun requestWakeWordPermissions() {
        val permissions = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= 33) {
            permissions.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        val missing = permissions.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) startWakeWordService()
        else wakePermissionLauncher.launch(missing.toTypedArray())
    }

    private fun startWakeWordService() {
        val serviceIntent = Intent(this, WakeWordService::class.java)
            .setAction(WakeWordService.ACTION_START)
        try {
            ContextCompat.startForegroundService(this, serviceIntent)
            Toast.makeText(this, "Hey JARVIS background listening is starting.", Toast.LENGTH_SHORT).show()
        } catch (_: Exception) {
            Toast.makeText(this, "Could not start background listening. Open JARVIS and try again.", Toast.LENGTH_LONG).show()
        }
    }

    private fun setOrbState(state: String) {
        try {
            startService(Intent(this, WakeWordService::class.java)
                .setAction(WakeWordService.ACTION_SET_STATE)
                .putExtra(WakeWordService.EXTRA_ORB_STATE, state))
        } catch (_: Exception) { }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pendingExternalCommand = intent.getStringExtra(EXTRA_VOICE_COMMAND)
        pendingIncomingReplyTo = intent.getStringExtra(EXTRA_REPLY_TO_PACKAGE)
        pendingIncomingMessageId = intent.getStringExtra(EXTRA_MESSAGE_ID)
        pendingExternalMessageId = intent.getStringExtra(EXTRA_MESSAGE_ID)
        pendingExternalSender = intent.getStringExtra(EXTRA_SENDER_ID)
        pendingTeamScript = intent.getStringExtra(EXTRA_TEAM_SCRIPT)
        pendingTeamIndex = intent.getIntExtra(EXTRA_TEAM_INDEX, 0)
        tts = TextToSpeech(this, this)
        if (BuildConfig.FLAVOR == "jarvis") offlineQwen = OfflineQwenEngine(this)

        setContent {
            var language by remember { mutableStateOf("en-IN") }
            var coreMode by remember { mutableStateOf(when (BuildConfig.FLAVOR) { "ultron" -> "Ultron (Light)"; "maya" -> "Maya (Agni)"; "bijli" -> "Bijli (Electricity)"; else -> "Jarvis (Thunder)" }) }
            var coreMenuExpanded by remember { mutableStateOf(false) }
            var soundEffects by remember { mutableStateOf(true) }
            var reactorOutput by remember { mutableFloatStateOf(75f) }
            var input by remember { mutableStateOf("") }
            var status by remember { mutableStateOf("SYSTEM STANDBY") }
            var isLoading by remember { mutableStateOf(false) }
            var skipAutoRouteOnce by remember { mutableStateOf(false) }
            var aiMode by remember { mutableStateOf(if (BuildConfig.FLAVOR == "jarvis") getSharedPreferences("jarvis_ai_settings", MODE_PRIVATE).getString("ai_mode", "online") ?: "online" else "online") }
            var offlineReady by remember { mutableStateOf(false) }
            var offlineLoading by remember { mutableStateOf(false) }
            var offlineProgressText by remember { mutableStateOf("Qwen model not installed in JARVIS yet.") }
            var generatedDesign by remember { mutableStateOf<Bitmap?>(null) }
            var messages by remember {
                val assistantName = when (BuildConfig.FLAVOR) {
                    "ultron" -> "ULTRON"
                    "maya" -> "MAYA"
                    "bijli" -> "BIJLI"
                    else -> "JARVIS"
                }
                val initialMessage = when (BuildConfig.FLAVOR) {
                    "ultron" -> "ULTRON systems online. Awaiting commands."
                    "maya" -> "MAYA is online. Ready to call BIJLI."
                    "bijli" -> "BIJLI is online. What can I do for my lovely boss?"
                    else -> "Systems online, Sir. I am your starter assistant."
                }
                mutableStateOf(listOf(assistantName to initialMessage))
            }
            languageTag = language

            fun prepareOfflineQwen() {
                if (offlineLoading || offlineReady) return
                offlineLoading = true
                offlineProgressText = "Preparing Qwen download…"
                status = "SETTING UP OFFLINE AI"
                offlineQwen?.downloadAndLoad(
                    onProgress = { downloaded, total ->
                        val percent = if (total > 0L) (downloaded * 100L / total).coerceIn(0L, 100L) else 0L
                        runOnUiThread { offlineProgressText = "Downloading Qwen model: $percent%" }
                    },
                    onStatus = { message ->
                        runOnUiThread { offlineProgressText = message }
                    },
                    onReady = { result ->
                        runOnUiThread {
                            offlineLoading = false
                            result.onSuccess {
                                offlineReady = true
                                aiMode = "offline"
                                getSharedPreferences("jarvis_ai_settings", MODE_PRIVATE).edit().putString("ai_mode", "offline").apply()
                                offlineProgressText = "Qwen is loaded. Offline AI is ready."
                                status = "OFFLINE AI READY"
                                Toast.makeText(this@MainActivity, "Qwen offline AI is ready.", Toast.LENGTH_LONG).show()
                            }.onFailure { error ->
                                offlineProgressText = "Qwen setup failed: ${error.message ?: "Unknown error"}"
                                status = "OFFLINE AI ERROR"
                                Toast.makeText(this@MainActivity, offlineProgressText, Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                ) ?: run {
                    offlineLoading = false
                    offlineProgressText = "Offline engine is unavailable."
                }
            }

            LaunchedEffect(Unit) {
                if (BuildConfig.FLAVOR == "jarvis" && aiMode == "offline") {
                    prepareOfflineQwen()
                }
            }

            fun submitCommand(rawCommand: String) {
                val command = rawCommand.trim()
                val isTeamStatusProbe = BuildConfig.FLAVOR != "jarvis" &&
                    command.startsWith("LIVE TEAM STATUS CHECK", ignoreCase = true)
                // A status probe must still be answered when an assistant's normal
                // AI request is busy; it is a lightweight transport-level response.
                if (command.isBlank() || (isLoading && !isTeamStatusProbe)) return

                // A transport probe should not depend on cloud AI availability.
                // Reply locally and preserve the original message ID for correlation.
                if (isTeamStatusProbe) {
                    val assistantName = when (BuildConfig.FLAVOR) {
                        "ultron" -> "ULTRON"
                        "maya" -> "MAYA"
                        "bijli" -> "BIJLI"
                        else -> "ASSISTANT"
                    }
                    val probeReply = "$assistantName status: Active. Message received and processed."
                    messages = messages + ("YOU" to command) + (assistantName to probeReply)
                    input = ""
                    status = "TEAM STATUS • ACTIVE"
                    val replyTo = pendingIncomingReplyTo
                    val messageId = pendingIncomingMessageId
                    pendingIncomingReplyTo = null
                    pendingIncomingMessageId = null
                    if (!replyTo.isNullOrBlank() && !messageId.isNullOrBlank()) {
                        runCatching { sendAssistantReply(replyTo, probeReply, messageId) }
                            .onFailure {
                                Toast.makeText(this@MainActivity, "Could not return the status reply to JARVIS.", Toast.LENGTH_LONG).show()
                            }
                    }
                    speak(probeReply, language)
                    return
                }

                if (BuildConfig.FLAVOR == "jarvis") {
                    val normalizedCommand = command.lowercase(Locale.ROOT).replace(Regex("\\s+"), " ").trim()
                    val onlineModeCommands = setOf(
                        "switch to online mode", "enable online mode", "activate online mode",
                        "go online", "online mode", "ऑनलाइन मोड चालू करो", "ऑनलाइन मोड चालू करें",
                        "ऑनलाइन मोड सक्रिय करो", "ऑनलाइन मोड में जाओ", "ऑनलाइन मोड सुरू करा",
                        "ऑनलाइन मोड सुरू कर", "ऑनलाइन मोड चालू करा"
                    )
                    val offlineModeCommands = setOf(
                        "switch to offline mode", "enable offline mode", "activate offline mode",
                        "go offline", "offline mode", "ऑफलाइन मोड चालू करो", "ऑफलाइन मोड चालू करें",
                        "ऑफलाइन मोड सक्रिय करो", "ऑफलाइन मोड सुरू करा", "ऑफलाइन मोड सुरू कर"
                    )
                    if (normalizedCommand in onlineModeCommands) {
                        aiMode = "online"
                        getSharedPreferences("jarvis_ai_settings", MODE_PRIVATE).edit().putString("ai_mode", "online").apply()
                        val reply = "Online AI mode selected. New AI requests will use the Vercel/Groq backend. Say 'check online backend' to verify a live AI response."
                        messages = messages + ("YOU" to command) + ("JARVIS" to reply)
                        input = ""
                        status = "ONLINE AI SELECTED"
                        speak(reply, language)
                        return
                    }
                    if (normalizedCommand in offlineModeCommands) {
                        if (offlineReady) {
                            aiMode = "offline"
                            getSharedPreferences("jarvis_ai_settings", MODE_PRIVATE).edit().putString("ai_mode", "offline").apply()
                            val reply = "Offline AI mode activated. New AI requests will use the on-device Qwen model."
                            messages = messages + ("YOU" to command) + ("JARVIS" to reply)
                            input = ""
                            status = "OFFLINE AI SELECTED"
                            speak(reply, language)
                        } else {
                            messages = messages + ("YOU" to command) + ("JARVIS" to "Offline AI is not loaded yet. I am preparing the Qwen model; please wait for the ready confirmation.")
                            input = ""
                            prepareOfflineQwen()
                        }
                        return
                    }

                    val modeStatusCommand = normalizedCommand in setOf(
                        "mode status", "ai mode status", "current ai mode",
                        "which mode are you in", "are you online",
                        "are you connected to the online ai backend?"
                    )
                    if (modeStatusCommand) {
                        val reply = when {
                            aiMode == "offline" && offlineReady -> "Current mode: OFFLINE. The on-device Qwen model is loaded and ready."
                            aiMode == "offline" -> "Current mode: OFFLINE selected. The on-device Qwen model is not ready yet."
                            else -> "Current mode: ONLINE selected. This selects the Vercel/Groq backend, but a live connection has not yet been verified. Say 'check online backend' to test it."
                        }
                        messages = messages + ("YOU" to command) + ("JARVIS" to reply)
                        input = ""
                        status = "AI MODE STATUS"
                        speak(reply, language)
                        return
                    }

                    if (normalizedCommand in setOf(
                        "check online backend", "test online connection",
                        "verify online connection", "check backend connection"
                    )) {
                        val history = listOf("YOU" to "Reply with exactly: ONLINE_BACKEND_OK")
                        messages = messages + ("YOU" to command)
                        input = ""
                        isLoading = true
                        status = "VERIFYING VERCEL/GROQ BACKEND"
                        askJarvis(history, assistant = "jarvis", maxTokens = 24) { result ->
                            isLoading = false
                            result.fold(
                                onSuccess = {
                                    val reply = "Online backend verified: the Vercel endpoint responded and the Groq AI service generated a reply. Current mode: ONLINE backend available."
                                    messages = messages + ("JARVIS" to reply)
                                    status = "ONLINE BACKEND VERIFIED"
                                    speak(reply, language)
                                },
                                onFailure = { error ->
                                    val reply = "Online backend verification failed: ${error.message ?: "connection error"}. Online mode remains selected, but the backend is currently unreachable."
                                    messages = messages + ("JARVIS" to reply)
                                    status = "ONLINE BACKEND UNAVAILABLE"
                                    speak(reply, language)
                                }
                            )
                        }
                        return
                    }
                }

                if (BuildConfig.FLAVOR == "jarvis" &&
                    command.lowercase(Locale.ROOT) in setOf(
                        "security hmac self-test",
                        "test hmac",
                        "security mac self-test",
                        "test security mac",
                        "सिक्योरिटी मैक टेस्ट"
                    )) {
                    val manager = KeystoreMacManager()
                    val payload = "JARVIS-ANDROID-KEYSTORE-MAC-SELF-TEST".toByteArray(Charsets.UTF_8)
                    val criticalAlias = "jarvis.mac.critical.selftest"
                    val nonCriticalAlias = "jarvis.mac.noncritical.selftest"
                    val report = StringBuilder()
                    try {
                        try {
                            val critical = manager.createKey(criticalAlias, critical = true)
                            val criticalMac = manager.computeMac(criticalAlias, payload)
                            val criticalVerified = manager.verifyMac(criticalAlias, payload, criticalMac)
                            report.append("Critical HMAC: hardware-backed key available; self-test ")
                                .append(if (criticalVerified) "passed." else "FAILED.")
                        } catch (error: Exception) {
                            report.append("Critical HMAC: FAIL-CLOSED (")
                                .append(error.message ?: "hardware-backed key unavailable")
                                .append(").")
                        }
                        report.append(" ")
                        try {
                            val nonCritical = manager.createKey(nonCriticalAlias, critical = false)
                            val mac = manager.computeMac(nonCriticalAlias, payload)
                            val verified = manager.verifyMac(nonCriticalAlias, payload, mac)
                            report.append("Non-critical HMAC: ")
                                .append(if (nonCritical.hardwareBacked) "hardware-backed" else "software-backed Android Keystore")
                                .append("; self-test ")
                                .append(if (verified) "passed." else "FAILED.")
                        } catch (error: Exception) {
                            report.append("Non-critical MAC: unavailable (")
                                .append(error.message ?: "Keystore error")
                                .append(").")
                        }
                        report.append(" This is an Android HMAC (Message Authentication Code) test, not a macOS audit. It checks local Keystore capability only; it is not remote attestation or a DMA-resistance guarantee.")
                    } finally {
                        manager.deleteKey(criticalAlias)
                        manager.deleteKey(nonCriticalAlias)
                    }
                    val reply = report.toString()
                    messages = messages + ("YOU" to command) + ("JARVIS" to reply)
                    input = ""
                    status = "KEYSTORE MAC SELF-TEST"
                    speak(reply, language)
                    return
                }

                val ledgerEntriesMatch = Regex(
                    "^(?:show|display|list)\\s+(?:last\\s+)?(\\d{1,2})?\\s*(?:context\\s+)?ledger\\s+entries$",
                    RegexOption.IGNORE_CASE
                ).find(command.trim())
                if (BuildConfig.FLAVOR == "jarvis" && ledgerEntriesMatch != null) {
                    val requestedLimit = ledgerEntriesMatch.groupValues.getOrNull(1)
                        ?.toIntOrNull() ?: 10
                    val limit = requestedLimit.coerceIn(1, 100)
                    val reply = runCatching {
                        val verification = contextLedger.verify()
                        check(verification.valid) { verification.message }
                        val entries = contextLedger.getLastEntries(limit)
                        if (entries.isEmpty()) {
                            "Context ledger is valid, but it contains no entries."
                        } else {
                            val formatter = SimpleDateFormat("dd MMM yyyy HH:mm:ss", Locale.getDefault())
                            "Context ledger: VALID. Showing ${entries.size} newest entries (newest first).\\n" +
                                entries.joinToString("\\n\\n") { entry ->
                                    "#${entry.sequence} | ${formatter.format(Date(entry.timestamp))} | ${entry.eventType} | ${entry.actor}\\n${entry.payload}"
                                }
                        }
                    }.getOrElse { error ->
                        "Could not retrieve context ledger entries: ${error.message ?: "Unknown ledger error"}"
                    }
                    messages = messages + ("YOU" to command) + ("JARVIS" to reply)
                    input = ""
                    status = "CONTEXT LEDGER ENTRIES"
                    speak(reply, language)
                    return
                }

                if (BuildConfig.FLAVOR == "jarvis" &&
                    command.lowercase(Locale.ROOT) in setOf("verify context ledger", "context ledger status", "ledger status")) {
                    val result = runCatching { contextLedger.verify() }
                    val reply = result.fold(
                        onSuccess = { report ->
                            "Context ledger: ${if (report.valid) "VALID" else "INVALID"}. Entries: ${report.entries}. Hardware-backed key: ${report.hardwareBacked}. ${report.message}"
                        },
                        onFailure = { error ->
                            "Context ledger unavailable or verification failed: ${error.message ?: "Unknown Keystore error"}"
                        }
                    )
                    messages = messages + ("YOU" to command) + ("JARVIS" to reply)
                    input = ""
                    status = "CONTEXT LEDGER VERIFICATION"
                    speak(reply, language)
                    return
                }

                val addLedgerEntryMatch = Regex(
                    "^(?:add|write|record)\\s+context\\s+ledger\\s+(?:test\\s+)?entry\\s*:\\s*(.+)$",
                    RegexOption.IGNORE_CASE
                ).find(command.trim())
                if (BuildConfig.FLAVOR == "jarvis" && addLedgerEntryMatch != null) {
                    val payload = addLedgerEntryMatch.groupValues[1].trim()
                    val reply = runCatching {
                        require(payload.isNotBlank()) { "Ledger entry text cannot be blank." }
                        val result = contextLedger.append("manual.entry", "USER", payload)
                        val verification = contextLedger.verify()
                        check(verification.valid && verification.entries == result.entries) {
                            "Entry write did not pass read-back verification."
                        }
                        "Added and verified context ledger entry #${result.entries}: $payload"
                    }.getOrElse { error ->
                        "Context ledger entry was NOT added: ${error.message ?: "Unknown ledger error"}"
                    }
                    messages = messages + ("YOU" to command) + ("JARVIS" to reply)
                    input = ""
                    status = "CONTEXT LEDGER WRITE"
                    speak(reply, language)
                    return
                }

                if (command.startsWith("__INTERAPP_ACK__:", ignoreCase = true)) {
                    val messageId = command.substringAfter(":").trim()
                    val sender = pendingExternalSender?.substringAfterLast(".")?.uppercase(Locale.ROOT) ?: "ASSISTANT"
                    messages = messages + ("DELIVERY ACK" to "$sender received message ${messageId.take(8)}.")
                    input = ""
                    status = "MESSAGE DELIVERED • $sender"
                    pendingExternalMessageId = null
                    pendingExternalSender = null
                    pendingIncomingMessageId = null
                    return
                }

                if (command.startsWith("__INTERAPP_REPLY__:", ignoreCase = true)) {
                    val reply = command.substringAfter(":").trim()
                    val sender = pendingExternalSender?.substringAfterLast(".")?.uppercase(Locale.ROOT) ?: "ASSISTANT"
                    val messageId = pendingExternalMessageId?.take(8)?.let { " • $it" } ?: ""
                    val correlatedTeamName = pendingExternalMessageId?.let { pendingTeamQuestionIds.remove(it) }
                    messages = messages + ("$sender REPLY$messageId" to reply)
                    if (correlatedTeamName != null) {
                        teamQuestionReceived += 1
                        councilTranscript = councilTranscript + (correlatedTeamName to reply)
                        status = "TEAM ANSWERS • $teamQuestionReceived/3"
                        if (teamQuestionReceived == 3) {
                            val originalQuestion = activeTeamQuestion ?: "Summarize the three specialist answers."
                            val synthesisHistory = mutableListOf<Pair<String, String>>()
                            synthesisHistory.add("YOU" to """
                                The user's original question:
                                $originalQuestion

                                Combine the following three independent, actual specialist APK replies into one complete answer.
                                Preserve important differences, resolve contradictions carefully, identify any uncertainty,
                                and give a practical conclusion. Do not invent facts or claim tests that were not done.
                            """.trimIndent())
                            councilTranscript.forEach { (specialist, answer) ->
                                synthesisHistory.add(specialist to "Actual reply from $specialist APK:\n$answer")
                            }
                            messages = messages + ("JARVIS" to "All three actual specialist answers arrived. JARVIS is combining them into your final answer.")
                            isLoading = true
                            status = "TEAM QUESTION • SYNTHESIZING"
                            askJarvis(synthesisHistory, assistant = "jarvis") { synthesis ->
                                isLoading = false
                                synthesis.fold(
                                    onSuccess = { finalAnswer ->
                                        messages = messages + ("JARVIS • FINAL TEAM ANSWER" to finalAnswer)
                                        status = "TEAM QUESTION COMPLETE"
                                        activeTeamQuestion = null
                                        speak(finalAnswer, detectLanguageTag(originalQuestion + " " + finalAnswer))
                                    },
                                    onFailure = { error ->
                                        val fullReport = councilTranscript.joinToString("\n\n") { (specialist, answer) ->
                                            "$specialist:\n$answer"
                                        }
                                        messages = messages + ("JARVIS • TEAM REPORT" to "All three actual specialist replies arrived, but the final synthesis request failed (${error.message ?: "AI service unavailable"}). Here are their complete replies:\n\n$fullReport")
                                        status = "TEAM ANSWERS RECEIVED • SYNTHESIS UNAVAILABLE"
                                        activeTeamQuestion = null
                                    }
                                )
                            }
                        }
                        speak("$correlatedTeamName has sent its answer.", language)
                    } else {
                        status = "INTER-APP REPLY RECEIVED"
                        speak(reply, language)
                    }
                    input = ""
                    pendingExternalMessageId = null
                    pendingExternalSender = null
                    pendingIncomingMessageId = null
                    return
                }

                // Task-result messages travel BIJLI -> MAYA -> JARVIS.
                if (command.startsWith("__TASK_RESULT__:", ignoreCase = true)) {
                    val report = command.removePrefix("__TASK_RESULT__:")
                    messages = messages + ("TEAM REPORT" to report)
                    input = ""
                    status = "TASK RESULT RECEIVED"
                    if (BuildConfig.FLAVOR == "maya") {
                        try {
                            sendAssistantCommand("com.example.jarvis", "jarvis", "__TASK_RESULT__:$report")
                            speak("Boss, BIJLI has reported back. $report", language)
                        } catch (_: Exception) {
                            speak("Boss, BIJLI reported: $report", language)
                        }
                    } else if (BuildConfig.FLAVOR == "jarvis") {
                        speak("Boss, MAYA has relayed BIJLI's report. $report", language)
                    } else {
                        speak(report, language)
                    }
                    return
                }

                // Explicit TEAM COUNCIL / "ask the team" requests go to each real specialist APK.
                // Only UUID-correlated AI replies count; delivery acknowledgements do not.
                val isTeamQuestionRequest = BuildConfig.FLAVOR == "jarvis" && (
                    command.contains("TEAM COUNCIL", ignoreCase = true) ||
                    Regex("^(?:ask|question)\\s+(?:the\\s+)?team\\b", RegexOption.IGNORE_CASE).containsMatchIn(command.trim()) ||
                    Regex("^ask\\s+(?:ultron|maya|bijli).*(?:independently|separately)", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).containsMatchIn(command.trim())
                )
                if (isTeamQuestionRequest) {
                    if (pendingTeamQuestionIds.isNotEmpty()) {
                        messages = messages + ("JARVIS" to "A team question is already waiting for replies. Please wait for it to finish before starting another.")
                        input = ""
                        status = "TEAM QUESTION ALREADY RUNNING"
                        return
                    }
                    val targets = listOf(
                        Triple("ULTRON", "com.example.ultron", "ultron"),
                        Triple("MAYA", "com.example.maya", "maya"),
                        Triple("BIJLI", "com.example.bijli", "bijli")
                    )
                    councilTranscript = emptyList()
                    teamQuestionReceived = 0
                    activeTeamQuestion = command
                    messages = messages + ("YOU" to command) + ("JARVIS" to "Sending your question to the three specialist apps. I will count only their actual correlated AI answers.")
                    input = ""
                    status = "TEAM QUESTION • CONTACTING"
                    val handler = android.os.Handler(mainLooper)
                    targets.forEachIndexed { index, target ->
                        val (name, packageName, assistantId) = target
                        handler.postDelayed({
                            if (!isFinishing) {
                                val specialistPrompt = """
                                    You are $name, responding from your own specialist Android assistant app.
                                    Answer the user's question independently and directly. Give useful, accurate, practical advice.
                                    Do not pretend to be another assistant. Do not return a delivery acknowledgement.
                                    User's complete request:
                                    ${command.take(3500)}
                                """.trimIndent()
                                try {
                                    val id = sendAssistantCommand(packageName, assistantId, specialistPrompt, "com.example.jarvis")
                                    pendingTeamQuestionIds[id] = name
                                    messages = messages + ("JARVIS" to "$name question sent (${id.take(8)}). Waiting for its actual answer.")
                                } catch (error: Exception) {
                                    messages = messages + ("JARVIS" to "$name could not be contacted: ${error.message ?: "launch failed"}.")
                                }
                                if (index == targets.lastIndex) {
                                    status = "TEAM QUESTION • WAITING FOR 3 ANSWERS"
                                    handler.postDelayed({
                                        if (!isFinishing && pendingTeamQuestionIds.isNotEmpty()) {
                                            val missing = pendingTeamQuestionIds.values.toList()
                                            messages = messages + ("JARVIS" to "Team question timed out. No answer received from: ${missing.joinToString(", ")}. Received $teamQuestionReceived/3 actual answers.")
                                            status = "TEAM QUESTION • PARTIAL TIMEOUT"
                                        }
                                    }, 60000L)
                                }
                            }
                        }, index * 2500L)
                    }
                    return
                }

                // TEAM STATUS is a real cross-app probe, not a question for JARVIS's own model.
                // Each specialist receives an explicit command and must return its own response.
                val normalizedTeamStatus = command.trim()
                val isTeamStatusRequest = Regex(
                    "^(?:team\\s+status|check\\s+team\\s+status|team\\s+online\\s+status)\\b.*$",
                    RegexOption.IGNORE_CASE
                ).matches(normalizedTeamStatus)
                if (BuildConfig.FLAVOR == "jarvis" && isTeamStatusRequest) {
                    val targets = listOf(
                        Triple("ULTRON", "com.example.ultron", "ultron"),
                        Triple("MAYA", "com.example.maya", "maya"),
                        Triple("BIJLI", "com.example.bijli", "bijli")
                    )
                    messages = messages + ("YOU" to command) + ("JARVIS" to "Sending live status requests to all three specialist apps. Waiting for their actual replies...")
                    input = ""
                    status = "TEAM STATUS • CONTACTING SPECIALISTS"
                    messages = messages + ("JARVIS" to "I will contact each assistant one at a time so Android can open each app and deliver its request.")
                    val dispatchResults = mutableListOf<String>()
                    val dispatchHandler = android.os.Handler(mainLooper)
                    targets.forEachIndexed { index, target ->
                        val (name, packageName, assistantId) = target
                        dispatchHandler.postDelayed({
                            val probe = "LIVE TEAM STATUS CHECK. This is a direct message from JARVIS. Reply briefly as $name and confirm that this app received and processed this message. Do not claim another assistant is online. If you cannot answer, return the actual error."
                            try {
                                val messageId = sendAssistantCommand(packageName, assistantId, probe, "com.example.jarvis")
                                dispatchResults.add("$name request sent (${messageId.take(8)}).")
                            } catch (error: Exception) {
                                dispatchResults.add("$name could not be contacted: ${error.message ?: "launch failed"}.")
                            }
                            if (index == targets.lastIndex) {
                                val dispatchSummary = dispatchResults.joinToString(" ")
                                messages = messages + ("JARVIS" to "$dispatchSummary Actual online status will be confirmed only when each app's correlated reply arrives.")
                                speak("I have contacted ULTRON, MAYA and BIJLI one by one. I will report only the replies that return.", language)
                            }
                        }, index * 2500L)
                    }
                    return
                }

                val meetingCommand = command.lowercase(Locale.ROOT)
                    .replace(Regex("^[\\s,]*(?:hey\\s+)?jarvis[\\s,:-]*"), "").trim()
                val hindiTeamCommand =
                    Regex("(?=.*(?:ultron|maya|bijli|टीम|सभी असिस्टेंट|चारों असिस्टेंट))(?=.*(?:बातचीत|चर्चा|काउंसिल|मीटिंग|बहस|बुलाओ|शामिल))(?=.*(?:शुरू|करो|करें|बुलाओ|शामिल)).+", RegexOption.IGNORE_CASE)
                        .containsMatchIn(meetingCommand) ||
                    Regex("^(?:बातचीत|चर्चा|काउंसिल|मीटिंग|बहस)\\s+शुरू\\s+करो.*$", RegexOption.IGNORE_CASE)
                        .containsMatchIn(meetingCommand)
                val councilMatch = Regex(
                    "^(?:(?:please\\s+)?(?:start|begin|convene)\\s+(?:the\\s+)?team\\s+council|(?:let'?s\\s+)?convene\\s+(?:the\\s+)?team\\s+council|team\\s+council|council)(?:\\s+(?:about\\s+)?(.+))?$",
                    RegexOption.IGNORE_CASE
                ).find(meetingCommand)
                val councilTopic = councilMatch?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
                    ?: if (councilMatch != null) {
                        "Review current project status, identify blockers and risks, agree the next 30-day priorities, and assign measurable action items across JARVIS, ULTRON, MAYA, and BIJLI."
                    } else if (hindiTeamCommand) {
                        "ULTRON, MAYA और BIJLI के साथ टीम सहयोग, एक-दूसरे के जवाबों पर प्रतिक्रिया, सवाल और जरूरत पड़ने पर असहमति"
                    } else null
                if (BuildConfig.FLAVOR == "jarvis" && !councilTopic.isNullOrBlank()) {
                    val councilLanguage = detectLanguageTag(meetingCommand)
                    messages = messages + ("YOU" to command) + ("JARVIS" to "टीम चर्चा शुरू कर रहा हूँ। सभी assistant एक-एक करके अपनी राय देंगे।")
                    input = ""
                    status = "INTELLIGENT TEAM COUNCIL"
                    startIntelligentTeamCouncil(councilTopic, councilLanguage)
                    return
                }
                val debateTopic = Regex("^(?:team debate|debate with team|team debate about)\\s+(.+)$", RegexOption.IGNORE_CASE)
                    .find(meetingCommand)?.groupValues?.get(1)?.trim()
                if (BuildConfig.FLAVOR == "jarvis" && !debateTopic.isNullOrBlank()) {
                    messages = messages + ("YOU" to command) + ("JARVIS" to "I'll bring the team together for a debate about: $debateTopic")
                    input = ""
                    status = "AI TEAM DEBATE"
                    startSmartTeamDebate(debateTopic, language)
                    return
                }
                val discussionTopic = Regex("^(?:team discuss|discuss with team|team conversation about|team talk about)\\s+(.+)$", RegexOption.IGNORE_CASE)
                    .find(meetingCommand)?.groupValues?.get(1)?.trim()
                if (BuildConfig.FLAVOR == "jarvis" && !discussionTopic.isNullOrBlank()) {
                    messages = messages + ("YOU" to command) + ("JARVIS" to "I'll ask the whole team to discuss: $discussionTopic")
                    input = ""
                    status = "AI TEAM DISCUSSION"
                    startSmartTeamDiscussion(discussionTopic, language)
                    return
                }
                if (BuildConfig.FLAVOR == "jarvis" &&
                    meetingCommand in listOf("start team meeting", "team meeting", "start meeting", "begin team meeting")) {
                    messages = messages + ("YOU" to command) + ("JARVIS" to "Starting team communication. Stand by.")
                    input = ""
                    status = "TEAM MEETING"
                    startTeamMeeting(language)
                    return
                }

                if (BuildConfig.FLAVOR == "jarvis" && !skipAutoRouteOnce) {
                    // AI selects the best path: JARVIS, one real specialist APK, or all three.
                    messages = messages + ("JARVIS" to "Checking which response path will give you the best answer...")
                    input = ""
                    isLoading = true
                    status = "AI ROUTER • ANALYSING REQUEST"
                    val routingPrompt = """
                        You are the request-routing controller for a four-app Android assistant system.
                        Choose exactly ONE route:
                        DIRECT, ULTRON, MAYA, BIJLI, or TEAM.

                        DIRECT: default route for everyday conversation, general knowledge, Wikipedia-style explanations, definitions, history, science, geography, current affairs, politics, elections, latest news, translations, summaries, and ordinary advice. JARVIS handles these directly and may use live web research; do NOT send these to a specialist just because they contain "how", "what", "latest", or a question mark.
                        ULTRON: only when the user needs hands-on technical analysis such as cybersecurity, software engineering, Android debugging, technical architecture, device/network troubleshooting, or technical risk analysis.
                        MAYA: only when the user explicitly needs substantial planning, multi-source research synthesis, strategic comparisons, writing strategy, or balanced decision analysis beyond an ordinary answer.
                        BIJLI: only when the user asks for a practical operation, implementation, device/app action, execution checklist, or test procedure that BIJLI can actually perform or guide.
                        TEAM: reserve for genuinely complex, multi-disciplinary design/build/research/strategy tasks where independent specialist contributions materially improve the answer. Never choose TEAM for casual questions or ordinary current-affairs lookups.
                        If uncertain, choose DIRECT. Safety-critical or urgent requests: DIRECT, so JARVIS can respond immediately.
                        Return only one route word, with no explanation or punctuation.

                        USER REQUEST:
                        ${command.take(3500)}
                    """.trimIndent()
                    askJarvis(listOf("YOU" to routingPrompt), assistant = "jarvis", maxTokens = 24) { routeResult ->
                        isLoading = false
                        val routeText = routeResult.getOrNull()?.trim()?.uppercase(Locale.ROOT)
                            ?.replace(Regex("[^A-Z]"), "").orEmpty()
                        val route = listOf("DIRECT", "ULTRON", "MAYA", "BIJLI", "TEAM")
                            .firstOrNull { routeText.contains(it) } ?: "DIRECT"
                        when (route) {
                            "DIRECT" -> {
                                messages = messages + ("JARVIS" to "JARVIS will answer this request directly.")
                                skipAutoRouteOnce = true
                                submitCommand(command)
                                skipAutoRouteOnce = false
                            }
                            "TEAM" -> {
                                messages = messages + ("JARVIS" to "This needs multiple specialists. Contacting the real ULTRON, MAYA and BIJLI apps one by one.")
                                submitCommand("ask team independently: $command")
                            }
                            else -> {
                                val target = when (route) {
                                    "ULTRON" -> Triple("ULTRON", "com.example.ultron", "ultron")
                                    "MAYA" -> Triple("MAYA", "com.example.maya", "maya")
                                    else -> Triple("BIJLI", "com.example.bijli", "bijli")
                                }
                                val (name, packageName, assistantId) = target
                                messages = messages + ("YOU" to command)
                                val specialistPrompt = """
                                    You are $name, answering from your own installed Android assistant app.
                                    JARVIS selected you as the best specialist for this request.
                                    Give a complete, accurate, useful answer. Be clear about uncertainty.
                                    Do not claim that other assistants answered.
                                    User request:
                                    ${command.take(3500)}
                                """.trimIndent()
                                try {
                                    val messageId = sendAssistantCommand(packageName, assistantId, specialistPrompt, "com.example.jarvis")
                                    messages = messages + ("JARVIS" to "Routed to $name. Waiting for its actual reply from the installed app (message ${messageId.take(8)}).")
                                    status = "AI ROUTER • WAITING FOR $name"
                                } catch (error: Exception) {
                                    messages = messages + ("JARVIS" to "Could not contact $name (${error.message ?: "launch failed"}). JARVIS will answer directly instead.")
                                    skipAutoRouteOnce = true
                                    submitCommand(command)
                                    skipAutoRouteOnce = false
                                }
                            }
                        }
                    }
                    return
                }

                val visualPrompt = extractVisualDesignPrompt(meetingCommand)
                if (!visualPrompt.isNullOrBlank()) {
                    messages = messages + ("YOU" to command) + ("JARVIS" to "I'll create a visual concept for: $visualPrompt")
                    input = ""
                    status = "VISUAL DESIGN GENERATION"
                    isLoading = true
                    generatedDesign = null
                    generateVisualDesign(visualPrompt) { result ->
                        isLoading = false
                        result.onSuccess { bitmap ->
                            generatedDesign = bitmap
                            messages = messages + ("JARVIS" to "Your visual concept is ready. Review it below. This is a concept image, not a measured construction drawing.")
                            status = "VISUAL DESIGN READY"
                            speak("Your design is ready, Boss. Please review the concept on screen.", language)
                        }.onFailure { error ->
                            val message = error.message ?: "Image generation failed."
                            messages = messages + ("JARVIS" to message)
                            status = "DESIGN GENERATION ERROR"
                            speak(message, language)
                        }
                    }
                    return
                }

                val accessibilityReply = handleAccessibilityCommand(command)
                if (accessibilityReply != null) {
                    messages = messages + ("YOU" to command) + ("JARVIS" to accessibilityReply)
                    input = ""
                    status = "ANDROID ACCESSIBILITY CONTROL"
                    speak(accessibilityReply, language)
                    return
                }

                val mayaReply = handleMayaControlCommand(command)
                if (mayaReply != null) {
                    messages = messages + ("YOU" to command) + ("MAYA" to mayaReply)
                    input = ""
                    status = "BIJLI CONTROL"
                    speak(mayaReply, language)
                    return
                }

                val ultronReply = handleMasterControlCommand(command)
                if (ultronReply != null) {
                    messages = messages + ("YOU" to command) + ("JARVIS" to ultronReply)
                    input = ""
                    status = "ULTRON CONTROL"
                    speak(ultronReply, language)
                    return
                }

                val lockReply = handleDeviceLockCommand(command)
                if (lockReply != null) {
                    messages = messages + ("YOU" to command) + ("JARVIS" to lockReply)
                    input = ""
                    status = "DEVICE SECURITY ACTION"
                    speak(lockReply, language)
                    return
                }

                val deviceReply = handleCameraCommand(command)
                if (deviceReply != null) {
                    messages = messages + ("YOU" to command) + ("JARVIS" to deviceReply)
                    input = ""
                    status = "CAMERA ACTION"
                    speak(deviceReply, language)
                    return
                }

                if (handleContactCommand(command) { reply ->
                    messages = messages + ("YOU" to command) + ("JARVIS" to reply)
                    status = "CONTACT ACTION"
                    speak(reply, language)
                }) {
                    input = ""
                    return
                }

                val appReply = openAppCommand(command)
                if (appReply != null) {
                    messages = messages + ("YOU" to command) + ("JARVIS" to appReply)
                    input = ""
                    status = "ANDROID APP ACTION"
                    speak(appReply, language)
                    if (BuildConfig.FLAVOR == "bijli") {
                        val outcome = if (appReply.startsWith("Opening ", ignoreCase = true)) "SUCCESS" else "FAILED"
                        val report = "BIJLI $outcome: $appReply"
                        android.os.Handler(mainLooper).postDelayed({
                            try {
                                sendAssistantCommand("com.example.maya", "maya", "__TASK_RESULT__:$report")
                            } catch (_: Exception) {
                                Toast.makeText(this@MainActivity, "Could not report the task result to MAYA.", Toast.LENGTH_LONG).show()
                            }
                        }, 900L)
                    }
                    return
                }

                val updatedMessages = messages + ("YOU" to command)
                messages = updatedMessages
                input = ""
                status = "CONNECTING TO AI..."
                isLoading = true
                setOrbState(WakeWordService.STATE_THINKING)

                val handleAiResult: (Result<String>) -> Unit = { result ->
                    isLoading = false
                    result.onSuccess { reply ->
                        val asksTeamStructure = Regex("\\b(team|structure|roles?|assistants?)\\b", RegexOption.IGNORE_CASE).containsMatchIn(command) &&
                            listOf("JARVIS", "ULTRON", "MAYA", "BIJLI").all { command.contains(it, ignoreCase = true) }
                        val falselyDeniesTeam = Regex("single[ ,-]+unified|only one assistant|not part of my system|fictional antagonist|marvel cinematic universe", RegexOption.IGNORE_CASE).containsMatchIn(reply)
                        val finalReply = if (BuildConfig.FLAVOR == "jarvis" && asksTeamStructure && falselyDeniesTeam) {
                            "Sir, this project has four separate Android assistant apps: JARVIS (com.example.jarvis), ULTRON (com.example.ultron), MAYA (com.example.maya), and BIJLI (com.example.bijli). JARVIS coordinates the team; ULTRON handles cybersecurity, technical architecture, and risk; MAYA handles strategy, planning, and balanced analysis; BIJLI handles execution, implementation, and testing. The apps support Android intent-based command-and-reply routing. Team Council is coordinated by JARVIS, which generates the assistants' contributions sequentially and displays them in the written transcript."
                        } else reply
                        messages = messages + ("JARVIS" to finalReply)
                        status = if (aiMode == "offline") "OFFLINE AI RESPONSE READY" else "AI RESPONSE READY"
                        val replyTo = pendingIncomingReplyTo
                        val messageId = pendingIncomingMessageId
                        pendingIncomingReplyTo = null
                        pendingIncomingMessageId = null
                        if (!replyTo.isNullOrBlank()) {
                            try { sendAssistantReply(replyTo, finalReply, messageId) } catch (_: Exception) {
                                Toast.makeText(this@MainActivity, "Could not return the assistant reply to JARVIS.", Toast.LENGTH_LONG).show()
                            }
                        }
                        speak(finalReply, detectLanguageTag(command + " " + finalReply))
                    }.onFailure { error ->
                        val failureReply = "Sorry, Sir. " + (error.message ?: "Connection failed.")
                        messages = messages + ("JARVIS" to failureReply)
                        status = "AI ERROR"
                        val replyTo = pendingIncomingReplyTo
                        val messageId = pendingIncomingMessageId
                        pendingIncomingReplyTo = null
                        pendingIncomingMessageId = null
                        if (!replyTo.isNullOrBlank()) runCatching { sendAssistantReply(replyTo, failureReply, messageId) }
                        setOrbState(WakeWordService.STATE_IDLE)
                    }
                }
                if (BuildConfig.FLAVOR == "jarvis" && aiMode == "offline") {
                    offlineQwen?.send(command) { result ->
                        runOnUiThread { handleAiResult(result) }
                    } ?: handleAiResult(Result.failure(IllegalStateException("Offline Qwen is unavailable.")))
                } else {
                    askJarvis(updatedMessages.takeLast(12), callback = handleAiResult)
                }
            }

            onVoiceResult = { recognized ->
                input = recognized
                status = "VOICE COMMAND RECEIVED • SENDING TO AI"
                submitCommand(recognized)
            }

            val incomingVoiceCommand = pendingExternalCommand
            val incomingMessageId = pendingIncomingMessageId
            LaunchedEffect(incomingVoiceCommand, incomingMessageId) {
                if (!incomingVoiceCommand.isNullOrBlank()) {
                    val replyTo = pendingIncomingReplyTo
                    if (!replyTo.isNullOrBlank() && !incomingMessageId.isNullOrBlank() && BuildConfig.FLAVOR != "jarvis") {
                        runCatching { sendAssistantAck(replyTo, incomingMessageId) }
                    }
                    val deactivateThisApp = when (BuildConfig.FLAVOR) {
                        "ultron" -> incomingVoiceCommand.equals("deactivate ultron", ignoreCase = true)
                        "maya" -> incomingVoiceCommand.equals("deactivate maya", ignoreCase = true)
                        "bijli" -> incomingVoiceCommand.equals("deactivate bijli", ignoreCase = true)
                        else -> false
                    }
                    if (deactivateThisApp) finish() else submitCommand(incomingVoiceCommand)
                    pendingExternalCommand = null
                }
            }

            val accent = when (BuildConfig.FLAVOR) {
                "maya" -> Color(0xFFFF7A24)
                "bijli" -> Color(0xFF8B5CF6)
                "ultron" -> Color(0xFFE0B52F)
                else -> Color(0xFF168BDE)
            }
            val screenBackground = Color(0xFF031421)
            MaterialTheme(colorScheme = darkColorScheme(
                primary = accent, background = screenBackground, surface = Color(0xFF071D2D),
                onBackground = Color(0xFFEAF6FF), onSurface = Color(0xFFEAF6FF)
            )) {
                Surface(Modifier.fillMaxSize(), color = screenBackground) {
                    Column(
                        Modifier.fillMaxSize().drawBehind {
                            val w = size.width
                            val h = size.height
                            val glow = Color(0xFF11D9EE)
                            drawRect(Color(0xFF030A16))
                            for (i in 0..12) {
                                val x = w * i / 12f
                                drawLine(glow.copy(alpha = 0.10f), Offset(w * 0.5f, h * 0.24f), Offset(x, h * 0.52f), 1.dp.toPx())
                                drawLine(glow.copy(alpha = 0.07f), Offset(w * 0.5f, h * 0.52f), Offset(x, h), 1.dp.toPx())
                            }
                            for (i in 0..8) {
                                val y = h * (0.25f + i * 0.055f)
                                drawLine(glow.copy(alpha = 0.055f), Offset(0f, y), Offset(w, y), 1.dp.toPx())
                            }
                            drawRoundRect(glow.copy(alpha = 0.10f), Offset(w * 0.04f, h * 0.13f), androidx.compose.ui.geometry.Size(w * 0.28f, h * 0.19f), androidx.compose.ui.geometry.CornerRadius(10.dp.toPx()), style = Stroke(1.dp.toPx()))
                            drawRoundRect(glow.copy(alpha = 0.10f), Offset(w * 0.68f, h * 0.13f), androidx.compose.ui.geometry.Size(w * 0.28f, h * 0.19f), androidx.compose.ui.geometry.CornerRadius(10.dp.toPx()), style = Stroke(1.dp.toPx()))
                            drawOval(accent.copy(alpha = 0.07f), Offset(w * 0.12f, h * 0.39f), androidx.compose.ui.geometry.Size(w * 0.76f, h * 0.18f))
                        }.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        if (BuildConfig.FLAVOR == "jarvis") {
                            UnifiedTeamCommandCenter(
                                status = status,
                                transcript = councilTranscript,
                                activeSpeaker = activeTeamSpeaker,
                                aiMode = aiMode,
                                onTeamCouncil = { submitCommand("team council") },
                                onTeamStatus = { submitCommand("team status") },
                                onAskTeam = { submitCommand("ask team independently: Give each specialist's independent assessment and return a combined report.") }
                            )
                        } else {
                            FuturisticIdentityHeader(BuildConfig.FLAVOR, accent)
                            Spacer(Modifier.height(16.dp))
                            HolographicSystemPanel(BuildConfig.FLAVOR, accent)
                            Spacer(Modifier.height(14.dp))
                            GlobalIntelligencePanel(BuildConfig.FLAVOR, accent)
                        }
                        ElementalPowerHud(
                            flavor = BuildConfig.FLAVOR,
                            status = status,
                            transcript = councilTranscript,
                            activeSpeaker = activeTeamSpeaker
                        )
                        Spacer(Modifier.height(16.dp))
                        Text("VOICE LANGUAGE", color = Color(0xFF91AFC3), fontSize = 11.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            LanguageChip("English", "en-IN", language) { language = it }
                            LanguageChip("हिन्दी", "hi-IN", language) { language = it }
                            LanguageChip("मराठी", "mr-IN", language) { language = it }
                        }
                        Spacer(Modifier.height(18.dp))
                        if (BuildConfig.FLAVOR == "jarvis") {
                            Card(Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = Panel),
                                shape = RoundedCornerShape(14.dp)) {
                                Column(Modifier.padding(12.dp)) {
                                    Text("AI CONNECTION MODE", color = Cyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    Spacer(Modifier.height(8.dp))
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            onClick = { aiMode = "online"; getSharedPreferences("jarvis_ai_settings", MODE_PRIVATE).edit().putString("ai_mode", "online").apply(); status = "ONLINE AI SELECTED" },
                                            modifier = Modifier.weight(1f)
                                        ) { Text(if (aiMode == "online") "✓ ONLINE AI" else "ONLINE AI") }
                                        Button(
                                            onClick = { if (offlineReady) { aiMode = "offline"; getSharedPreferences("jarvis_ai_settings", MODE_PRIVATE).edit().putString("ai_mode", "offline").apply(); status = "OFFLINE AI SELECTED" } else prepareOfflineQwen() },
                                            enabled = !offlineLoading,
                                            modifier = Modifier.weight(1f)
                                        ) { Text(if (offlineReady && aiMode == "offline") "✓ OFFLINE AI" else if (offlineReady) "OFFLINE AI" else "SET UP QWEN") }
                                    }
                                    Text(offlineProgressText, color = Muted, fontSize = 11.sp)
                                    if (offlineLoading) {
                                        Spacer(Modifier.height(6.dp))
                                        LinearProgressIndicator(Modifier.fillMaxWidth())
                                    }
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                        }
                        Card(Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = Panel),
                            shape = RoundedCornerShape(16.dp)) {
                            Column(Modifier.padding(14.dp)) {
                                messages.takeLast(6).forEach { (who, text) ->
                                    Text(who, color = Cyan, fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold)
                                    Text(text, color = Color.White, fontSize = 14.sp,
                                        modifier = Modifier.padding(top = 4.dp, bottom = 10.dp))
                                }
                            }
                        }
                        if (councilTranscript.isNotEmpty()) {
                            Spacer(Modifier.height(12.dp))
                            Card(Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = Panel),
                                shape = RoundedCornerShape(16.dp)) {
                                Column(Modifier.padding(14.dp)) {
                                    Text("TEAM COUNCIL — WRITTEN DISCUSSION", color = Cyan,
                                        fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                                    Spacer(Modifier.height(10.dp))
                                    councilTranscript.forEach { (speaker, line) ->
                                        Text(speaker, color = Cyan, fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold)
                                        Text(line, color = Color.White, fontSize = 14.sp,
                                            modifier = Modifier.padding(top = 4.dp, bottom = 10.dp))
                                    }
                                }
                            }
                        }
                        generatedDesign?.let { bitmap ->
                            Spacer(Modifier.height(14.dp))
                            Card(Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = Panel),
                                shape = RoundedCornerShape(16.dp)) {
                                Column(Modifier.padding(12.dp)) {
                                    Text("VISUAL DESIGN STUDIO", color = Cyan, fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                                    Spacer(Modifier.height(8.dp))
                                    Image(
                                        bitmap = bitmap.asImageBitmap(),
                                        contentDescription = "AI generated design concept",
                                        modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
                                        contentScale = ContentScale.Fit
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Text("Concept preview • Not a scale-accurate construction plan",
                                        color = Muted, fontSize = 10.sp)
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Surface(Modifier.fillMaxWidth(), color = Color.White, shape = RoundedCornerShape(28.dp), shadowElevation = 3.dp) {
                            Row(Modifier.padding(horizontal = 8.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("＋", color = Color(0xFF596579), fontSize = 20.sp, modifier = Modifier.padding(horizontal = 4.dp))
                                OutlinedTextField(
                                    value = input, onValueChange = { input = it },
                                    modifier = Modifier.weight(1f),
                                    placeholder = { Text("Ask anything", color = Color(0xFF91AFC3)) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = Color.Transparent, unfocusedBorderColor = Color.Transparent,
                                        focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent
                                    )
                                )
                                IconButton(onClick = {
                                    status = "LISTENING..."
                                    setOrbState(WakeWordService.STATE_LISTENING)
                                    if (ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) launchSpeech()
                                    else micPermission.launch(Manifest.permission.RECORD_AUDIO)
                                }) { Text("🎙", fontSize = 17.sp) }
                                IconButton(onClick = { submitCommand("open camera") }) { Text("◎", fontSize = 19.sp) }
                                IconButton(onClick = { submitCommand(input) }, enabled = !isLoading) { Text(if (isLoading) "…" else "➤", color = accent, fontSize = 20.sp) }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        if (BuildConfig.FLAVOR != "ultron") {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { requestWakeWordPermissions() },
                                modifier = Modifier.weight(1f)
                            ) { Text("ENABLE HEY JARVIS", fontSize = 10.sp) }
                            OutlinedButton(
                                onClick = {
                                    stopService(Intent(this@MainActivity, WakeWordService::class.java))
                                    status = "WAKE WORD LISTENER STOPPED"
                                },
                                modifier = Modifier.weight(1f)
                            ) { Text("STOP LISTENING", fontSize = 10.sp) }
                        }
                        OutlinedButton(
                            onClick = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
                                    !android.provider.Settings.canDrawOverlays(this@MainActivity)
                                ) {
                                    val overlayIntent = Intent(
                                        android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                        android.net.Uri.parse("package:$packageName")
                                    )
                                    startActivity(overlayIntent)
                                    Toast.makeText(this@MainActivity, "Allow JARVIS to display over other apps, then return and tap this button again.", Toast.LENGTH_LONG).show()
                                } else {
                                    val showOrbIntent = Intent(this@MainActivity, WakeWordService::class.java)
                                        .setAction(WakeWordService.ACTION_SHOW_ORB)
                                    try {
                                        ContextCompat.startForegroundService(this@MainActivity, showOrbIntent)
                                        Toast.makeText(this@MainActivity, "Floating JARVIS orb enabled.", Toast.LENGTH_SHORT).show()
                                    } catch (_: Exception) {
                                        Toast.makeText(this@MainActivity, "Open JARVIS and enable Hey JARVIS first.", Toast.LENGTH_LONG).show()
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("ENABLE FLOATING JARVIS") }
                        }
                        OutlinedButton(
                            onClick = { requestDefaultAssistant() },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("SET JARVIS AS DEFAULT ASSISTANT") }
                        OutlinedButton(
                            onClick = {
                                val recent = NotificationReaderService.getRecentNotifications(this@MainActivity)
                                if (recent.isEmpty()) {
                                    Toast.makeText(this@MainActivity, "No notifications received yet.", Toast.LENGTH_SHORT).show()
                                } else {
                                    val summary = recent.take(5).joinToString(". ")
                                    messages = messages + ("JARVIS" to summary)
                                    speak(summary, language)
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("READ RECENT NOTIFICATIONS") }
                        Spacer(Modifier.height(16.dp))
                        Text(if (BuildConfig.FLAVOR == "ultron") { if (isLoading) "ULTRON • PROCESSING" else "ULTRON • COMMAND SYSTEM" } else { if (isLoading) "JARVIS AI • PROCESSING" else "JARVIS AI • SECURE CLOUD CONNECTION" }, color = Muted, fontSize = 9.sp, letterSpacing = 1.sp)
                    }
                    }
                }
            }
        }

    private fun startSmartTeamDiscussion(topic: String, language: String) {
        val languageName = "the same language as the user's original topic/request. Automatically distinguish Hindi from Marathi even when both use Devanagari; do not assume Hindi based on script alone"
        val prompt = """
            Create a short, useful team discussion about this topic: $topic
            Write exactly four separate lines, one per assistant, in this exact order:
            JARVIS: ...
            ULTRON: ...
            MAYA: ...
            BIJLI: ...
            Each assistant must add a distinct practical viewpoint, not merely repeat the others.
            Keep each line to one or two short sentences. Do not add a title, bullets, markdown, or any extra text.
            Write all four lines in $languageName.
        """.trimIndent()
        askJarvis(listOf("YOU" to prompt)) { result ->
            result.onSuccess { reply ->
                val linePattern = Regex("^\\s*(JARVIS|ULTRON|MAYA|BIJLI)\\s*[:：-]\\s*(.+?)\\s*$",
                    setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE))
                val responses = linePattern.findAll(reply).associate {
                    it.groupValues[1].uppercase(Locale.ROOT) to it.groupValues[2].trim()
                }
                val packages = listOf(
                    "JARVIS" to "com.example.jarvis",
                    "ULTRON" to "com.example.ultron",
                    "MAYA" to "com.example.maya",
                    "BIJLI" to "com.example.bijli"
                )
                if (packages.any { responses[it.first].isNullOrBlank() }) {
                    Toast.makeText(this, "The AI team discussion format was incomplete. Please try again.", Toast.LENGTH_LONG).show()
                    return@onSuccess
                }
                val script = JSONArray()
                packages.forEach { (name, packageName) ->
                    script.put(JSONObject().put("package", packageName).put("line", responses.getValue(name)))
                }
                speakTeamTurn(script.toString(), 0)
            }.onFailure {
                Toast.makeText(this, "I couldn't generate the team discussion. Check the internet connection and try again.", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun shouldAutoRouteToTeam(command: String): Boolean {
        val patterns = listOf(
            Regex("\\b(design|plan|create|build|develop|compare|analyse|analyze|research|investigate|solve|prepare|draft|strategy|project|architecture|layout|blueprint|budget|workflow|roadmap|proposal|3bhk|2bhk|4bhk)\\b", RegexOption.IGNORE_CASE),
            Regex("(डिज़ाइन|डिजाइन|प्लान|योजना|नक्शा|तुलना|विश्लेषण|जाँच|समाधान|प्रोजेक्ट|बजट|रणनीति|निर्माण|आर्किटेक्चर|लेआउट|तैयार करो|बनाकर दो|बनाओ|तैयार करें|घर का डिज़ाइन|घर का डिजाइन)")
        )
        return patterns.any { it.containsMatchIn(command) }
    }

    private fun recordCouncilLedgerEvent(eventType: String, actor: String, payload: String) {
        if (BuildConfig.FLAVOR != "jarvis") return
        runCatching { contextLedger.append(eventType, actor, payload) }
            .onFailure { error ->
                Toast.makeText(
                    this,
                    "Context ledger not written: ${error.message ?: "hardware-backed Keystore unavailable"}",
                    Toast.LENGTH_LONG
                ).show()
            }
    }

    private fun startIntelligentTeamCouncil(topic: String, language: String) {
        councilTranscript = emptyList()
        recordCouncilLedgerEvent("council.started", "JARVIS", topic.take(4000))
        val languageName = when (language) {
            "hi-IN" -> "Hindi"
            "mr-IN" -> "Marathi"
            else -> "English"
        }
        // Each assistant gets a separate AI request and receives the earlier speakers'
        // actual responses as context, so later turns can agree, disagree, and refine.
        requestCouncilTurn(
            topic = topic,
            languageName = languageName,
            index = 0,
            transcript = emptyList(),
            script = JSONArray()
        )
    }

    private fun requestCouncilTurn(
        topic: String,
        languageName: String,
        index: Int,
        transcript: List<Pair<String, String>>,
        script: JSONArray
    ) {
        val speakers = listOf("JARVIS", "ULTRON", "MAYA", "BIJLI", "ULTRON", "MAYA", "BIJLI", "JARVIS")
        val packageFor = mapOf(
            "JARVIS" to "com.example.jarvis",
            "ULTRON" to "com.example.ultron",
            "MAYA" to "com.example.maya",
            "BIJLI" to "com.example.bijli"
        )
        if (index !in speakers.indices) {
            speakTeamTurn(script.toString(), 0)
            return
        }

        val speaker = speakers[index]
        val roleInstruction = when (index) {
            0 -> "Act as JARVIS, the team lead. Frame the problem, state a preliminary proposal, and identify the decision criteria."
            1 -> "Act as ULTRON, the security and reliability specialist. Challenge a specific assumption in JARVIS's proposal, explain a concrete risk, and recommend a safeguard."
            2 -> "Act as MAYA, the strategy and creative specialist. Directly answer ULTRON's challenge and offer a credible alternative with its benefits and trade-offs."
            3 -> "Act as BIJLI, the execution specialist. Stress-test MAYA's alternative for cost, effort, dependencies, and practical feasibility."
            4 -> "Act as ULTRON in a second review round. Respond specifically to BIJLI's feasibility points, test the alternative against the original risk, and state what must change for it to be reliable."
            5 -> "Act as MAYA in a second review round. Address ULTRON's remaining objection and propose a practical compromise that preserves the strongest benefits."
            6 -> "Act as BIJLI in the final execution review. Turn the compromise into concrete ordered steps and define how the team can verify the result."
            else -> "Act as JARVIS, the team lead. Weigh the actual arguments from both rounds, explicitly resolve the main disagreement, and deliver the team's final consensus, key caveat, and one clear next step."
        }
        val previous = transcript.joinToString("\n") { (name, line) ->
            "$name: ${line.take(320)}"
        }.ifBlank { "No earlier turns. You are opening the discussion." }
        val compactRole = when (index) {
            0 -> "State the problem, a practical proposal, and one decision criterion."
            1 -> "Challenge JARVIS's proposal with one concrete risk and safeguard."
            2 -> "Answer ULTRON's risk and give one balanced alternative."
            3 -> "Test MAYA's alternative for feasibility and give the execution approach."
            4 -> "Review BIJLI's feasibility and resolve the main technical risk."
            5 -> "Address ULTRON's concern and state a workable compromise."
            6 -> "Give the compromise's key implementation steps and one success check."
            else -> "Summarize the team's consensus, one caveat, and the next action."
        }
        val prompt = """
            You are $speaker, a distinct specialist in a four-assistant council.
            Council topic: ${topic.take(220)}
            Full discussion so far:
            $previous
            Your role: $roleInstruction
            Your specific task this turn: $compactRole
            Respond to the actual points made by the other assistants. Add new reasoning; do not repeat their statements.
            Reply in $languageName in one or two concise sentences. No speaker label or markdown.
        """.trimIndent()

        askJarvis(listOf("YOU" to prompt), speaker.lowercase(Locale.ROOT), maxTokens = 48) { result ->
            result.onSuccess { rawReply ->
                val line = rawReply.trim()
                    .removePrefix("$speaker:")
                    .removePrefix("$speaker：")
                    .trim()
                if (line.isBlank()) {
                    Toast.makeText(this, "$speaker returned an empty council response. Please try again.", Toast.LENGTH_LONG).show()
                    return@onSuccess
                }
                script.put(JSONObject()
                    .put("package", packageFor.getValue(speaker))
                    .put("line", line))
                val updatedTranscript = transcript + (speaker to line)
                recordCouncilLedgerEvent(
                    if (index == speakers.lastIndex) "council.decision" else "council.turn",
                    speaker,
                    "Topic: ${topic.take(220)}\nTurn ${index + 1}: ${line.take(3500)}"
                )
                runOnUiThread { councilTranscript = updatedTranscript }
                if (index == speakers.lastIndex) {
                    recordCouncilLedgerEvent(
                        "council.completed",
                        "JARVIS",
                        "Council completed with ${updatedTranscript.size} recorded turns. Topic: ${topic.take(220)}"
                    )
                    speakTeamTurn(script.toString(), 0)
                } else {
                    requestCouncilTurn(topic, languageName, index + 1, updatedTranscript, script)
                }
            }.onFailure { error ->
                Toast.makeText(this, "टीम काउंसिल $speaker पर रुकी: ${error.message ?: "API त्रुटि"}", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun startSmartTeamDebate(topic: String, language: String) {
        val languageName = when (language) {
            "hi-IN" -> "Hindi"
            "mr-IN" -> "Marathi"
            else -> "English"
        }
        val prompt = """
            Hold a lively but respectful practical team debate about: $topic
            Produce exactly eight lines in this exact order, one or two short sentences per line:
            JARVIS: State the question and a proposed approach.
            ULTRON: Challenge a specific part of JARVIS's approach with a risk or counterargument.
            MAYA: Respond directly to ULTRON and offer a balanced alternative.
            BIJLI: Challenge or test MAYA's alternative with a practical execution concern.
            ULTRON: Reply to BIJLI and refine the risk analysis.
            MAYA: Respond to ULTRON with a practical compromise.
            BIJLI: Explain how the compromise could be carried out or tested.
            JARVIS: Give the team's final decision, including one clear next step.
            Each line must contain only that speaker's dialogue after the label.
            Make the speakers refer to the previous arguments so this feels like a real debate.
            Do not add a title, bullets, markdown, blank lines, or extra commentary.
            Write all dialogue in $languageName.
        """.trimIndent()
        askJarvis(listOf("YOU" to prompt)) { result ->
            result.onSuccess { reply ->
                val pattern = Regex("^\\s*(JARVIS|ULTRON|MAYA|BIJLI)\\s*[:：-]\\s*(.+?)\\s*$",
                    setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE))
                val turnsFound = pattern.findAll(reply).map {
                    it.groupValues[1].uppercase(Locale.ROOT) to it.groupValues[2].trim()
                }.toList()
                val expected = listOf("JARVIS", "ULTRON", "MAYA", "BIJLI", "ULTRON", "MAYA", "BIJLI", "JARVIS")
                if (turnsFound.size != expected.size || turnsFound.indices.any { turnsFound[it].first != expected[it] }) {
                    Toast.makeText(this, "The AI debate format was incomplete. Please try again.", Toast.LENGTH_LONG).show()
                    return@onSuccess
                }
                val packageFor = mapOf(
                    "JARVIS" to "com.example.jarvis",
                    "ULTRON" to "com.example.ultron",
                    "MAYA" to "com.example.maya",
                    "BIJLI" to "com.example.bijli"
                )
                val script = JSONArray()
                turnsFound.forEach { (speaker, line) ->
                    script.put(JSONObject().put("package", packageFor.getValue(speaker)).put("line", line))
                }
                speakTeamTurn(script.toString(), 0)
            }.onFailure {
                Toast.makeText(this, "I couldn't generate the team debate. Check the internet connection and try again.", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun startStartupTeamWelcome() {
        val script = JSONArray()
        val introductions = listOf(
            "com.example.jarvis" to "I am JARVIS. I am ready to work, Boss.",
            "com.example.ultron" to "I am ULTRON. Like JARVIS, I am also ready to work.",
            "com.example.maya" to "I am MAYA. I am also ready to help you, Boss.",
            "com.example.bijli" to "सब तैयार हैं, तो मैं भी ready हूँ!",
            // Return the foreground to JARVIS after BIJLI's final startup greeting.
            "com.example.jarvis" to "All systems are online. I am back at the command console, Boss. Awaiting your instructions."
        )
        introductions.forEach { (packageName, line) ->
            script.put(JSONObject().put("package", packageName).put("line", line))
        }
        speakTeamTurn(script.toString(), 0)
    }

    private fun startTeamMeeting(language: String) {
        teamLanguageTag = language
        val hindi = language == "hi-IN"
        val script = JSONArray()
        val turns = listOf(
            "com.example.jarvis" to if (hindi) "टीम, क्या आप सभी ऑनलाइन हैं?" else "Team, are you all online?",
            "com.example.ultron" to if (hindi) "ULTRON ऑनलाइन है, बॉस। सिस्टम तैयार हैं।" else "ULTRON online, Boss. All systems are ready.",
            "com.example.maya" to if (hindi) "मैं तैयार हूँ, बॉस। बताइए, आज क्या करना है?" else "I'm ready, Boss. What shall we do today?",
            "com.example.bijli" to if (hindi) "मैं भी तैयार हूँ, बॉस! अब किसकी बारी है?" else "I'm ready too, Boss! Who goes next?",
            "com.example.jarvis" to if (hindi) "बहुत बढ़िया। पूरी टीम तैयार है। अब हम आपके आदेश पर साथ काम करेंगे।" else "Excellent. The whole team is ready. We'll work together on your commands."
        )
        turns.forEach { (packageName, line) ->
            script.put(JSONObject().put("package", packageName).put("line", line))
        }
        speakTeamTurn(script.toString(), 0)
    }

    private fun speakTeamTurn(scriptText: String, index: Int) {
        if (!ttsReady) {
            pendingTeamScript = scriptText
            pendingTeamIndex = index
            return
        }
        try {
            val turns = JSONArray(scriptText)
            if (index !in 0 until turns.length()) return
            val turn = turns.getJSONObject(index)
            val line = turn.getString("line")
            val speakerPackage = turn.getString("package")
            val speakerName = when (speakerPackage) {
                "com.example.ultron" -> "ULTRON"
                "com.example.maya" -> "MAYA"
                "com.example.bijli" -> "BIJLI"
                else -> "JARVIS"
            }
            activeTeamSpeaker = speakerName
            setOrbState(WakeWordService.STATE_SPEAKING)
            val selectedLanguage = detectLanguageTag(line)
            val languageResult = tts?.setLanguage(Locale.forLanguageTag(selectedLanguage))
            if (languageResult == TextToSpeech.LANG_MISSING_DATA ||
                languageResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts?.setLanguage(Locale.US)
            }
            when (speakerName) {
                "ULTRON" -> { tts?.setPitch(0.32f); tts?.setSpeechRate(0.66f) }
                "MAYA" -> { tts?.setPitch(1.12f); tts?.setSpeechRate(0.94f) }
                "BIJLI" -> { tts?.setPitch(1.22f); tts?.setSpeechRate(0.98f) }
                else -> { tts?.setPitch(0.55f); tts?.setSpeechRate(0.78f) }
            }
            tts?.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) { }
                override fun onDone(utteranceId: String?) {
                    runOnUiThread {
                        setOrbState(WakeWordService.STATE_IDLE)
                        val nextIndex = index + 1
                        if (nextIndex < turns.length()) {
                            // Keep the unified JARVIS command center in the foreground.
                            // Each speaker is represented by its own live HUD indicator.
                            speakTeamTurn(scriptText, nextIndex)
                        } else {
                            activeTeamSpeaker = null
                        }
                    }
                }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    runOnUiThread {
                        activeTeamSpeaker = null
                        setOrbState(WakeWordService.STATE_IDLE)
                    }
                }
                override fun onError(utteranceId: String?, errorCode: Int) {
                    runOnUiThread {
                        activeTeamSpeaker = null
                        setOrbState(WakeWordService.STATE_IDLE)
                    }
                }
            })
            tts?.speak(line, TextToSpeech.QUEUE_FLUSH, null, "team-turn-$index")
        } catch (_: Exception) {
            setOrbState(WakeWordService.STATE_IDLE)
            Toast.makeText(this, "Team conversation could not continue.", Toast.LENGTH_LONG).show()
        }
    }

    private fun handleMayaControlCommand(command: String): String? {
        if (BuildConfig.FLAVOR != "maya") return null
        val normalized = command.trim()
        val lower = normalized.lowercase(Locale.ROOT)

        // Allow MAYA to delegate a real task to BIJLI, not only activate/call her.
        val delegated = Regex("^(?:tell|ask|command)\\s+bijli\\s+(?:to\\s+)?(.+)$", RegexOption.IGNORE_CASE)
            .find(normalized)
            ?: Regex("^bijli[, ]+(.+)$", RegexOption.IGNORE_CASE).find(normalized)
        if (delegated != null) {
            val forwarded = delegated.groupValues[1].trim()
            if (forwarded.isBlank()) return "Boss, what should I ask BIJLI to do?"
            return try {
                sendAssistantCommand("com.example.bijli", "bijli", forwarded)
                "BIJLI, please handle this: $forwarded. I'll let you know when she's done, Boss."
            } catch (_: Exception) {
                "Boss, I couldn't contact BIJLI. Please check that BIJLI is installed."
            }
        }

        val callsBijli = (lower.contains("बिजली") &&
            (lower.contains("बोलाव") || lower.contains("बुलाओ") ||
             lower.contains("ला") || lower.contains("open") || lower.contains("call"))) ||
            lower in listOf("open bijli", "launch bijli", "call bijli", "bijli ko bulao", "bijli ko bulao maya")
        if (!callsBijli) return null
        val launch = packageManager.getLaunchIntentForPackage("com.example.bijli")
            ?: return "Boss, BIJLI is not installed yet. Please install BIJLI first."
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        android.os.Handler(mainLooper).postDelayed({
            if (!isFinishing) {
                try { startActivity(launch) } catch (_: Exception) {
                    Toast.makeText(this, "Could not open BIJLI.", Toast.LENGTH_LONG).show()
                }
            }
        }, 2600L)
        return "Bijli ke paas thodi der hi rukna, baad mein mere paas hi aana, mere boss."
    }

    private fun handleAccessibilityCommand(command: String): String? {
        if (BuildConfig.FLAVOR != "jarvis") return null
        val normalized = command.trim().lowercase(Locale.ROOT)
            .replace(Regex("\\s+"), " ")
        if (normalized in setOf(
                "accessibility status", "check accessibility status", "phone control status"
            )) {
            return if (JarvisAccessibilityService.isEnabled(this)) {
                "JARVIS Accessibility Service is enabled. Explicit phone navigation commands are available."
            } else {
                "JARVIS Accessibility Service is not enabled. Say 'open accessibility settings' and enable JARVIS Phone Control manually."
            }
        }
        if (normalized in setOf(
                "open accessibility settings", "enable accessibility service",
                "setup accessibility", "set up accessibility"
            )) {
            JarvisAccessibilityService.openAccessibilitySettings(this)
            return "Android Accessibility settings opened. Select JARVIS Phone Control and enable it yourself after reviewing the permission disclosure."
        }
        if (!JarvisAccessibilityService.isEnabled(this)) {
            return "Phone control is not enabled. Open Android Accessibility settings and manually enable JARVIS Phone Control first."
        }

        if (normalized in setOf("scroll down", "swipe up", "page down", "move down")) {
            requestGestureConfirmation(
                "Confirm scroll down",
                "JARVIS will perform one upward swipe near the center of the screen. Continue?"
            ) {
                JarvisAccessibilityService.performSwipe(500, 820, 500, 260, 420L)
            }
            return "Scroll gesture requested. Confirm it in the Android dialog before JARVIS performs the swipe."
        }
        if (normalized in setOf("scroll up", "swipe down", "page up", "move up")) {
            requestGestureConfirmation(
                "Confirm scroll up",
                "JARVIS will perform one downward swipe near the center of the screen. Continue?"
            ) {
                JarvisAccessibilityService.performSwipe(500, 260, 500, 820, 420L)
            }
            return "Scroll gesture requested. Confirm it in the Android dialog before JARVIS performs the swipe."
        }

        val tapMatch = Regex("^(?:tap|touch)\\s+(\\d{1,3})\\s*[, ]\\s*(\\d{1,3})$").find(normalized)
        if (tapMatch != null) {
            val x = tapMatch.groupValues[1].toInt()
            val y = tapMatch.groupValues[2].toInt()
            if (x !in 0..100 || y !in 0..100) {
                return "Tap coordinates must be percentages from 0 to 100, for example: tap 50 50."
            }
            val nx = x * 10
            val ny = y * 10
            requestGestureConfirmation(
                "Confirm screen tap",
                "JARVIS will tap at ${x}% horizontal and ${y}% vertical screen position. Only continue if you can verify the target."
            ) {
                JarvisAccessibilityService.performTap(nx, ny)
            }
            return "Tap requested at ${x}%, ${y}%. Confirm the target in the Android dialog before JARVIS taps."
        }

        val action = when (normalized) {
            "back", "go back", "press back", "navigate back" ->
                JarvisAccessibilityService.NavigationAction.BACK
            "home", "go home", "open home screen", "go to home screen" ->
                JarvisAccessibilityService.NavigationAction.HOME
            "recent apps", "show recent apps", "open recent apps" ->
                JarvisAccessibilityService.NavigationAction.RECENT_APPS
            "open notifications", "show notifications", "pull down notifications" ->
                JarvisAccessibilityService.NavigationAction.NOTIFICATIONS
            "open quick settings", "show quick settings" ->
                JarvisAccessibilityService.NavigationAction.QUICK_SETTINGS
            else -> null
        } ?: return null

        return if (JarvisAccessibilityService.performNavigation(action)) {
            "Phone navigation command completed."
        } else {
            "Android did not accept the navigation action. Check that JARVIS Phone Control is still enabled."
        }
    }

    private fun requestGestureConfirmation(
        title: String,
        message: String,
        action: () -> Boolean
    ) {
        runOnUiThread {
            android.app.AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(message)
                .setNegativeButton("Cancel") { dialog, _ -> dialog.dismiss() }
                .setPositiveButton("Confirm") { dialog, _ ->
                    val performed = runCatching(action).getOrDefault(false)
                    Toast.makeText(
                        this,
                        if (performed) "JARVIS gesture completed." else "Gesture was not accepted by Android.",
                        Toast.LENGTH_SHORT
                    ).show()
                    dialog.dismiss()
                }
                .setOnCancelListener { }
                .show()
        }
    }

    private fun handleMasterControlCommand(command: String): String? {
        if (BuildConfig.FLAVOR != "jarvis") return null
        val text = command.trim()
        val normalized = text.replace(Regex("^[\\s,]*(?:hey\\s+)?jarvis[\\s,:-]*", RegexOption.IGNORE_CASE), "").trim()
        val lower = normalized.lowercase(Locale.ROOT)
        val assistants = linkedMapOf(
            "ultron" to "com.example.ultron",
            "maya" to "com.example.maya",
            "bijli" to "com.example.bijli"
        )
        val prefs = getSharedPreferences("jarvis_master_control", MODE_PRIVATE)
        val activateAll = Regex("^(?:activate|start|wake|launch|open)\\s+(?:all|all assistants|everyone)$", RegexOption.IGNORE_CASE).matches(lower)
        if (activateAll) {
            val results = mutableListOf<String>()
            assistants.forEach { (name, packageName) ->
                try {                    sendAssistantCommand(packageName, name, "__ACTIVATE__")
                    prefs.edit().putBoolean(name, true).apply()
                    results.add(name.uppercase(Locale.ROOT))
                } catch (_: Exception) { }
            }
            return if (results.size == assistants.size) {
                "All assistants activated: ${results.joinToString(", ")}. Standing by, Sir."
            } else {
                "Activated ${results.joinToString(", ")}. Could not contact: ${assistants.keys.filter { it.uppercase(Locale.ROOT) !in results }.joinToString(", ")}. Check those installations, Sir."
            }
        }

        val deactivateAll = Regex("^(?:deactivate|stop|shutdown|close)\\s+(?:all|all assistants|everyone)$", RegexOption.IGNORE_CASE).matches(lower)
        if (deactivateAll) {
            val results = mutableListOf<String>()
            assistants.forEach { (name, packageName) ->
                try {
                    sendAssistantCommand(packageName, name, "deactivate $name")
                    prefs.edit().putBoolean(name, false).apply()
                    results.add(name.uppercase(Locale.ROOT))
                } catch (_: Exception) { }
            }
            return "Deactivation commands sent to ${results.joinToString(", ")}."
        }

        val broadcast = Regex("^(?:tell|ask|command)\\s+(?:all assistants|all|everyone)\\s+(?:to\\s+)?(.+)$", RegexOption.IGNORE_CASE)
            .find(normalized)
            ?: Regex("^(?:broadcast)\\s+(.+)$", RegexOption.IGNORE_CASE).find(normalized)
        if (broadcast != null) {
            val forwarded = broadcast.groupValues[1].trim()
            if (forwarded.isBlank()) return null
            val results = mutableListOf<String>()
            val failed = mutableListOf<String>()
            assistants.forEach { (name, packageName) ->
                try {
                    sendAssistantCommand(packageName, name, forwarded)
                    prefs.edit().putBoolean(name, true).apply()
                    results.add(name.uppercase(Locale.ROOT))
                } catch (_: Exception) {
                    failed.add(name.uppercase(Locale.ROOT))
                }
            }
            return buildString {
                if (results.isNotEmpty()) append("Broadcast sent to ${results.joinToString(", ")}: $forwarded. ")
                if (failed.isNotEmpty()) append("Could not contact ${failed.joinToString(", ")}. ")
                append("Sir.")
            }
        }

        val activation = Regex("^(?:activate|start|wake|launch|open|call)\\s+(ultron|maya|bijli)(?:\\s+only)?$", RegexOption.IGNORE_CASE)
            .find(lower)?.groupValues?.get(1)
        if (activation != null) {
            return try {
                sendAssistantCommand(assistants.getValue(activation), activation, "__ACTIVATE__")
                prefs.edit().putBoolean(activation, true).apply()
                "$activation activated. Awaiting your commands, Sir."
            } catch (_: Exception) {
                "I could not contact $activation. Please install its APK first."
            }
        }

        val shutdown = Regex("^(?:deactivate|stop|shutdown|close)\\s+(ultron|maya|bijli)$", RegexOption.IGNORE_CASE)
            .find(lower)?.groupValues?.get(1)
        if (shutdown != null) {
            return try {
                sendAssistantCommand(assistants.getValue(shutdown), shutdown, "deactivate $shutdown")
                prefs.edit().putBoolean(shutdown, false).apply()
                "$shutdown deactivation command sent, Sir."
            } catch (_: Exception) {
                "I could not contact $shutdown, Sir."
            }
        }

        val directMessage = Regex("\\bsend\\s+(?:a\\s+)?(?:(?:private|direct)\\s+)?message\\s+to\\s+(ultron|maya|bijli)(?:\\s+only)?\\b(.*)$", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .find(normalized)
        val delegated = Regex("^(?:tell|ask|command)\\s+(ultron|maya|bijli)\\s+(?:to\\s+)?(.+)$", RegexOption.IGNORE_CASE)
            .find(normalized)
            ?: Regex("^(ultron|maya|bijli)[, ]+(.+)$", RegexOption.IGNORE_CASE).find(normalized)
            ?: Regex("^send\\s+(?:a\\s+)?(?:test\\s+)?message\\s+to\\s+(ultron|maya|bijli)(?:\\s+using\\s+inter-app\\s+communication)?(?:\\s+(?:saying|that\\s+says)\\s+(.+))?[.!]?$", RegexOption.IGNORE_CASE).find(normalized)
        val target = (directMessage?.groupValues?.get(1) ?: delegated?.groupValues?.get(1))
            ?.lowercase(Locale.ROOT) ?: return null
        val rawForwarded = if (directMessage != null) {
            val body = directMessage.groupValues[2]
            Regex("(?is)\\bask\\s*:\\s*(.*)$").find(body)?.groupValues?.get(1) ?: body
        } else delegated?.groupValues?.get(2).orEmpty()
        val stopAt = Regex("(?i)\\b(?:reply directly|do not ask|show the actual|report back)\\b").find(rawForwarded)?.range?.first ?: rawForwarded.length
        val forwarded = rawForwarded.substring(0, stopAt).trim().trim('.', ':', ' ', '\n', '\r').ifBlank {
            "JARVIS connection test: reply with your assistant name and confirm you received this message."
        }
        if (forwarded.isBlank()) return null
        // Do not treat a missing local preference flag as proof that the assistant
        // is inactive: the user may have opened that assistant directly. Attempt
        // the explicit inter-app launch and command delivery instead.
        return try {
            val messageId = sendAssistantCommand(assistants.getValue(target), target, forwarded, "com.example.jarvis")
            prefs.edit().putBoolean(target, true).apply()
            "Sent your request to $target. Delivery acknowledgement and its actual AI reply will be returned to JARVIS. Message ID: ${messageId.take(8)}."
        } catch (_: Exception) {
            prefs.edit().putBoolean(target, false).apply()
            "I could not reach $target. Please open its app once and try again, Sir."
        }
    }

    private fun sendAssistantCommand(packageName: String, assistant: String, command: String, replyToPackage: String? = null): String {
        val messageId = java.util.UUID.randomUUID().toString()
        // Launch the known exported activity explicitly. This avoids package-visibility
        // lookup failures on Android while keeping each flavor's application ID distinct.
        val launch = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
            component = ComponentName(packageName, "com.example.jarvis.MainActivity")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        if (command != "__ACTIVATE__") launch.putExtra(EXTRA_VOICE_COMMAND, command)
        if (!replyToPackage.isNullOrBlank()) launch.putExtra(EXTRA_REPLY_TO_PACKAGE, replyToPackage)
        launch.putExtra(EXTRA_MESSAGE_ID, messageId)
        launch.putExtra(EXTRA_SENDER_ID, BuildConfig.APPLICATION_ID)
        startActivity(launch)
        return messageId
    }

    private fun sendAssistantAck(packageName: String, messageId: String) {
        val launch = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
            component = ComponentName(packageName, "com.example.jarvis.MainActivity")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(EXTRA_VOICE_COMMAND, "__INTERAPP_ACK__:$messageId")
            putExtra(EXTRA_MESSAGE_ID, messageId)
            putExtra(EXTRA_SENDER_ID, BuildConfig.APPLICATION_ID)
        }
        startActivity(launch)
    }

    private fun sendAssistantReply(packageName: String, reply: String, messageId: String?) {
        val launch = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
            component = ComponentName(packageName, "com.example.jarvis.MainActivity")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(EXTRA_VOICE_COMMAND, "__INTERAPP_REPLY__:$reply")
            if (!messageId.isNullOrBlank()) putExtra(EXTRA_MESSAGE_ID, messageId)
            putExtra(EXTRA_SENDER_ID, BuildConfig.APPLICATION_ID)
        }
        startActivity(launch)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingExternalCommand = intent.getStringExtra(EXTRA_VOICE_COMMAND)
        pendingIncomingReplyTo = intent.getStringExtra(EXTRA_REPLY_TO_PACKAGE)
        pendingIncomingMessageId = intent.getStringExtra(EXTRA_MESSAGE_ID)
        pendingExternalMessageId = intent.getStringExtra(EXTRA_MESSAGE_ID)
        pendingExternalSender = intent.getStringExtra(EXTRA_SENDER_ID)
        val incomingTeamScript = intent.getStringExtra(EXTRA_TEAM_SCRIPT)
        if (!incomingTeamScript.isNullOrBlank()) {
            teamLanguageTag = languageTag
            if (ttsReady) speakTeamTurn(incomingTeamScript, intent.getIntExtra(EXTRA_TEAM_INDEX, 0))
            else {
                pendingTeamScript = incomingTeamScript
                pendingTeamIndex = intent.getIntExtra(EXTRA_TEAM_INDEX, 0)
            }
        }
    }
    private fun handleDeviceLockCommand(command: String): String? {
        val normalized = command.trim().lowercase(Locale.ROOT)
        if (normalized !in listOf("lock phone", "lock my phone", "lock the phone", "lock device", "lock my device")) return null

        val policyManager = getSystemService(DEVICE_POLICY_SERVICE) as DevicePolicyManager
        val adminComponent = ComponentName(this, JarvisDeviceAdminReceiver::class.java)
        return try {
            if (policyManager.isAdminActive(adminComponent)) {
                policyManager.lockNow()
                "Locking your phone now, Sir."
            } else {
                val request = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                    putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, adminComponent)
                    putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                        "Allow JARVIS to lock the screen when you give the lock phone command.")
                }
                startActivity(request)
                "Please enable JARVIS device administrator on the screen. Then say lock phone again."
            }
        } catch (_: Exception) {
            "I could not open the phone lock permission screen, Sir."
        }
    }

    private fun handleContactCommand(command: String, onReply: (String) -> Unit): Boolean {
        val text = command.trim()
        val lower = text.lowercase(Locale.ROOT)
        if (lower.startsWith("add contact ") || lower.startsWith("create contact ")) {
            val name = text.substringAfter("contact ").trim()
            return try {
                startActivity(Intent(Intent.ACTION_INSERT, ContactsContract.Contacts.CONTENT_URI).putExtra(ContactsContract.Intents.Insert.NAME, name))
                onReply("Opening the Contacts form to add " + name + ". Save it there when ready.")
                true
            } catch (_: Exception) { onReply("I could not open Contacts."); true }
        }
        val callMatch = Regex("^call(?: contact)? (.+)$", RegexOption.IGNORE_CASE).find(text)
        val whatsappMatch = Regex("^send whatsapp message to (.+?) saying (.+)$", RegexOption.IGNORE_CASE).find(text)
        val action = when {
            lower.startsWith("edit contact ") -> "edit"
            lower.startsWith("delete contact ") -> "delete"
            callMatch != null -> "call"
            whatsappMatch != null -> "whatsapp"
            lower.startsWith("find contact ") || lower.startsWith("search contact ") || lower.startsWith("show contact ") || lower.startsWith("get contact ") -> "find"
            else -> return false
        }
        val name = when (action) {
            "call" -> callMatch!!.groupValues[1].trim()
            "whatsapp" -> whatsappMatch!!.groupValues[1].trim()
            else -> text.substringAfter("contact ").trim()
        }
        val whatsappMessage = whatsappMatch?.groupValues?.get(2)?.trim().orEmpty()
        val perform = {
            try {
                val cols = arrayOf(ContactsContract.Contacts._ID, ContactsContract.Contacts.LOOKUP_KEY, ContactsContract.Contacts.DISPLAY_NAME)
                val c = contentResolver.query(ContactsContract.Contacts.CONTENT_URI, cols, ContactsContract.Contacts.DISPLAY_NAME + " LIKE ?", arrayOf("%" + name + "%"), ContactsContract.Contacts.DISPLAY_NAME + " ASC")
                var id: String? = null; var key: String? = null; var display: String? = null
                c?.use { if (it.moveToFirst()) { id = it.getString(0); key = it.getString(1); display = it.getString(2) } }
                if (id == null || key == null) onReply("I could not find a contact named " + name + ".")
                else {
                    val uri = ContactsContract.Contacts.getLookupUri(id!!.toLong(), key!!)
                    when (action) {
                        "edit" -> { startActivity(Intent(Intent.ACTION_EDIT).setData(uri)); onReply("Opening " + display + " for editing.") }
                        "delete" -> { startActivity(Intent(Intent.ACTION_VIEW, uri)); onReply("I opened " + display + ". In Contacts, tap the three-dot menu, choose Delete, then confirm if you want to remove this contact.") }
                        else -> {
                            val pc = contentResolver.query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI, arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER), ContactsContract.CommonDataKinds.Phone.CONTACT_ID + " = ?", arrayOf(id), null)
                            val nums = mutableListOf<String>()
                            pc?.use { cur -> while (cur.moveToNext()) nums.add(cur.getString(0)) }
                            val phone = nums.firstOrNull()
                            when (action) {
                                "call" -> if (phone.isNullOrBlank()) onReply("No phone number is saved for " + display + ".") else {
                                    startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + phone)))
                                    onReply("Opening the dialer for " + display + ". Review the number and tap Call.")
                                }
                                "whatsapp" -> if (phone.isNullOrBlank()) onReply("No phone number is saved for " + display + ".") else {
                                    val rawDigits = phone.filter { it.isDigit() }
                                    val whatsappNumber = when {
                                        rawDigits.length == 10 -> "91" + rawDigits
                                        rawDigits.length == 11 && rawDigits.startsWith("0") -> "91" + rawDigits.drop(1)
                                        else -> rawDigits
                                    }
                                    val chatUri = Uri.parse("https://wa.me/" + whatsappNumber + "?text=" + Uri.encode(whatsappMessage))
                                    val whatsappIntent = Intent(Intent.ACTION_VIEW, chatUri).setPackage("com.whatsapp")
                                    try {
                                        startActivity(whatsappIntent)
                                    } catch (_: Exception) {
                                        startActivity(Intent(Intent.ACTION_VIEW, chatUri))
                                    }
                                    onReply("Opening WhatsApp with your message to " + display + ". Review it and tap Send.")
                                }
                                else -> onReply(if (nums.isEmpty()) "No phone number is saved for " + display + "." else display + "'s number is " + nums.distinct().joinToString(", ") + ".")
                            }
                        }
                    }
                }
            } catch (_: SecurityException) { onReply("Contacts permission was not granted.") }
            catch (_: Exception) { onReply("Sorry, I could not complete that contact action.") }
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) perform()
        else { pendingContactsPermissionAction = perform; contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS) }
        return true
    }
    private fun handleCameraCommand(command: String): String? {
        val lower = command.trim().lowercase(Locale.ROOT)
        val action = when {
            lower in listOf("open camera", "launch camera", "start camera", "jarvis open camera") -> MediaStore.ACTION_IMAGE_CAPTURE
            lower in listOf("take photo", "take a photo", "capture photo", "click photo", "take picture", "take a picture") -> MediaStore.ACTION_IMAGE_CAPTURE
            lower in listOf("record video", "start video", "record a video", "capture video") -> MediaStore.ACTION_VIDEO_CAPTURE
            else -> return null
        }
        return try {
            val intent = Intent(action)
            if (intent.resolveActivity(packageManager) == null) "No compatible camera app is available, Sir."
            else {
                startActivity(intent)
                if (action == MediaStore.ACTION_VIDEO_CAPTURE) "Opening the camera for video. Start and stop recording in the camera app."
                else "Opening the camera. Take the photo in the camera app."
            }
        } catch (_: Exception) {
            "Android could not open the camera, Sir."
        }
    }

    private fun openAppCommand(command: String): String? {
        val match = Regex("^(?:(?:hey\\s+)?jarvis[, ]+)?(?:please\\s+)?(?:open|launch|start)\\s+(.+)$", RegexOption.IGNORE_CASE)
            .find(command.trim()) ?: return null
        val requested = match.groupValues[1].trim().lowercase(Locale.ROOT)
            .removeSuffix(" application").removeSuffix(" app").trim()

        if (requested in listOf("calculator", "calculate", "calc")) {
            val calculatorIntent = Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_APP_CALCULATOR)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                if (calculatorIntent.resolveActivity(packageManager) != null) {
                    startActivity(calculatorIntent)
                    return "Opening Calculator, Sir."
                }
                val calculator = findLaunchableApp("calculator")
                if (calculator != null) {
                    startActivity(calculator)
                    return "Opening Calculator, Sir."
                }
                return "I could not find a calculator app on this phone, Sir."
            } catch (_: Exception) {
                return "Sorry, Sir. Android could not open Calculator."
            }
        }

        val aliases = mapOf(
            "youtube" to "com.google.android.youtube", "you tube" to "com.google.android.youtube",
            "whatsapp" to "com.whatsapp", "whats app" to "com.whatsapp",
            "whatsapp business" to "com.whatsapp.w4b",
            "messenger" to "com.facebook.orca", "facebook messenger" to "com.facebook.orca",
            "instagram" to "com.instagram.android", "insta" to "com.instagram.android",
            "snapchat" to "com.snapchat.android", "snap chat" to "com.snapchat.android", "snap" to "com.snapchat.android",
            "khatabook" to "com.khatabook", "khata book" to "com.khatabook", "khata" to "com.khatabook"
        )
        val knownPackage = aliases[requested]
        if (knownPackage != null) {
            val knownIntent = packageManager.getLaunchIntentForPackage(knownPackage)
            if (knownIntent != null) {
                return try {
                    knownIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    startActivity(knownIntent)
                    "Opening " + requested.replaceFirstChar { it.uppercase() } + ", Sir."
                } catch (_: Exception) {
                    "Sorry, Sir. Android could not open that app."
                }
            }
        }

        val launchIntent = findLaunchableApp(requested)
            ?: return "I could not find an app named " + requested + " on this phone, Sir."
        return try {
            startActivity(launchIntent)
            "Opening " + requested.replaceFirstChar { it.uppercase() } + ", Sir."
        } catch (_: Exception) {
            "Sorry, Sir. Android could not open " + requested + "."
        }
    }

    private fun findLaunchableApp(requestedName: String): Intent? {
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val matches = packageManager.queryIntentActivities(launcherIntent, 0)
        val apps = matches.mapNotNull { info ->
            val label = info.loadLabel(packageManager)?.toString()?.trim().orEmpty()
            if (label.isBlank()) null else Triple(label, info.activityInfo.packageName, info.activityInfo.name)
        }
        val normalized = requestedName.lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9]"), "")
        val chosen = apps.firstOrNull {
            it.first.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]"), "") == normalized
        } ?: apps.firstOrNull {
            val label = it.first.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]"), "")
            label.startsWith(normalized) || normalized.startsWith(label)
        } ?: apps.firstOrNull {
            it.first.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]"), "").contains(normalized)
        } ?: return null
        return Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            .setClassName(chosen.second, chosen.third)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    private fun requestDefaultAssistant() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = getSystemService(RoleManager::class.java)
            if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_ASSISTANT)) {
                startActivity(roleManager.createRequestRoleIntent(RoleManager.ROLE_ASSISTANT))
            } else {
                Toast.makeText(this, "This Android version does not offer the assistant role.", Toast.LENGTH_LONG).show()
            }
        } else {
            Toast.makeText(this, "Default assistant selection requires Android 10 or later.", Toast.LENGTH_LONG).show()
        }
    }

    private fun generateVisualDesign(prompt: String, callback: (Result<Bitmap>) -> Unit) {
        Thread {
            try {
                // Free, on-device schematic renderer. It does not call a paid image API.
                val bitmap = Bitmap.createBitmap(1200, 1200, Bitmap.Config.ARGB_8888)
                val canvas = android.graphics.Canvas(bitmap)
                val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
                val cyan = android.graphics.Color.rgb(69, 215, 255)
                val white = android.graphics.Color.WHITE
                val muted = android.graphics.Color.rgb(154, 180, 201)
                val panel = android.graphics.Color.rgb(11, 26, 43)
                val gridLineColor = android.graphics.Color.rgb(53, 103, 132)
                canvas.drawColor(android.graphics.Color.rgb(5, 11, 22))

                fun text(value: String, x: Float, y: Float, size: Float, color: Int = white, bold: Boolean = false) {
                    paint.color = color
                    paint.textSize = size
                    paint.typeface = if (bold) android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD)
                        else android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.NORMAL)
                    paint.style = android.graphics.Paint.Style.FILL
                    canvas.drawText(value.take(62), x, y, paint)
                }
                fun box(left: Float, top: Float, right: Float, bottom: Float, color: Int, stroke: Boolean = false, radius: Float = 22f) {
                    paint.color = color
                    paint.style = if (stroke) android.graphics.Paint.Style.STROKE else android.graphics.Paint.Style.FILL
                    paint.strokeWidth = 5f
                    canvas.drawRoundRect(left, top, right, bottom, radius, radius, paint)
                    paint.style = android.graphics.Paint.Style.FILL
                }
                fun line(x1: Float, y1: Float, x2: Float, y2: Float, color: Int = cyan, width: Float = 5f) {
                    paint.color = color
                    paint.strokeWidth = width
                    paint.style = android.graphics.Paint.Style.STROKE
                    canvas.drawLine(x1, y1, x2, y2, paint)
                    paint.style = android.graphics.Paint.Style.FILL
                }
                fun polygon(points: List<Pair<Float, Float>>, color: Int, stroke: Boolean = false) {
                    val path = android.graphics.Path()
                    points.forEachIndexed { index, point ->
                        if (index == 0) path.moveTo(point.first, point.second)
                        else path.lineTo(point.first, point.second)
                    }
                    path.close()
                    paint.color = color
                    paint.style = if (stroke) android.graphics.Paint.Style.STROKE else android.graphics.Paint.Style.FILL
                    paint.strokeWidth = 5f
                    canvas.drawPath(path, paint)
                    paint.style = android.graphics.Paint.Style.FILL
                }

                val cleanTitle = prompt.trim().replace(Regex("\\s+"), " ").take(52)
                text("VISUAL DESIGN STUDIO", 70f, 95f, 34f, cyan, true)
                text(cleanTitle.uppercase(Locale.ROOT), 70f, 160f, 27f, white, true)
                text("LOCAL CONCEPT RENDER  •  NOT TO SCALE", 70f, 210f, 18f, muted)
                line(70f, 245f, 1130f, 245f, gridLineColor, 3f)

                val lower = prompt.lowercase(Locale.ROOT)
                when {
                    lower.contains("3d") || lower.contains("three dimensional") || lower.contains("isometric") -> {
                        text("ISOMETRIC CONCEPT", 90f, 315f, 26f, cyan, true)
                        // Three simple isometric volumes, rendered entirely on the phone.
                        val ox = 600f; val oy = 650f
                        polygon(listOf(ox to (oy-220f), (ox+260f) to (oy-90f), ox to (oy+40f), (ox-260f) to (oy-90f)), android.graphics.Color.rgb(30, 83, 112))
                        polygon(listOf((ox-260f) to (oy-90f), ox to (oy+40f), ox to (oy+300f), (ox-260f) to (oy+170f)), android.graphics.Color.rgb(13, 47, 72))
                        polygon(listOf(ox to (oy+40f), (ox+260f) to (oy-90f), (ox+260f) to (oy+170f), ox to (oy+300f)), android.graphics.Color.rgb(20, 63, 91))
                        line(ox-260f, oy-90f, ox, oy-220f, cyan, 4f)
                        line(ox, oy-220f, ox+260f, oy-90f, cyan, 4f)
                        line(ox, oy-220f, ox, oy+40f, cyan, 4f)
                        line(ox, oy+40f, ox, oy+300f, gridLineColor, 3f)
                        text("TOP / ROOF PLANE", 90f, 1030f, 22f, muted)
                        text("SIDE ELEVATIONS", 760f, 1030f, 22f, muted)
                    }
                    lower.contains("house") || lower.contains("home") || lower.contains("floor plan") ||
                        lower.contains("room") || lower.contains("bedroom") || lower.contains("kitchen") -> {
                        text("CONCEPT FLOOR PLAN", 90f, 315f, 26f, cyan, true)
                        box(120f, 370f, 1080f, 1010f, cyan, true, 0f)
                        // Interior partitions and room labels.
                        line(600f, 370f, 600f, 1010f, white, 9f)
                        line(120f, 690f, 1080f, 690f, white, 9f)
                        line(600f, 835f, 1080f, 835f, white, 9f)
                        text("LIVING ROOM", 205f, 555f, 31f, cyan, true)
                        text("BEDROOM 1", 735f, 555f, 28f, cyan, true)
                        text("KITCHEN", 220f, 860f, 29f, cyan, true)
                        text("BATH", 745f, 785f, 25f, cyan, true)
                        text("BEDROOM 2", 735f, 940f, 25f, cyan, true)
                        // Door openings are shown as gaps with simple swing arcs.
                        line(575f, 470f, 575f, 590f, panel, 13f)
                        line(600f, 735f, 710f, 735f, panel, 13f)
                        text("SCHEMATIC ONLY • ADD REAL DIMENSIONS BEFORE CONSTRUCTION", 90f, 1080f, 17f, muted)
                    }
                    lower.contains("diagram") || lower.contains("flow") || lower.contains("process") ||
                        lower.contains("system") || lower.contains("steps") -> {
                        text("PROCESS / SYSTEM DIAGRAM", 90f, 315f, 26f, cyan, true)
                        val labels = listOf("INPUT / REQUEST", "ANALYSE", "PLAN", "EXECUTE", "RESULT")
                        val ys = listOf(390f, 520f, 650f, 780f, 910f)
                        labels.forEachIndexed { index, label ->
                            box(250f, ys[index], 950f, ys[index] + 82f, panel, false, 18f)
                            box(250f, ys[index], 950f, ys[index] + 82f, cyan, true, 18f)
                            text(label, 330f, ys[index] + 53f, 27f, white, true)
                            if (index < labels.lastIndex) {
                                line(600f, ys[index] + 84f, 600f, ys[index+1] - 7f, cyan, 5f)
                                polygon(listOf(588f to (ys[index+1]-18f), 612f to (ys[index+1]-18f), 600f to (ys[index+1]-3f)), cyan)
                            }
                        }
                    }
                    else -> {
                        text("DESIGN CONCEPT BOARD", 90f, 315f, 26f, cyan, true)
                        box(90f, 370f, 1110f, 1010f, panel, false, 28f)
                        box(145f, 430f, 555f, 760f, cyan, true, 20f)
                        box(645f, 430f, 1055f, 760f, gridLineColor, true, 20f)
                        polygon(listOf(220f to 680f, 350f to 500f, 480f to 680f), android.graphics.Color.rgb(25, 103, 129))
                        polygon(listOf(710f to 690f, 850f to 485f, 990f to 690f), android.graphics.Color.rgb(31, 75, 112))
                        text("FORM & SHAPE", 175f, 825f, 25f, cyan, true)
                        text("LAYOUT & STYLE", 675f, 825f, 25f, cyan, true)
                        text("Use this as a starting sketch. Refine materials, sizes and details.", 145f, 930f, 20f, muted)
                    }
                }
                runOnUiThread { callback(Result.success(bitmap)) }
            } catch (error: Exception) {
                val message = error.message ?: "Could not render the local design."
                runOnUiThread { callback(Result.failure(IllegalStateException(message))) }
            }
        }.start()
    }

    private fun askJarvis(conversation: List<Pair<String, String>>, assistant: String = BuildConfig.FLAVOR, maxTokens: Int? = null, callback: (Result<String>) -> Unit) {
        Thread {
            var connection: HttpURLConnection? = null
            try {
                val conn = URL(JARVIS_API_URL).openConnection() as HttpURLConnection
                connection = conn
                conn.requestMethod = "POST"
                conn.connectTimeout = 20000
                conn.readTimeout = 45000
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                conn.setRequestProperty("Accept", "application/json")
                val history = JSONArray()
                conversation.forEach { item ->
                    val role = if (item.first == "YOU") "user" else "assistant"
                    history.put(JSONObject().put("role", role).put("content", item.second))
                }
                val requestBody = JSONObject().put("messages", history).put("assistant", assistant)
                if (maxTokens != null) requestBody.put("max_tokens", maxTokens.coerceIn(24, 64))
                val body = requestBody.toString()
                conn.outputStream.use { output -> output.write(body.toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val responseText = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val response = JSONObject(responseText)
                if (code !in 200..299) throw IllegalStateException(response.optString("error", "HTTP " + code))
                val reply = response.optString("reply", "").trim()
                if (reply.isBlank()) throw IllegalStateException("The AI returned an empty reply.")
                runOnUiThread { callback(Result.success(reply)) }
            } catch (error: Exception) {
                val message = error.message ?: "Could not reach the JARVIS server."
                runOnUiThread { callback(Result.failure(IllegalStateException(message))) }
            } finally {
                connection?.disconnect()
            }
        }.start()
    }

    private fun launchSpeech() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, languageTag)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to JARVIS")
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        try { speechLauncher.launch(intent) }
        catch (_: Exception) {
            onVoiceResult?.invoke("Speech recognition is unavailable on this device.")
        }
    }

    override fun onInit(result: Int) {
        ttsReady = result == TextToSpeech.SUCCESS
        if (ttsReady) {
            val meetingScript = pendingTeamScript
            if (!meetingScript.isNullOrBlank()) {
                val meetingIndex = pendingTeamIndex
                pendingTeamScript = null
                speakTeamTurn(meetingScript, meetingIndex)
                return
            }
            // Play startup music, then let the four assistants introduce themselves in sequence.
            playStartupBgm()
            Thread {
                try { Thread.sleep(4900L) } catch (_: InterruptedException) { }
                runOnUiThread {
                    if (!isFinishing && ttsReady) {
                        if (BuildConfig.FLAVOR == "jarvis") {
                            startStartupTeamWelcome()
                        } else {
                            val greeting = when (BuildConfig.FLAVOR) {
                                "ultron" -> "Hi Boss, मैं आपकी क्या मदद करूँ?"
                                "maya" -> "Hello my sweet boss. I love you."
                                "bijli" -> "क्या बॉस, नाराज़ हो क्या?"
                                else -> "क्या बात है बॉस, आज आपकी सेवा में बंदा हाज़िर है।"
                            }
                            val greetingLanguage = if (BuildConfig.FLAVOR == "maya") languageTag else "hi-IN"
                            speak(greeting, greetingLanguage)
                        }
                    }
                }
            }.start()
        }
    }

    private fun playStartupBgm() {
        // Original synthesized sci-fi startup cue; no movie soundtrack is used.
        val sampleRate = 22050
        val durationSeconds = 4.6
        val sampleCount = (sampleRate * durationSeconds).toInt()
        val pcm = ShortArray(sampleCount)
        for (i in 0 until sampleCount) {
            val t = i.toDouble() / sampleRate
            val fadeIn = minOf(1.0, t / 0.30)
            val fadeOut = minOf(1.0, (durationSeconds - t) / 1.15)
            val pad = sin(2.0 * PI * 110.0 * t) * 0.42 +
                sin(2.0 * PI * 164.81 * t) * 0.28 +
                sin(2.0 * PI * 220.0 * t) * 0.20 +
                sin(2.0 * PI * 329.63 * t) * 0.10
            fun chime(start: Double, frequency: Double): Double {
                val elapsed = t - start
                if (elapsed < 0.0) return 0.0
                return sin(2.0 * PI * frequency * elapsed) *
                    exp(-elapsed * 2.8) * 0.24
            }
            val melody = chime(0.35, 440.0) + chime(0.92, 554.37) +
                chime(1.58, 659.25) + chime(2.38, 880.0)
            val value = ((pad + melody) * fadeIn * fadeOut * 0.48)
                .coerceIn(-1.0, 1.0)
            pcm[i] = (value * Short.MAX_VALUE).toInt().toShort()
        }

        try {
            startupAudioTrack?.release()
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(pcm.size * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            startupAudioTrack = track
            if (track.state != AudioTrack.STATE_INITIALIZED) throw IllegalStateException("AudioTrack initialization failed")
            track.setVolume(1.0f)
            track.write(pcm, 0, pcm.size)
            track.play()
            Thread {
                try { Thread.sleep((durationSeconds * 1000).toLong() + 250L) }
                catch (_: InterruptedException) { }
                runOnUiThread {
                    if (startupAudioTrack === track) {
                        try { track.stop() } catch (_: Exception) { }
                        track.release()
                        startupAudioTrack = null
                    }
                }
            }.start()
        } catch (_: Exception) {
            startupAudioTrack?.release()
            startupAudioTrack = null
        }
    }

    private fun speak(text: String, tag: String) {
        if (!ttsReady) { setOrbState(WakeWordService.STATE_IDLE); return }
        setOrbState(WakeWordService.STATE_SPEAKING)
        tts?.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) { }
            override fun onDone(utteranceId: String?) {
                runOnUiThread { setOrbState(WakeWordService.STATE_IDLE) }
            }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                runOnUiThread { setOrbState(WakeWordService.STATE_IDLE) }
            }
            override fun onError(utteranceId: String?, errorCode: Int) {
                runOnUiThread { setOrbState(WakeWordService.STATE_IDLE) }
            }
        })
        val result = tts?.setLanguage(Locale.forLanguageTag(tag))
        if (result == TextToSpeech.LANG_MISSING_DATA ||
            result == TextToSpeech.LANG_NOT_SUPPORTED) tts?.setLanguage(Locale.US)

        // Character-specific TTS delivery. Actual timbre depends on the installed Android voice.
        when (BuildConfig.FLAVOR) {
            "ultron" -> { tts?.setPitch(0.32f); tts?.setSpeechRate(0.66f) }
            "maya" -> { tts?.setPitch(1.12f); tts?.setSpeechRate(0.94f) }
            "bijli" -> { tts?.setPitch(1.22f); tts?.setSpeechRate(0.98f) }
            else -> { tts?.setPitch(0.55f); tts?.setSpeechRate(0.78f) }
        }
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "jarvis-reply")
    }

    override fun onDestroy() {
        onVoiceResult = null
        tts?.stop()
        tts?.shutdown()
        startupAudioTrack?.let { track ->
            try { track.stop() } catch (_: Exception) { }
            track.release()
        }
        startupAudioTrack = null
        offlineQwen?.close()
        offlineQwen = null
        super.onDestroy()
    }
}

@Composable
private fun LanguageChip(label: String, tag: String, selected: String, onSelect: (String) -> Unit) {
    FilterChip(selected = selected == tag, onClick = { onSelect(tag) },
        label = { Text(label, fontSize = 12.sp) })
}



@Composable
private fun FuturisticIdentityHeader(flavor: String, accent: Color) {
    val title = when (flavor) { "ultron" -> "U.L.T.R.O.N."; "maya" -> "M.A.Y.A."; "bijli" -> "B.I.J.L.I."; else -> "J.A.R.V.I.S." }
    val subtitle = when (flavor) { "ultron" -> "ULTRON TACTICAL ASSISTANT"; "maya" -> "MAYA STRATEGIC ASSISTANT"; "bijli" -> "BIJLI PERSONAL ASSISTANT"; else -> "JARVIS COMMAND ASSISTANT" }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, color = accent, fontSize = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = 5.sp)
        Spacer(Modifier.height(7.dp))
        Canvas(Modifier.size(width = 72.dp, height = 72.dp)) {
            val w = size.width; val h = size.height
            drawCircle(Color(0xFF00DDF5).copy(alpha = 0.12f), w * 0.48f)
            drawRoundRect(Color(0xFF00DDF5), Offset(w*.18f,h*.20f), androidx.compose.ui.geometry.Size(w*.64f,h*.62f), androidx.compose.ui.geometry.CornerRadius(w*.22f), style=Stroke(3.dp.toPx()))
            drawRoundRect(Color(0xFF00DDF5), Offset(w*.08f,h*.39f), androidx.compose.ui.geometry.Size(w*.12f,h*.24f), androidx.compose.ui.geometry.CornerRadius(4.dp.toPx()))
            drawRoundRect(Color(0xFF00DDF5), Offset(w*.80f,h*.39f), androidx.compose.ui.geometry.Size(w*.12f,h*.24f), androidx.compose.ui.geometry.CornerRadius(4.dp.toPx()))
            drawCircle(Color.White, 3.dp.toPx(), Offset(w*.38f,h*.43f))
            drawCircle(Color.White, 3.dp.toPx(), Offset(w*.62f,h*.43f))
            drawArc(Color(0xFF00DDF5), 15f, 150f, false, Offset(w*.35f,h*.47f), androidx.compose.ui.geometry.Size(w*.30f,h*.23f), style=Stroke(2.dp.toPx()))
            drawLine(Color(0xFF00DDF5), Offset(w*.42f,h*.87f), Offset(w*.58f,h*.87f), 3.dp.toPx())
        }
        Spacer(Modifier.height(5.dp))
        Text(subtitle, color = Color(0xFFA8B8D0), fontSize = 10.sp, letterSpacing = 3.sp)
    }
}

@Composable
private fun HolographicSystemPanel(flavor: String, accent: Color) {
    val transition = rememberInfiniteTransition(label = "hologram-panel")
    val spin by transition.animateFloat(0f, 360f, infiniteRepeatable(tween(12000, easing = LinearEasing)), label = "holo-spin")
    val pulse by transition.animateFloat(0.92f, 1.04f, infiniteRepeatable(tween(1400), RepeatMode.Reverse), label = "holo-pulse")
    val label = when (flavor) { "ultron" -> "ULTRON // FLASH NETWORK"; "maya" -> "MAYA // AGNI NETWORK"; "bijli" -> "BIJLI // ENERGY NETWORK"; else -> "JARVIS // THUNDER NETWORK" }
    Card(Modifier.fillMaxWidth().height(286.dp), shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xE805101F)),
        border = androidx.compose.foundation.BorderStroke(1.dp, accent.copy(alpha=.65f))) {
        Box(Modifier.fillMaxSize()) {
            Canvas(Modifier.fillMaxSize()) {
                val w=size.width; val h=size.height
                for(i in 0..10) drawLine(accent.copy(alpha=.06f), Offset(w*i/10f,0f), Offset(w*i/10f,h), 1.dp.toPx())
                for(i in 0..8) drawLine(accent.copy(alpha=.05f), Offset(0f,h*i/8f), Offset(w,h*i/8f), 1.dp.toPx())
                val cx=w/2f; val cy=h*.53f; val r=minOf(w*.31f,h*.43f)*pulse
                for(i in 0..4) drawCircle(if(i%2==0) accent.copy(alpha=.34f) else Color(0xFF13DFF2).copy(alpha=.42f), r*(.35f+i*.16f), Offset(cx,cy), style=Stroke(if(i==4) 3.dp.toPx() else 1.3.dp.toPx()))
                drawOval(Color(0xFF19DCEB).copy(alpha=.34f), Offset(cx-r*1.28f,cy-r*.35f), androidx.compose.ui.geometry.Size(r*2.56f,r*.70f), style=Stroke(2.dp.toPx()))
                val rad=Math.toRadians(spin.toDouble())
                drawLine(accent,Offset(cx,cy),Offset(cx+kotlin.math.cos(rad).toFloat()*r*1.38f,cy+kotlin.math.sin(rad).toFloat()*r*1.38f),2.5.dp.toPx(),cap=StrokeCap.Round)
                drawCircle(Color(0xFFB9F8FF),4.dp.toPx(),Offset(cx,cy))
                drawLine(Color(0xFF1BE6F4).copy(alpha=.55f),Offset(w*.18f,cy),Offset(w*.82f,cy),1.5.dp.toPx())
            }
            Column(Modifier.fillMaxWidth().padding(top=10.dp), horizontalAlignment=Alignment.CenterHorizontally) {
                Text(label, color=accent, fontSize=9.sp, fontWeight=FontWeight.Bold, letterSpacing=1.4.sp)
                Spacer(Modifier.weight(1f))
                Text("HOLOGRAPHIC SYSTEM  •  STANDBY", color=Color(0xFF58E9F2), fontSize=8.sp, letterSpacing=1.2.sp)
                Spacer(Modifier.height(10.dp))
            }
            Row(Modifier.fillMaxSize().padding(10.dp), horizontalArrangement=Arrangement.SpaceBetween, verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement=Arrangement.SpaceBetween) {
                    MiniSignalChart(accent)
                    Spacer(Modifier.height(72.dp))
                    MiniSignalChart(accent)
                }
                Spacer(Modifier.weight(2f))
                Column(Modifier.weight(1f), verticalArrangement=Arrangement.SpaceBetween) {
                    MiniSignalChart(accent)
                    Spacer(Modifier.height(72.dp))
                    MiniSignalChart(accent)
                }
            }
        }
    }
}

@Composable
private fun MiniSignalChart(accent: Color) {
    Canvas(Modifier.fillMaxWidth().height(58.dp)) {
        drawRect(accent.copy(alpha=.16f), style=Stroke(1.dp.toPx()))
        val pts=listOf(.12f to .72f,.30f to .42f,.43f to .48f,.62f to .24f,.78f to .70f,.92f to .35f)
        for(i in 0 until pts.lastIndex) drawLine(Color(0xFF31DDEB),Offset(size.width*pts[i].first,size.height*pts[i].second),Offset(size.width*pts[i+1].first,size.height*pts[i+1].second),2.dp.toPx())
        for(i in 0..4) drawRect(accent.copy(alpha=.65f),Offset(size.width*(.12f+i*.17f),size.height*(.72f-(i%3)*.13f)),androidx.compose.ui.geometry.Size(size.width*.07f,size.height*(.18f+(i%3)*.13f)))
    }
}

@Composable
private fun GlobalIntelligencePanel(flavor: String, accent: Color) {
    val transition=rememberInfiniteTransition(label="global-grid")
    val rotate by transition.animateFloat(0f,360f,infiniteRepeatable(tween(18000,easing=LinearEasing)),label="globe-rotation")
    val node=when(flavor){"ultron"->"SECURITY NODE";"maya"->"STRATEGY NODE";"bijli"->"EXECUTION NODE";else->"GLOBAL NODE"}
    Card(Modifier.fillMaxWidth(),shape=RoundedCornerShape(18.dp),colors=CardDefaults.cardColors(containerColor=Color(0xE805101F)),
        border=androidx.compose.foundation.BorderStroke(1.dp,accent.copy(alpha=.42f))) {
        Column(Modifier.fillMaxWidth().padding(14.dp)) {
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
                Text("GLOBAL INTELLIGENCE GRID",color=Color(0xFFFFC857),fontSize=10.sp,fontWeight=FontWeight.Bold,letterSpacing=1.4.sp)
                Text("● STANDBY",color=Color(0xFF55D9BE),fontSize=9.sp,letterSpacing=1.sp)
            }
            Box(Modifier.fillMaxWidth().height(210.dp),contentAlignment=Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val c=center; val r=size.minDimension*.39f
                    for(i in 0..3) drawCircle(Color(0xFFFFC857).copy(alpha=.22f),r*(.55f+i*.17f),c,style=Stroke(1.2.dp.toPx()))
                    drawOval(Color(0xFFFFC857).copy(alpha=.45f),Offset(c.x-r,c.y-r*.36f),androidx.compose.ui.geometry.Size(r*2,r*.72f),style=Stroke(1.5.dp.toPx()))
                    drawOval(Color(0xFF29DCEB).copy(alpha=.32f),Offset(c.x-r*.43f,c.y-r),androidx.compose.ui.geometry.Size(r*.86f,r*2),style=Stroke(1.2.dp.toPx()))
                    val a=Math.toRadians(rotate.toDouble())
                    drawLine(Color(0xFFFFC857),c,Offset(c.x+kotlin.math.cos(a).toFloat()*r,c.y+kotlin.math.sin(a).toFloat()*r),2.dp.toPx())
                    drawCircle(Color(0xFFFFC857),3.dp.toPx(),c)
                }
                Column(horizontalAlignment=Alignment.CenterHorizontally) {
                    Text("EARTH",color=Color.White,fontSize=17.sp,fontWeight=FontWeight.Bold,letterSpacing=3.sp)
                    Text("• $node",color=Color(0xFFFFC857),fontSize=9.sp,letterSpacing=1.6.sp)
                }
                Text("NORTH / 90°",Modifier.align(Alignment.TopStart).padding(top=18.dp),color=Color(0xFFC8A94E),fontSize=7.sp)
                Text("SOUTH / 90°",Modifier.align(Alignment.BottomEnd).padding(bottom=16.dp),color=Color(0xFFC8A94E),fontSize=7.sp)
            }
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(7.dp)) {
                listOf("WEB INTEL" to "READY","VISION" to "LOCAL AI","TEAM LINK" to "4 NODES").forEach { item ->
                    Column(Modifier.weight(1f).background(Color(0xFF08283A),RoundedCornerShape(9.dp)).padding(9.dp)) {
                        Text(item.first,color=Color(0xFFC8A94E),fontSize=7.sp,letterSpacing=.8.sp)
                        Spacer(Modifier.height(8.dp))
                        Text(item.second,color=Color(0xFFEAF8FF),fontSize=9.sp,fontWeight=FontWeight.Bold)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text("SYSTEM: SYSTEM STANDBY",color=Color(0xFF8FAFC0),fontSize=8.sp,letterSpacing=1.sp)
        }
    }
}

@Composable
private fun DigitalTelemetryPanel(flavor: String, accent: Color) {
    val transition = rememberInfiniteTransition(label = "digital-telemetry")
    val sweep by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Reverse),
        label = "telemetry-sweep"
    )
    val title = when (flavor) {
        "ultron" -> "ULTRON // TACTICAL NETWORK"
        "maya" -> "MAYA // STRATEGIC NEURAL GRID"
        "bijli" -> "BIJLI // EXECUTION POWER GRID"
        else -> "JARVIS // COMMAND INTERFACE"
    }
    val node = when (flavor) {
        "ultron" -> "SECURITY NODE"
        "maya" -> "STRATEGY NODE"
        "bijli" -> "EXECUTION NODE"
        else -> "COORDINATION NODE"
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF061B2A)),
        border = androidx.compose.foundation.BorderStroke(1.dp, accent.copy(alpha = 0.48f))
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween) {
                Text(title, color = accent, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp)
                Text("● LINK ACTIVE", color = Color(0xFF62E6C4), fontSize = 8.sp, letterSpacing = 0.8.sp)
            }
            Spacer(Modifier.height(9.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("CORE" to "READY", "NODE" to node, "MODE" to "ONLINE").forEach { item ->
                    Column(
                        Modifier.weight(1f).background(Color(0xFF0A2B3E), RoundedCornerShape(7.dp)).padding(7.dp)
                    ) {
                        Text(item.first, color = Color(0xFF6F9DB2), fontSize = 7.sp, letterSpacing = 1.sp)
                        Text(item.second, color = Color(0xFFE4F8FF), fontSize = if (item.second.length > 10) 7.sp else 9.sp,
                            fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
            }
            Spacer(Modifier.height(9.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("DATA STREAM", color = Color(0xFF6F9DB2), fontSize = 7.sp, letterSpacing = 1.sp)
                Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(1f).height(5.dp).background(Color(0xFF102F42), RoundedCornerShape(5.dp))) {
                    Box(Modifier.fillMaxWidth(sweep.coerceIn(0.12f, 1f)).fillMaxHeight()
                        .background(accent, RoundedCornerShape(5.dp)))
                }
                Spacer(Modifier.width(8.dp))
                Text("SYNC", color = accent, fontSize = 7.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun CoreMetric(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 2.dp)) {
        Text(label, color = Color(0xFF91AFC3), fontSize = 8.sp, fontWeight = FontWeight.Medium)
        Text(value, color = Color(0xFFEAF6FF), fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun MatrixRain(flavor: String) {
    val matrixColor = when (flavor) {
        "ultron" -> android.graphics.Color.rgb(255, 65, 75)
        "maya" -> android.graphics.Color.rgb(255, 126, 174)
        "bijli" -> android.graphics.Color.rgb(255, 200, 87)
        else -> android.graphics.Color.rgb(69, 215, 255)
    }
    val transition = rememberInfiniteTransition(label = "matrix-rain")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(7200, easing = LinearEasing), repeatMode = RepeatMode.Restart),
        label = "matrix-fall"
    )
    val glitch by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(430, easing = LinearEasing), repeatMode = RepeatMode.Restart),
        label = "glitch-flicker"
    )
    Canvas(Modifier.fillMaxSize()) {
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = matrixColor
            textSize = 10.dp.toPx()
            typeface = android.graphics.Typeface.MONOSPACE
            alpha = 86
        }
        val native = drawContext.canvas.nativeCanvas
        val columnCount = 19
        val travelRange = size.height + 340f
        val tick = (progress * 1000f).toInt()
        for (column in 0 until columnCount) {
            val x = size.width * (column + 0.5f) / columnCount
            val offset = (progress * travelRange + column * 83f) % travelRange
            for (row in 0 until 16) {
                val y = offset - row * 21f
                if (y in 0f..size.height) {
                    val token = when ((column + row) % 6) {
                        0 -> "0101:" + (column * 31 + row * 7).toString(16).uppercase(Locale.ROOT)
                        1 -> "0x" + (row * 17 + column).toString(16).uppercase(Locale.ROOT)
                        2 -> "AI_" + column + "_SYNC"
                        3 -> "SYS://NODE_" + (row + 1)
                        4 -> "10110011"
                        else -> "PKT_" + ((tick + column * row) % 999)
                    }
                    val flickerNow = ((column * 13 + row * 7 + tick) % 29) < 2 && glitch > 0.25f
                    paint.alpha = if (flickerNow) 155 else (82 - row * 3).coerceAtLeast(18)
                    if (flickerNow) native.drawText(token, x + 2.5f, y, paint)
                    native.drawText(token, x, y, paint)
                }
            }
        }
        val scanY = progress * size.height
        val scanPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = matrixColor
            alpha = 22
            strokeWidth = 1.2.dp.toPx()
        }
        native.drawLine(0f, scanY, size.width, scanY, scanPaint)
        val telemetry = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = matrixColor
            alpha = 92
            textSize = 8.dp.toPx()
            typeface = android.graphics.Typeface.MONOSPACE
        }
        val tag = when (flavor) {
            "ultron" -> "ULTRON // FAST-SCAN"
            "maya" -> "MAYA // AGNI-LINK"
            "bijli" -> "BIJLI // VAJRA-NET"
            else -> "JARVIS // THUNDER-LINK"
        }
        native.drawText(tag, 12.dp.toPx(), 22.dp.toPx(), telemetry)
        native.drawText("LIVE FEED  •  HEX STREAM  •  " + (tick % 10000), 12.dp.toPx(), 35.dp.toPx(), telemetry)
    }
}
@Composable
private fun EnergyBackdrop(flavor: String) {
    val core = when (flavor) {
        "maya" -> Color(0xFFFF4B18)
        "bijli" -> Color(0xFFFFC857)
        "ultron" -> Color(0xFFFF334D)
        else -> Color(0xFF35C8FF)
    }
    val outer = when (flavor) {
        "maya" -> Color(0xFF7D1608)
        "bijli" -> Color(0xFF542A9B)
        "ultron" -> Color(0xFF5B0B20)
        else -> Color(0xFF103B70)
    }
    val pulse = rememberInfiniteTransition()
    val expansion by pulse.animateFloat(
        initialValue = 0.12f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2400), RepeatMode.Restart)
    )
    Canvas(Modifier.fillMaxSize()) {
        val c = center
        val maxRadius = size.maxDimension * 0.78f
        drawCircle(outer.copy(alpha = 0.13f), maxRadius * 0.72f, c)
        drawCircle(core.copy(alpha = 0.12f), maxRadius * 0.38f, c)
        drawCircle(core.copy(alpha = (1f - expansion) * 0.32f), maxRadius * expansion, c,
            style = Stroke(2.dp.toPx()))
        if (flavor == "maya") {
            for (i in 0..8) {
                val angle = i * (Math.PI / 4.5)
                val start = Offset(c.x + kotlin.math.cos(angle).toFloat() * 32f, c.y + kotlin.math.sin(angle).toFloat() * 32f)
                val end = Offset(c.x + kotlin.math.cos(angle).toFloat() * maxRadius * 0.9f, c.y + kotlin.math.sin(angle).toFloat() * maxRadius * 0.9f)
                drawLine(core.copy(alpha = 0.13f), start, end, strokeWidth = 2.dp.toPx())
            }
        } else if (flavor == "bijli") {
            for (i in 0..10) {
                val x = size.width * (i / 10f)
                drawLine(core.copy(alpha = 0.10f), Offset(x, 0f), Offset(c.x + (x - c.x) * 0.15f, c.y), strokeWidth = 1.dp.toPx())
            }
        }
    }
}

@Composable
private fun Reactor(flavor: String, modifier: Modifier = Modifier.size(292.dp)) {
    val core = when (flavor) {
        "maya" -> Color(0xFFFF7A24)
        "bijli" -> Color(0xFF8B5CF6)
        "ultron" -> Color(0xFFE0B52F)
        else -> Color(0xFF45D7FF)
    }
    val secondary = when (flavor) {
        "maya" -> Color(0xFFFFC07A)
        "bijli" -> Color(0xFFC6AEFF)
        "ultron" -> Color(0xFFFFEE9A)
        else -> Color(0xFF9CEBFF)
    }
    val symbol = when (flavor) { "maya" -> "अ"; "bijli" -> "ϟ"; "ultron" -> "U"; else -> "J" }
    val label = when (flavor) {
        "maya" -> "AGNI • FIRE CORE"
        "bijli" -> "VAJRA • VOLT CORE"
        "ultron" -> "FLASH • SPEED CORE"
        else -> "THUNDER • POWER CORE"
    }
    val scan = rememberInfiniteTransition(label = "radar-hud")
    val rotation by scan.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(if (flavor == "ultron") 1700 else 3200, easing = LinearEasing), RepeatMode.Restart),
        label = "radar-sweep"
    )
    val pulse by scan.animateFloat(
        initialValue = 0.82f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(tween(1100), RepeatMode.Reverse),
        label = "radar-pulse"
    )
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val c = center
            val radius = size.minDimension * 0.43f
            val stroke = 1.2.dp.toPx()
            for (ring in 1..4) {
                drawCircle(
                    if (ring % 2 == 0) secondary.copy(alpha = 0.30f) else core.copy(alpha = 0.42f),
                    radius * ring / 4f,
                    c,
                    style = Stroke(if (ring == 4) 2.4.dp.toPx() else stroke)
                )
            }
            drawCircle(core.copy(alpha = 0.10f), radius * 0.98f * pulse, c)
            for (tick in 0 until 60) {
                val angle = Math.toRadians(tick * 6.0)
                val inner = radius * if (tick % 5 == 0) 0.88f else 0.93f
                val outer = radius * 0.99f
                drawLine(
                    secondary.copy(alpha = if (tick % 5 == 0) 0.72f else 0.28f),
                    Offset(c.x + kotlin.math.cos(angle).toFloat() * inner, c.y + kotlin.math.sin(angle).toFloat() * inner),
                    Offset(c.x + kotlin.math.cos(angle).toFloat() * outer, c.y + kotlin.math.sin(angle).toFloat() * outer),
                    strokeWidth = if (tick % 5 == 0) 1.6.dp.toPx() else 0.7.dp.toPx()
                )
            }
            drawLine(core.copy(alpha = 0.18f), Offset(c.x - radius, c.y), Offset(c.x + radius, c.y), strokeWidth = stroke)
            drawLine(core.copy(alpha = 0.18f), Offset(c.x, c.y - radius), Offset(c.x, c.y + radius), strokeWidth = stroke)
            drawArc(
                core.copy(alpha = 0.16f), rotation - 28f, 56f, true,
                topLeft = Offset(c.x - radius, c.y - radius),
                size = androidx.compose.ui.geometry.Size(radius * 2f, radius * 2f)
            )
            val sweepAngle = Math.toRadians(rotation.toDouble())
            drawLine(
                core.copy(alpha = 0.95f), c,
                Offset(c.x + kotlin.math.cos(sweepAngle).toFloat() * radius, c.y + kotlin.math.sin(sweepAngle).toFloat() * radius),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawCircle(secondary.copy(alpha = 0.18f), radius * 0.31f, c)
            drawCircle(core.copy(alpha = 0.78f), radius * 0.16f, c, style = Stroke(2.dp.toPx()))
            if (flavor == "maya") {
                for (i in 0..7) {
                    val angle = Math.toRadians(i * 45.0 + rotation * 0.18)
                    drawLine(
                        secondary.copy(alpha = 0.55f),
                        Offset(c.x + kotlin.math.cos(angle).toFloat() * radius * 0.22f, c.y + kotlin.math.sin(angle).toFloat() * radius * 0.22f),
                        Offset(c.x + kotlin.math.cos(angle).toFloat() * radius * 0.34f, c.y + kotlin.math.sin(angle).toFloat() * radius * 0.34f),
                        strokeWidth = 2.dp.toPx()
                    )
                }
            } else if (flavor == "ultron") {
                for (i in 0..5) {
                    val y = c.y - radius * 0.6f + i * radius * 0.24f
                    drawLine(secondary.copy(alpha = 0.42f), Offset(c.x - radius * 0.55f, y), Offset(c.x + radius * 0.55f, y), strokeWidth = 1.dp.toPx())
                }
            } else if (flavor == "bijli") {
                for (i in 0..5) {
                    val angle = Math.toRadians(i * 60.0 + rotation)
                    val p1 = Offset(c.x + kotlin.math.cos(angle).toFloat() * radius * 0.48f, c.y + kotlin.math.sin(angle).toFloat() * radius * 0.48f)
                    val p2 = Offset(c.x + kotlin.math.cos(angle + 0.22).toFloat() * radius * 0.63f, c.y + kotlin.math.sin(angle + 0.22).toFloat() * radius * 0.63f)
                    val p3 = Offset(c.x + kotlin.math.cos(angle + 0.08).toFloat() * radius * 0.78f, c.y + kotlin.math.sin(angle + 0.08).toFloat() * radius * 0.78f)
                    drawLine(secondary.copy(alpha = 0.8f), p1, p2, strokeWidth = 2.dp.toPx())
                    drawLine(secondary.copy(alpha = 0.8f), p2, p3, strokeWidth = 2.dp.toPx())
                }
            }
            drawCircle(core, 3.dp.toPx(), c)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(symbol, color = Color.White, fontSize = 46.sp, fontWeight = FontWeight.Light)
            Text(label, color = core, fontSize = 8.sp, letterSpacing = 1.3.sp)
            Spacer(Modifier.height(8.dp))
            Text("RADAR " + rotation.toInt().toString().padStart(3, '0') + "°", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Text("SIGNAL 98.7%  •  SCANNING", color = secondary, fontSize = 8.sp, letterSpacing = 0.8.sp)
        }
    }
}


private fun detectLanguageTag(text: String): String {
    val lower = text.lowercase(Locale.ROOT)
    val hasDevanagari = text.any { it in '\u0900'..'\u097F' }
    if (!hasDevanagari) return "en-IN"

    // Prefer distinctive Marathi vocabulary and inflections over script-only detection.
    val marathiMarkers = listOf(
        "आहे", "आहेत", "नाही", "नाहीये", "मला", "तुम्हाला", "तुम्ही",
        "माझे", "माझा", "माझी", "तुमचा", "तुमची", "तुमचे", "काय",
        "कसा", "कशी", "कसे", "कसं", "उद्याच्या", "आजचा", "आजची",
        "कामाचे", "नियोजन", "करून", "सांगा", "पाहिजे", "होईल",
        "आहोत", "झाले", "झालं", "करतो", "करते", "करायचे", "करायचं",
        "आणि", "म्हणजे", "म्हणून", "साठी", "बद्दल", "कृपया"
    )
    val marathiHits = marathiMarkers.count { lower.contains(it) }
    return if (marathiHits > 0) "mr-IN" else "hi-IN"
}

private fun extractVisualDesignPrompt(command: String): String? {
    val text = command.trim()
    val patterns = listOf(
        Regex("^(?:please\\s+)?(?:create|generate|draw|make|build)\\s+(?:(?:me|us)\\s+)?(?:(?:an?|the)\\s+)?(?:(?:3d|2d)\\s+)?(?:image|picture|diagram|flowchart|chart|floor\\s+plan|home\\s+design|house\\s+design|room\\s+design|interior\\s+design|exterior\\s+design|logo|poster|illustration|concept\\s+art|model|plan)\\s*(?:of|for|showing|about)?\\s*(.+)$", RegexOption.IGNORE_CASE),
        Regex("^(?:please\\s+)?(?:show|find)\\s+me\\s+(?:an?\\s+)?(?:image|picture|diagram|illustration)\\s+(?:of|for)\\s+(.+)$", RegexOption.IGNORE_CASE),
        Regex("^(?:please\\s+)?(?:design|plan|visualize)\\s+(?:a|an|the)?\\s*(.+)$", RegexOption.IGNORE_CASE)
    )
    return patterns.firstNotNullOfOrNull { it.find(text)?.groupValues?.get(1)?.trim() }
        ?.takeIf { it.isNotBlank() }
}

private fun demoReply(command: String, language: String): String {
    val lower = command.lowercase(Locale.ROOT)
    return when {
        lower.contains("hello") || lower.contains("नमस्कार") ->
            when (language) {
                "mr-IN" -> "नमस्कार सर. मी तयार आहे."
                "hi-IN" -> "नमस्ते सर। मैं तैयार हूँ।"
                else -> "Hello, Sir. I am ready."
            }
        else -> when (language) {
            "mr-IN" -> "सर, तुमचा आदेश मिळाला. पूर्ण AI जोडणी पुढील आवृत्तीत येईल."
            "hi-IN" -> "सर, आपका आदेश मिल गया। पूर्ण AI कनेक्शन अगले संस्करण में आएगा।"
            else -> "Command received, Sir. Full AI connectivity will arrive in the next version."
        }
    }
}

@Composable
private fun UnifiedTeamCommandCenter(
    status: String,
    transcript: List<Pair<String, String>>,
    activeSpeaker: String?,
    aiMode: String,
    onTeamCouncil: () -> Unit,
    onTeamStatus: () -> Unit,
    onAskTeam: () -> Unit
) {
    val cyan = Color(0xFF20E8FF)
    val navy = Color(0xFF020814)
    val panel = Color(0xFF071B30)
    val agents = listOf(
        Triple("JARVIS", "Coordinator", Color(0xFF19DFFF)),
        Triple("ULTRON", "Cybersecurity", Color(0xFFFF365D)),
        Triple("MAYA", "Strategy & Analysis", Color(0xFFFFC247)),
        Triple("BIJLI", "Execution & Automation", Color(0xFFB65CFF))
    )
    val pulse = rememberInfiniteTransition(label = "team-command-center")
    val glow by pulse.animateFloat(
        initialValue = 0.28f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Reverse),
        label = "reactor-glow"
    )
    val sweep by pulse.animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(9000, easing = LinearEasing), RepeatMode.Restart),
        label = "reactor-sweep"
    )
    Column(
        modifier = Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(navy)
            .border(1.dp, cyan.copy(alpha = 0.8f), RoundedCornerShape(22.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        // Command-center header and live connection identity.
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("JARVIS 4-AI", color = cyan, fontSize = 25.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                Text("INTEGRATED COMMAND CENTER", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.7.sp)
                Text("JARVIS  +  ULTRON  +  MAYA  +  BIJLI", color = Color(0xFFB8D8EF), fontSize = 10.sp)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("● COMMAND CORE", color = Color(0xFF42F58D), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                Text("MODE: ${aiMode.uppercase()}", color = cyan, fontSize = 9.sp)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth()) {
            listOf("⌂ मुख्य", "♟ टीम रिपोर्ट", "▥ विश्लेषण", "⌕ संशोधन", "◈ सुरक्षा").forEachIndexed { index, label ->
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(8.dp))
                        .background(if (index == 0) Color(0xFF075A86) else Color(0xFF102744))
                        .border(1.dp, cyan.copy(alpha = if (index == 0) 0.95f else 0.48f), RoundedCornerShape(8.dp))
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) { Text(label, color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.SemiBold) }
            }
        }
        // Four specialist identities remain individually visible.
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.fillMaxWidth()) {
            agents.forEach { (name, role, color) ->
                val speaking = activeSpeaker == name
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                        .background(color.copy(alpha = if (speaking) 0.19f else 0.075f))
                        .border(1.dp, color.copy(alpha = if (speaking) glow else 0.65f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("◉", color = color, fontSize = 18.sp, fontWeight = FontWeight.Black)
                    Text(name, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                    Text(role, color = Color(0xFFD4E4F2), fontSize = 7.sp, maxLines = 1)
                    if (speaking) {
                        TeamVoiceWave(color, Modifier.fillMaxWidth().height(18.dp), true)
                        Text("SPEAKING", color = color, fontSize = 7.sp, fontWeight = FontWeight.Bold)
                    } else {
                        Text("TEAM MEMBER", color = Color(0xFF8FAFC8), fontSize = 7.sp)
                    }
                }
            }
        }
        // Reactor is a visual identity only; no fabricated CPU/RAM/network readings.
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF041326)),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(Modifier.fillMaxWidth().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("AI CORE REACTOR", color = cyan, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp)
                Box(Modifier.fillMaxWidth().height(188.dp), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.fillMaxSize()) {
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val radius = minOf(size.width * 0.30f, size.height * 0.39f)
                        drawCircle(Color(0xFF087BFF).copy(alpha = 0.10f + glow * 0.08f), radius * 1.55f, center)
                        drawCircle(cyan.copy(alpha = 0.75f), radius * 1.18f, center, style = Stroke(2.dp.toPx()))
                        drawCircle(Color(0xFFB14CFF).copy(alpha = glow), radius, center, style = Stroke(3.dp.toPx()))
                        drawCircle(Color(0xFF35AFFF).copy(alpha = 0.9f), radius * 0.78f, center, style = Stroke(1.5.dp.toPx()))
                        drawCircle(cyan.copy(alpha = 0.45f), radius * 0.53f, center, style = Stroke(1.dp.toPx()))
                        for (i in 0..23) {
                            val angle = (i * 15.0 + sweep) * Math.PI / 180.0
                            val inner = radius * 1.02f
                            val outer = radius * if (i % 3 == 0) 1.28f else 1.17f
                            val p1 = Offset(center.x + kotlin.math.cos(angle).toFloat() * inner, center.y + kotlin.math.sin(angle).toFloat() * inner)
                            val p2 = Offset(center.x + kotlin.math.cos(angle).toFloat() * outer, center.y + kotlin.math.sin(angle).toFloat() * outer)
                            drawLine(if (i % 3 == 0) Color(0xFFFF4DE1) else cyan.copy(alpha = 0.55f), p1, p2, 2.dp.toPx())
                        }
                        for (i in 0..5) {
                            val y = size.height * (0.18f + i * 0.13f)
                            drawLine(cyan.copy(alpha = 0.12f), Offset(size.width * 0.12f, y), Offset(size.width * 0.88f, y), 1.dp.toPx())
                        }
                        drawArc(Color(0xFF13DFFF).copy(alpha = 0.85f), sweep, 72f, false,
                            topLeft = Offset(center.x - radius * 1.34f, center.y - radius * 1.34f),
                            size = androidx.compose.ui.geometry.Size(radius * 2.68f, radius * 2.68f),
                            style = Stroke(2.dp.toPx()))
                        drawLine(Color(0xFF26DFFF).copy(alpha = glow * 0.45f), Offset(center.x, size.height * 0.04f), Offset(center.x, size.height * 0.96f), 1.dp.toPx())
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("4-AI", color = cyan, fontSize = 29.sp, fontWeight = FontWeight.Black)
                        Text("FUSION CORE", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                        Text("JARVIS • ULTRON • MAYA • BIJLI", color = Color(0xFFB8D8EF), fontSize = 8.sp)
                    }
                }
                Text(if (activeSpeaker != null) "$activeSpeaker • SPEAKING NOW" else "CORE VISUALIZATION • READY",
                    color = if (activeSpeaker != null) Color(0xFF54F59A) else cyan, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            }
        }
        // Live report panel is driven by the real Team Council transcript.
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("UNIFIED TEAM REPORT", color = cyan, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Text(if (transcript.isEmpty()) "WAITING FOR REPORT" else "LIVE • ${transcript.size} TURNS",
                color = if (transcript.isEmpty()) Color(0xFF9DB4C8) else Color(0xFF42F58D), fontSize = 8.sp, fontWeight = FontWeight.Bold)
        }
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = panel),
            shape = RoundedCornerShape(12.dp)
        ) {
            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (transcript.isEmpty()) {
                    Text("टीम काउन्सिल सुरू करा. प्रत्येक AI चे प्रत्यक्ष उत्तर येथे दिसेल आणि बोलताना संबंधित नावाजवळ waveform सक्रिय होईल.",
                        color = Color(0xFFD8EAF6), fontSize = 11.sp)
                } else {
                    transcript.takeLast(8).forEachIndexed { index, (speaker, report) ->
                        val color = agents.firstOrNull { it.first == speaker }?.third ?: cyan
                        Row(verticalAlignment = Alignment.Top) {
                            Column(Modifier.width(74.dp)) {
                                Text(speaker, color = color, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                                if (activeSpeaker == speaker) TeamVoiceWave(color, Modifier.width(45.dp).height(17.dp), true)
                            }
                            Text(report, color = Color.White, fontSize = 11.sp, modifier = Modifier.weight(1f))
                        }
                        if (index != transcript.takeLast(8).lastIndex) Spacer(Modifier.fillMaxWidth().height(1.dp).background(cyan.copy(alpha = 0.18f)))
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.fillMaxWidth()) {
            Button(onClick = onTeamCouncil, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF075F88)), contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)) {
                Text("▶ TEAM COUNCIL", fontSize = 8.sp, fontWeight = FontWeight.Bold)
            }
            Button(onClick = onTeamStatus, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF163A5D)), contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)) {
                Text("◉ TEAM STATUS", fontSize = 8.sp, fontWeight = FontWeight.Bold)
            }
            Button(onClick = onAskTeam, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF56246F)), contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)) {
                Text("✦ ASK ALL", fontSize = 8.sp, fontWeight = FontWeight.Bold)
            }
        }
        // Module names are navigation-style labels until connected to real screens.
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Color(0xFF061426)).padding(8.dp),
            horizontalArrangement = Arrangement.SpaceBetween) {
            listOf("AI संशोधन", "टीम समन्वय", "ऑटोमेशन", "वेब शोध", "डेटा", "सायबर सुरक्षा").forEach { label ->
                Text(label, color = cyan, fontSize = 7.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Color(0xFF061426)).padding(8.dp),
            horizontalArrangement = Arrangement.SpaceBetween) {
            Text("● CORE DISPLAY", color = Color(0xFF42F58D), fontSize = 8.sp)
            Text("● FOUR AI ROLES", color = cyan, fontSize = 8.sp)
            Text(if (transcript.isEmpty()) "● REPORT PENDING" else "● REPORT UPDATED", color = Color(0xFF42F58D), fontSize = 8.sp)
        }
        Text(status, color = Color(0xFF8FAFC8), fontSize = 8.sp, maxLines = 2)
    }
}

@Composable
private fun TeamVoiceWave(color: Color, modifier: Modifier = Modifier, active: Boolean) {
    val transition = rememberInfiniteTransition(label = "voice-wave")
    val phase by transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(600, easing = LinearEasing), RepeatMode.Restart),
        label = "wave-phase"
    )
    Canvas(modifier) {
        val bars = 13
        val gap = size.width / (bars * 1.7f)
        val barWidth = gap * 0.58f
        for (i in 0 until bars) {
            val x = i * gap + gap * 0.5f
            val wave = if (active) kotlin.math.abs(kotlin.math.sin((phase * 6.28f + i * 0.72f).toDouble())).toFloat() else 0.18f
            val h = size.height * (0.18f + wave * 0.78f)
            drawLine(color.copy(alpha = if (active) 0.55f + wave * 0.45f else 0.45f), Offset(x, (size.height - h) / 2f), Offset(x, (size.height + h) / 2f), barWidth, cap = androidx.compose.ui.graphics.StrokeCap.Round)
        }
    }
}


@Composable
private fun ElementalPowerHud(
    flavor: String,
    status: String,
    transcript: List<Pair<String, String>>,
    activeSpeaker: String?
) {
    data class PowerMode(val id: String, val title: String, val power: String, val primary: Color, val secondary: Color)
    val modes = listOf(
        PowerMode("jarvis", "JARVIS", "THUNDER", Color(0xFF00E5FF), Color(0xFF087BFF)),
        PowerMode("ultron", "ULTRON", "LIGHT", Color(0xFFF4F8FF), Color(0xFFFF365D)),
        PowerMode("maya", "MAYA", "AGNI", Color(0xFFFF762E), Color(0xFFFFC247)),
        PowerMode("bijli", "BIJLI", "ELECTRICITY", Color(0xFFD5FF35), Color(0xFF00E89A))
    )
    val defaultMode = modes.firstOrNull { it.id == flavor }?.id ?: "jarvis"
    var selected by remember(flavor) { mutableStateOf(defaultMode) }
    val mode = modes.first { it.id == selected }
    val transition = rememberInfiniteTransition(label = "elemental-hud")
    val rotation by transition.animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(14000, easing = LinearEasing), RepeatMode.Restart),
        label = "elemental-rotation"
    )
    val pulse by transition.animateFloat(
        initialValue = 0.42f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Reverse),
        label = "elemental-pulse"
    )
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
            .background(Color(0xFF020914))
            .border(1.dp, mode.primary.copy(alpha = 0.72f), RoundedCornerShape(22.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("NEXUS // ELEMENTAL OS", color = mode.primary, fontSize = 16.sp,
                    fontWeight = FontWeight.Black, letterSpacing = 1.5.sp)
                Text("FOUR-CORE COMMAND INTERFACE  •  v4.0", color = Color(0xFFB5D1E5),
                    fontSize = 8.sp, letterSpacing = 1.sp)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("● CORE READY", color = Color(0xFF42F58D), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                Text("ACTIVE THEME: ${mode.title}", color = mode.primary, fontSize = 8.sp)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            modes.forEach { item ->
                val active = item.id == selected
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                        .background(item.primary.copy(alpha = if (active) 0.18f else 0.055f))
                        .border(1.dp, item.primary.copy(alpha = if (active) 0.95f else 0.35f), RoundedCornerShape(10.dp))
                        .clickable { selected = item.id }
                        .padding(vertical = 9.dp, horizontal = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(item.title, color = item.primary, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold)
                    Text(item.power, color = Color(0xFFD4E6F4), fontSize = 6.sp, maxLines = 1)
                    if (active) Text("ACTIVE", color = item.primary, fontSize = 6.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(0.9f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text("SYSTEM DIAGNOSTICS", color = mode.primary, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                Text("APP IDENTITY", color = Color(0xFF829EB4), fontSize = 7.sp)
                Text(flavor.uppercase(Locale.ROOT), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text("TEAM CHANNEL", color = Color(0xFF829EB4), fontSize = 7.sp)
                Text(if (activeSpeaker == null) "IDLE" else "ACTIVE", color = if (activeSpeaker == null) Color(0xFF9CB3C5) else Color(0xFF42F58D), fontSize = 9.sp)
            }
            Box(Modifier.weight(1.4f).height(190.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val radius = minOf(size.width * 0.38f, size.height * 0.38f)
                    drawCircle(mode.primary.copy(alpha = 0.07f + pulse * 0.06f), radius * 1.45f, center)
                    drawCircle(mode.primary.copy(alpha = 0.82f), radius * 1.12f, center, style = Stroke(2.dp.toPx()))
                    drawCircle(mode.secondary.copy(alpha = 0.82f), radius * 0.91f, center, style = Stroke(3.dp.toPx()))
                    drawCircle(mode.primary.copy(alpha = 0.55f), radius * 0.70f, center, style = Stroke(1.dp.toPx()))
                    drawCircle(mode.secondary.copy(alpha = 0.32f), radius * 0.48f, center, style = Stroke(1.dp.toPx()))
                    for (i in 0 until 36) {
                        val angle = Math.toRadians(i * 10.0 + rotation)
                        val inner = radius * 1.18f
                        val outer = radius * if (i % 3 == 0) 1.36f else 1.27f
                        val a = Offset(center.x + kotlin.math.cos(angle).toFloat() * inner, center.y + kotlin.math.sin(angle).toFloat() * inner)
                        val b = Offset(center.x + kotlin.math.cos(angle).toFloat() * outer, center.y + kotlin.math.sin(angle).toFloat() * outer)
                        drawLine(if (i % 3 == 0) mode.secondary else mode.primary.copy(alpha = 0.55f), a, b, 2.dp.toPx())
                    }
                    for (i in 0..5) {
                        val y = size.height * (0.12f + i * 0.15f)
                        drawLine(mode.primary.copy(alpha = 0.12f), Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
                    }
                    drawArc(mode.primary.copy(alpha = 0.9f), rotation, 88f, false,
                        topLeft = Offset(center.x - radius * 1.28f, center.y - radius * 1.28f),
                        size = androidx.compose.ui.geometry.Size(radius * 2.56f, radius * 2.56f),
                        style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("NEXUS", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                    Text("FOUR-CORE", color = mode.primary, fontSize = 8.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    Text("REACTOR", color = Color(0xFFB8D5E8), fontSize = 7.sp)
                }
            }
            Column(Modifier.weight(0.9f), verticalArrangement = Arrangement.spacedBy(7.dp),
                horizontalAlignment = Alignment.End) {
                Text("NEURAL STREAM", color = mode.primary, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                Text("TEAM REPORT", color = Color(0xFF829EB4), fontSize = 7.sp)
                Text("${transcript.size} REAL TURNS", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Text("CURRENT SPEAKER", color = Color(0xFF829EB4), fontSize = 7.sp)
                Text(activeSpeaker ?: "NONE", color = if (activeSpeaker == null) Color(0xFF9CB3C5) else mode.secondary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            }
        }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF06182A)).padding(10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("LIVE NEURAL STREAM", color = mode.primary, fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text(if (activeSpeaker == null) "STANDBY" else "● SPEAKING", color = if (activeSpeaker == null) Color(0xFF9CB3C5) else Color(0xFF42F58D), fontSize = 8.sp)
            }
            Spacer(Modifier.height(6.dp))
            if (transcript.isEmpty()) {
                Text("Awaiting actual Team Council responses…", color = Color(0xFFB8D0E1), fontSize = 10.sp)
            } else {
                transcript.takeLast(3).forEach { (speaker, reply) ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.Top) {
                        Text(speaker, color = modes.firstOrNull { it.title == speaker }?.primary ?: mode.primary,
                            fontSize = 8.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(58.dp))
                        Text(reply, color = Color.White, fontSize = 9.sp, modifier = Modifier.weight(1f))
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text("STATUS  •  ${status.take(100)}", color = Color(0xFF8CA8BD), fontSize = 8.sp, maxLines = 2)
        }
        Text("POWER MODE SWITCHES THE HUD THEME ONLY • INSTALLED AI IDENTITY REMAINS ${flavor.uppercase(Locale.ROOT)}",
            color = Color(0xFF7895AA), fontSize = 7.sp, letterSpacing = 0.35.sp)
    }
}
