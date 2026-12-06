package com.example.jarvis.security

import android.content.Context
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.nio.charset.StandardCharsets

/**
 * App-private, append-only context ledger for JARVIS.
 *
 * Each record is HMAC-SHA256 authenticated and chained to the previous
 * record. Critical ledger keys must be hardware-backed by Android Keystore.
 * This is local integrity protection, not remote attestation or protection
 * against a fully compromised Android OS.
 */
class SharedContextLedger(context: Context) {
    data class VerificationResult(
        val valid: Boolean,
        val entries: Int,
        val hardwareBacked: Boolean,
        val message: String
    )

    data class LedgerEntry(
        val sequence: Int,
        val timestamp: Long,
        val eventType: String,
        val actor: String,
        val payload: String
    )

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val macManager = KeystoreMacManager()

    @Synchronized
    fun append(eventType: String, actor: String, payload: String): VerificationResult {
        require(eventType.isNotBlank() && eventType.length <= 80) { "Invalid event type." }
        require(actor.isNotBlank() && actor.length <= 40) { "Invalid actor." }
        require(payload.length <= MAX_PAYLOAD_CHARS) { "Ledger payload exceeds the size limit." }

        ensureHardwareKey()
        val existing = readEntries()
        val verification = verifyEntries(existing)
        if (!verification.valid) {
            throw SecurityException("Context ledger integrity check failed: ${verification.message}")
        }

        val previousMac = if (existing.length() == 0) GENESIS else existing
            .getJSONObject(existing.length() - 1).getString("mac")
        val unsigned = JSONObject()
            .put("sequence", existing.length() + 1)
            .put("timestamp", System.currentTimeMillis())
            .put("eventType", eventType)
            .put("actor", actor)
            .put("payload", payload)
            .put("previousMac", previousMac)
        val mac = macManager.computeMac(KEY_ALIAS, unsigned.toString().toByteArray(StandardCharsets.UTF_8))
        val record = JSONObject(unsigned.toString())
            .put("mac", Base64.encodeToString(mac, Base64.NO_WRAP))
        existing.put(record)

        val serialized = existing.toString()
        require(serialized.toByteArray(StandardCharsets.UTF_8).size <= MAX_LEDGER_BYTES) {
            "Context ledger reached its 1 MiB storage limit."
        }
        check(prefs.edit().putString(KEY_ENTRIES, serialized).commit()) {
            "Could not persist the context ledger."
        }
        return VerificationResult(true, existing.length(), true, "Ledger entry stored and authenticated.")
    }

    @Synchronized
    fun verify(): VerificationResult {
        ensureHardwareKey()
        return verifyEntries(readEntries())
    }

    /** Returns the newest authenticated records, newest first. */
    @Synchronized
    fun getLastEntries(limit: Int = 10): List<LedgerEntry> {
        require(limit in 1..100) { "Entry limit must be between 1 and 100." }
        ensureHardwareKey()
        val entries = readEntries()
        val verification = verifyEntries(entries)
        check(verification.valid) {
            "Context ledger integrity check failed: ${verification.message}"
        }
        val start = (entries.length() - limit).coerceAtLeast(0)
        return (entries.length() - 1 downTo start).map { index ->
            val record = entries.getJSONObject(index)
            LedgerEntry(
                sequence = record.getInt("sequence"),
                timestamp = record.getLong("timestamp"),
                eventType = record.getString("eventType"),
                actor = record.getString("actor"),
                payload = record.getString("payload")
            )
        }
    }

    private fun ensureHardwareKey() {
        if (prefs.getBoolean(KEY_INITIALIZED, false)) {
            // Prove the stored key remains accessible; never silently replace it.
            macManager.computeMac(KEY_ALIAS, KEY_PROBE)
            return
        }
        val status = macManager.createKey(KEY_ALIAS, critical = true)
        check(status.hardwareBacked) { "Hardware-backed Android Keystore is required." }
        check(prefs.edit().putBoolean(KEY_INITIALIZED, true).commit()) {
            "Could not persist the ledger initialization marker."
        }
    }

    private fun readEntries(): JSONArray {
        val raw = prefs.getString(KEY_ENTRIES, null) ?: return JSONArray()
        return try {
            JSONArray(raw)
        } catch (error: Exception) {
            throw SecurityException("Context ledger data is malformed.", error)
        }
    }

    private fun verifyEntries(entries: JSONArray): VerificationResult {
        var previousMac = GENESIS
        for (index in 0 until entries.length()) {
            val record = entries.optJSONObject(index)
                ?: return VerificationResult(false, index, true, "Record $index is not an object.")
            val unsigned = JSONObject()
                .put("sequence", record.optInt("sequence"))
                .put("timestamp", record.optLong("timestamp"))
                .put("eventType", record.optString("eventType"))
                .put("actor", record.optString("actor"))
                .put("payload", record.optString("payload"))
                .put("previousMac", record.optString("previousMac"))
            if (unsigned.optString("previousMac") != previousMac) {
                return VerificationResult(false, index, true, "Record $index has a broken chain.")
            }
            val expected = try {
                Base64.decode(record.getString("mac"), Base64.DEFAULT)
            } catch (_: Exception) {
                return VerificationResult(false, index, true, "Record $index has an invalid MAC encoding.")
            }
            val validMac = macManager.verifyMac(
                KEY_ALIAS,
                unsigned.toString().toByteArray(StandardCharsets.UTF_8),
                expected
            )
            if (!validMac) return VerificationResult(false, index, true, "Record $index failed MAC verification.")
            previousMac = record.getString("mac")
        }
        return VerificationResult(true, entries.length(), true, "All ledger records passed verification.")
    }

    private companion object {
        const val PREFS_NAME = "jarvis_shared_context_ledger"
        const val KEY_ALIAS = "jarvis.context.ledger.hmac.v1"
        const val KEY_INITIALIZED = "hardware_key_initialized"
        const val KEY_ENTRIES = "entries"
        const val MAX_PAYLOAD_CHARS = 4000
        const val MAX_LEDGER_BYTES = 1024 * 1024
        const val GENESIS = "JARVIS_CONTEXT_LEDGER_GENESIS_V1"
        val KEY_PROBE = "JARVIS_CONTEXT_LEDGER_KEY_PROBE_V1".toByteArray(StandardCharsets.UTF_8)
    }
}
