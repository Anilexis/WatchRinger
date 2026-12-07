package com.watchringer.core

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

enum class LogCategory {
    SENSOR,
    PROTOCOL,
    HFP,
    AUDIO,
    CONTROLLER,
    SYSTEM
}

data class DiagnosticEntry(
    val id: Long,
    val timestampMs: Long,
    val category: LogCategory,
    val event: String,
    val reason: String,
    val freshnessMs: Long? = null,
    val apiResult: String? = null
)

/**
 * Privacy-safe bounded ring buffer for local diagnostics and preview-before-export.
 * Stores only timestamps, categories, event classes, transition reasons, freshness, and API results.
 * Strips accidental MAC addresses and phone-like digit sequences.
 */
class DiagnosticLogBuffer(private val maxEntries: Int = 300) {
    private val entries = ArrayDeque<DiagnosticEntry>(maxEntries)
    private var nextId: Long = 1L

    @Synchronized
    fun record(
        timestampMs: Long,
        category: LogCategory,
        event: String,
        reason: String,
        freshnessMs: Long? = null,
        apiResult: String? = null
    ): DiagnosticEntry {
        val entry = DiagnosticEntry(
            id = nextId++,
            timestampMs = timestampMs,
            category = category,
            event = sanitize(event),
            reason = sanitize(reason),
            freshnessMs = freshnessMs,
            apiResult = apiResult?.let(::sanitize)
        )
        if (entries.size >= maxEntries) {
            entries.removeFirst()
        }
        entries.addLast(entry)
        return entry
    }

    @Synchronized
    fun snapshot(): List<DiagnosticEntry> = entries.toList().asReversed()

    @Synchronized
    fun clear() {
        entries.clear()
    }

    @Synchronized
    fun formatForExport(): String {
        val formatter = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val sb = StringBuilder()
        sb.appendLine("# WatchRinger Diagnostic Log (Sanitized)")
        sb.appendLine("# Contains only timestamps, event classes, reasons, freshness (ms), and API results.")
        sb.appendLine("# No phone numbers, owner names, MAC addresses, serials, or notification content.")
        sb.appendLine()
        for (entry in entries) {
            val ts = formatter.format(Date(entry.timestampMs))
            sb.append(ts)
            sb.append(" [").append(entry.category.name).append("] ")
            sb.append(entry.event)
            if (entry.reason.isNotBlank()) {
                sb.append(" | reason=").append(entry.reason)
            }
            if (entry.freshnessMs != null) {
                sb.append(" | freshnessMs=").append(entry.freshnessMs)
            }
            if (!entry.apiResult.isNullOrBlank()) {
                sb.append(" | api=").append(entry.apiResult)
            }
            sb.appendLine()
        }
        return sb.toString()
    }

    companion object {
        private val MAC_REGEX = Regex("(?i)\\b([0-9a-f]{2}:){5}[0-9a-f]{2}\\b")
        private val LONG_DIGITS_REGEX = Regex("\\+?\\b\\d{7,15}\\b")

        fun sanitize(raw: String): String = raw
            .replace('\n', ' ')
            .replace('\r', ' ')
            .replace(MAC_REGEX, "[REDACTED_MAC]")
            .replace(LONG_DIGITS_REGEX, "[REDACTED_NUM]")
            .trim()
    }
}
