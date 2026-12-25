package com.cyberlap.btprint.ui.log

import com.cyberlap.btprint.SummaryEvent
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Selected tab on the Registro screen. Resumo is always the default. */
enum class LogViewMode {
    Summary,
    Full,
}

/** One calendar-day group of Resumo events (newest day first, newest event first within each day). */
data class SummaryDayGroup(
    val dateKey: String,
    val formattedDate: String,
    val isToday: Boolean,
    val events: List<SummaryEvent>,
)

/**
 * One technical log entry rendered in the "Completo" tab (oldest first).
 * Parsed purely for display formatting; the shared file is always the untouched original log file.
 */
data class FullLogEntry(
    val header: String,
    val message: String,
    val isError: Boolean,
)

/** Pure formatting and parsing helpers for the Registro screen. */
object LogPresentation {

    // Matches AppLog's line format: "MM-dd HH:mm:ss.SSS [pid] I/Tag: message"
    private val LOG_LINE_REGEX = Regex(
        """^\d{2}-\d{2}\s+(\d{2}:\d{2}:\d{2}\.\d{3})\s+\[\d+]\s+([A-Z])/([^:]+):\s*(.*)$""",
    )

    /**
     * Groups [eventsNewestFirst] by local calendar day, preserving newest-first order.
     */
    fun groupSummaryByDay(
        eventsNewestFirst: List<SummaryEvent>,
        nowMs: Long = System.currentTimeMillis(),
        datePattern: String = "dd/MM/yyyy",
        locale: Locale = Locale.getDefault(),
        timeZone: TimeZone = TimeZone.getDefault(),
    ): List<SummaryDayGroup> {
        if (eventsNewestFirst.isEmpty()) return emptyList()

        val keyFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { this.timeZone = timeZone }
        val displayFmt = SimpleDateFormat(datePattern, locale).apply { this.timeZone = timeZone }
        val todayKey = dayKey(nowMs, timeZone, keyFmt)

        val groups = ArrayList<SummaryDayGroup>()
        var currentKey: String? = null
        var currentDisplay = ""
        var currentList = ArrayList<SummaryEvent>()

        for (event in eventsNewestFirst) {
            val k = dayKey(event.timestampMs, timeZone, keyFmt)
            if (k != currentKey) {
                if (currentKey != null) {
                    groups += SummaryDayGroup(
                        dateKey = currentKey,
                        formattedDate = currentDisplay,
                        isToday = currentKey == todayKey,
                        events = currentList,
                    )
                }
                currentKey = k
                currentDisplay = displayFmt.format(Date(event.timestampMs))
                currentList = ArrayList()
            }
            currentList += event
        }
        if (currentKey != null) {
            groups += SummaryDayGroup(
                dateKey = currentKey,
                formattedDate = currentDisplay,
                isToday = currentKey == todayKey,
                events = currentList,
            )
        }
        return groups
    }

    /** Formats a summary event's local time as HH:mm:ss. */
    fun formatEventTime(
        timestampMs: Long,
        timeZone: TimeZone = TimeZone.getDefault(),
    ): String {
        val fmt = SimpleDateFormat("HH:mm:ss", Locale.US).apply { this.timeZone = timeZone }
        return fmt.format(Date(timestampMs))
    }

    /**
     * Parses raw `AppLog.read()` text into display entries in **oldest-first** order.
     * Continuation lines (such as exception stack traces) attach to the preceding entry.
     * Never used for Resumo; never modifies the underlying log file.
     */
    fun parseFullLog(rawText: String): List<FullLogEntry> {
        if (rawText.isBlank()) return emptyList()
        val result = ArrayList<FullLogEntry>()
        for (rawLine in rawText.lineSequence()) {
            if (rawLine.isBlank()) continue
            val match = LOG_LINE_REGEX.matchEntire(rawLine)
            if (match != null) {
                val time = match.groupValues[1]
                val level = match.groupValues[2]
                val tag = match.groupValues[3]
                val msg = match.groupValues[4]
                result += FullLogEntry(
                    header = "$time $level/$tag",
                    message = msg,
                    isError = level == "E",
                )
            } else if (result.isNotEmpty()) {
                val prev = result[result.lastIndex]
                val combined = if (prev.message.isEmpty()) rawLine else "${prev.message}\n$rawLine"
                result[result.lastIndex] = prev.copy(message = combined)
            } else {
                result += FullLogEntry(
                    header = "",
                    message = rawLine,
                    isError = false,
                )
            }
        }
        return result
    }

    private fun dayKey(tsMs: Long, timeZone: TimeZone, fmt: SimpleDateFormat): String {
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = tsMs }
        return fmt.format(cal.time)
    }
}
