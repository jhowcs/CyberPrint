package com.cyberlap.btprint

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import kotlin.math.roundToInt

/**
 * Fixed set of user-facing Resumo events.
 * Intentionally carries no free-form text, receipt bytes, MAC addresses, or customer data.
 */
enum class SummaryEventType(val isNeutral: Boolean = false) {
    ALWAYS_READY_ON(isNeutral = true),
    TEST_SENT,
    RECEIPT_SENT,
    FIRST_CONNECT_FAILED,
    PRINTER_NO_ANSWER,
}

/**
 * One structured event for the Resumo tab in Registro.
 * [connectSeconds] is null when an already-open Bluetooth connection was reused (or not applicable).
 */
data class SummaryEvent(
    val timestampMs: Long,
    val type: SummaryEventType,
    val connectSeconds: Int? = null,
)

/**
 * File-backed store for structured [SummaryEvent]s.
 *
 * Security & privacy invariants:
 * - Stored in app-private `files/summary_events.tsv` (outside `files/logs/`, so never exposed
 *   by FileProvider, and excluded from cloud backup / device transfer by `data_extraction_rules.xml`).
 * - Fixed 3-column TSV schema (`epochMs\tEventType\tconnectSeconds`): no free-form strings can
 *   be persisted, preventing accidental logging of receipt contents, customer data, or addresses.
 * - Bounded to [MAX_EVENTS] entries and resilient to truncated/corrupt lines.
 */
internal class SummaryEventLog(
    private val file: File,
    private val clock: () -> Long = { System.currentTimeMillis() },
) {
    private val lock = Any()
    private val _events = MutableStateFlow<List<SummaryEvent>>(emptyList())
    val events: StateFlow<List<SummaryEvent>> = _events.asStateFlow()

    init {
        synchronized(lock) {
            _events.value = readFromDisk()
        }
    }

    fun record(type: SummaryEventType, connectSeconds: Int? = null) {
        val safeSeconds = connectSeconds?.coerceIn(0, MAX_CONNECT_SECONDS)
        val entry = SummaryEvent(
            timestampMs = clock(),
            type = type,
            connectSeconds = safeSeconds,
        )
        synchronized(lock) {
            val current = _events.value
            val next = if (type.isNeutral && current.lastOrNull()?.type == type) {
                current.dropLast(1) + entry
            } else {
                current + entry
            }
            val updated = next.takeLast(MAX_EVENTS)
            _events.value = updated
            writeToDisk(updated)
        }
    }

    fun read(): List<SummaryEvent> = synchronized(lock) {
        val loaded = readFromDisk()
        _events.value = loaded
        loaded
    }

    fun clear() {
        synchronized(lock) {
            _events.value = emptyList()
            try { file.delete() } catch (_: Exception) {}
        }
    }

    private fun readFromDisk(): List<SummaryEvent> {
        if (!file.exists()) return emptyList()
        return try {
            file.readLines()
                .mapNotNull(::parseLine)
                .takeLast(MAX_EVENTS)
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun writeToDisk(list: List<SummaryEvent>) {
        try {
            file.parentFile?.mkdirs()
            val content = buildString {
                for (e in list) {
                    append(e.timestampMs)
                    append('\t')
                    append(e.type.name)
                    append('\t')
                    if (e.connectSeconds != null) append(e.connectSeconds)
                    append('\n')
                }
            }
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(content)
            if (!tmp.renameTo(file)) {
                file.writeText(content)
                tmp.delete()
            }
        } catch (_: Exception) {
            // Never crash the printing path if disk storage is full or unavailable.
        }
    }

    companion object {
        const val MAX_EVENTS = 200
        private const val MAX_CONNECT_SECONDS = 300

        internal fun parseLine(line: String): SummaryEvent? {
            if (line.isBlank()) return null
            val parts = line.split('\t')
            if (parts.size < 2) return null
            val ts = parts[0].toLongOrNull() ?: return null
            val type = try {
                SummaryEventType.valueOf(parts[1])
            } catch (_: IllegalArgumentException) {
                return null
            }
            val seconds = parts.getOrNull(2)?.takeIf { it.isNotBlank() }?.toIntOrNull()
                ?.coerceIn(0, MAX_CONNECT_SECONDS)
            return SummaryEvent(timestampMs = ts, type = type, connectSeconds = seconds)
        }

        /**
         * Returns events newest-first, collapsing consecutive identical neutral events
         * (e.g. repeated ALWAYS_READY_ON) into a single entry keeping the latest timestamp.
         */
        fun forDisplayNewestFirst(chronological: List<SummaryEvent>): List<SummaryEvent> {
            if (chronological.isEmpty()) return emptyList()
            val collapsed = ArrayList<SummaryEvent>(chronological.size)
            for (event in chronological) {
                val last = collapsed.lastOrNull()
                if (last != null && event.type.isNeutral && last.type == event.type) {
                    collapsed[collapsed.lastIndex] = event
                } else {
                    collapsed += event
                }
            }
            collapsed.reverse()
            return collapsed
        }

        /** Converts connect duration in ms to whole display seconds (minimum 1s when newly connected). */
        fun durationToSeconds(connectDurationMs: Long): Int =
            (connectDurationMs.coerceAtLeast(0L) / 1000.0).roundToInt().coerceAtLeast(1)
    }
}

/** Process-wide singleton facade for recording and observing Resumo events. */
object SummaryEvents {
    private const val FILE_NAME = "summary_events.tsv"

    @Volatile
    private var log: SummaryEventLog? = null

    private fun store(ctx: Context): SummaryEventLog {
        val existing = log
        if (existing != null) return existing
        return synchronized(this) {
            log ?: SummaryEventLog(File(ctx.applicationContext.filesDir, FILE_NAME)).also { log = it }
        }
    }

    fun events(ctx: Context): StateFlow<List<SummaryEvent>> = store(ctx).events

    fun record(ctx: Context, type: SummaryEventType, connectSeconds: Int? = null) {
        store(ctx).record(type, connectSeconds)
    }

    fun recordSendSuccess(ctx: Context, isTest: Boolean, reusedConnection: Boolean, connectDurationMs: Long) {
        val type = if (isTest) SummaryEventType.TEST_SENT else SummaryEventType.RECEIPT_SENT
        val seconds = if (reusedConnection) null else SummaryEventLog.durationToSeconds(connectDurationMs)
        record(ctx, type, seconds)
    }

    fun readNewestFirst(ctx: Context): List<SummaryEvent> =
        SummaryEventLog.forDisplayNewestFirst(store(ctx).read())

    fun clear(ctx: Context) {
        store(ctx).clear()
    }

    internal fun resetForTest() {
        synchronized(this) {
            log = null
        }
    }
}
