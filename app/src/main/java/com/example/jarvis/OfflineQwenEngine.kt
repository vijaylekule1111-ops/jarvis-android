package com.example.jarvis

import android.content.Context
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/**
 * Owns LiteRT-LM on one background thread. The model is downloaded into app-private
 * storage and is deliberately not packaged inside the APK.
 */
class OfflineQwenEngine(private val context: Context) {
    private val executor = Executors.newSingleThreadExecutor()
    private var engine: Engine? = null
    private var conversation: Conversation? = null

    companion object {
        const val MODEL_BYTES = 1_597_931_520L
        const val MODEL_FILE = "Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.litertlm"
        const val MODEL_URL = "https://huggingface.co/litert-community/Qwen2.5-1.5B-Instruct/resolve/main/Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.litertlm?download=true"
    }

    fun isModelDownloaded(): Boolean = File(context.filesDir, MODEL_FILE).let {
        it.exists() && it.length() == MODEL_BYTES
    }

    fun downloadAndLoad(
        onProgress: (Long, Long) -> Unit,
        onStatus: (String) -> Unit,
        onReady: (Result<Unit>) -> Unit
    ) {
        executor.execute {
            try {
                val model = File(context.filesDir, MODEL_FILE)
                if (!model.exists() || model.length() != MODEL_BYTES) {
                    val partial = File(context.filesDir, "$MODEL_FILE.part")
                    onStatus("Downloading Qwen model…")
                    var connection: HttpURLConnection? = null
                    try {
                        connection = (URL(MODEL_URL).openConnection() as HttpURLConnection).apply {
                            instanceFollowRedirects = true
                            connectTimeout = 30000
                            readTimeout = 120000
                            setRequestProperty("User-Agent", "JARVIS-Android")
                        }
                        connection.connect()
                        val responseCode = connection.responseCode
                        if (responseCode !in 200..299) {
                            throw IllegalStateException("Model download failed: HTTP $responseCode")
                        }
                        val expected = connection.contentLengthLong.takeIf { it > 0 } ?: MODEL_BYTES
                        connection.inputStream.use { input ->
                            partial.outputStream().buffered().use { output ->
                                val buffer = ByteArray(1024 * 1024)
                                var total = 0L
                                var lastReport = 0L
                                while (true) {
                                    val count = input.read(buffer)
                                    if (count < 0) break
                                    output.write(buffer, 0, count)
                                    total += count
                                    if (total - lastReport >= 8L * 1024 * 1024) {
                                        onProgress(total, expected)
                                        lastReport = total
                                    }
                                }
                                output.flush()
                                onProgress(total, expected)
                            }
                        }
                        if (partial.length() != MODEL_BYTES) {
                            throw IllegalStateException("Downloaded model size mismatch: ${partial.length()} bytes")
                        }
                        if (model.exists()) model.delete()
                        if (!partial.renameTo(model)) {
                            partial.copyTo(model, overwrite = true)
                            partial.delete()
                        }
                    } finally {
                        connection?.disconnect()
                    }
                }
                onStatus("Loading Qwen on this device…")
                val candidate = Engine(
                    EngineConfig(
                        modelPath = model.absolutePath,
                        backend = Backend.CPU(),
                        cacheDir = context.cacheDir.absolutePath
                    )
                )
                try {
                    candidate.initialize()
                    engine = candidate
                    conversation = candidate.createConversation(
                        ConversationConfig(
                            systemInstruction = Contents.of(
                                "You are JARVIS, the coordinator for the user's Android assistant project. Always reply in natural, clear Marathi regardless of whether the user writes in English, Hindi, Marathi, or mixed language. Use concise numbered points. Do not use Markdown bold, italics, headings, decorative separators, asterisks, or hash marks. IMPORTANT PROJECT FACTS: The project has four separate installed Android APK apps: JARVIS (com.example.jarvis), ULTRON (com.example.ultron), MAYA (com.example.maya), and BIJLI (com.example.bijli). These are real distinct apps in this project, not fictional characters and not merely modes of one assistant. The app project implements Android intent-based inter-app command and reply routing. JARVIS coordinates; ULTRON specializes in cybersecurity, technical architecture and risk; MAYA specializes in strategy, planning and balanced analysis; BIJLI specializes in execution, implementation and testing. Team Council contributions are generated sequentially by JARVIS using these assistant personas and shown in a written transcript; do not falsely claim every Council turn is generated by a separately launched APK. Never deny that the four apps exist. Do not mention Marvel unless explicitly asked."
                            )
                        )
                    )
                } catch (error: Exception) {
                    throw error
                }
                onReady(Result.success(Unit))
            } catch (error: Exception) {
                onReady(Result.failure(error))
            }
        }
    }

    fun send(message: String, callback: (Result<String>) -> Unit) {
        executor.execute {
            try {
                val active = conversation ?: throw IllegalStateException("Offline Qwen is not loaded yet.")
                val reply = active.sendMessage(message).toString().trim()
                if (reply.isBlank()) throw IllegalStateException("Qwen returned an empty response.")
                callback(Result.success(reply))
            } catch (error: Exception) {
                callback(Result.failure(error))
            }
        }
    }

    fun close() {
        executor.execute {
            try { conversation?.close() } catch (_: Exception) { }
            conversation = null
            try { engine?.close() } catch (_: Exception) { }
            engine = null
            executor.shutdown()
        }
    }
}
