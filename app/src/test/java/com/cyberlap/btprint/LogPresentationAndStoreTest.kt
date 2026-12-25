package com.cyberlap.btprint

import android.content.Context
import android.content.res.Configuration
import com.cyberlap.btprint.ui.log.FullLogEntry
import com.cyberlap.btprint.ui.log.LogPresentation
import com.cyberlap.btprint.ui.log.LogUiState
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LogPresentationAndStoreTest {

    private lateinit var ctx: Context

    @Before
    fun setUp() {
        ctx = RuntimeEnvironment.getApplication()
        SummaryEvents.resetForTest()
        SettingsStore.resetForTest()
        AppLog.clear(ctx)
        SummaryEvents.clear(ctx)
    }

    @After
    fun tearDown() {
        AppLog.clear(ctx)
        SummaryEvents.clear(ctx)
        SummaryEvents.resetForTest()
        SettingsStore.resetForTest()
    }

    @Test
    fun summaryGroupsByDayNewestFirstAndFlagsToday() {
        val tz = TimeZone.getTimeZone("America/Sao_Paulo")
        val now = epoch(2026, Calendar.DECEMBER, 25, 17, 0, 0, tz)
        val eventsNewestFirst = listOf(
            SummaryEvent(epoch(2026, Calendar.DECEMBER, 25, 16, 38, 36, tz), SummaryEventType.ALWAYS_READY_ON),
            SummaryEvent(epoch(2026, Calendar.DECEMBER, 25, 16, 38, 29, tz), SummaryEventType.RECEIPT_SENT, null),
            SummaryEvent(epoch(2026, Calendar.DECEMBER, 24, 21, 15, 0, tz), SummaryEventType.TEST_SENT, 7),
        )

        val groups = LogPresentation.groupSummaryByDay(
            eventsNewestFirst = eventsNewestFirst,
            nowMs = now,
            datePattern = "dd/MM/yyyy",
            locale = Locale.forLanguageTag("pt-BR"),
            timeZone = tz,
        )

        assertEquals(2, groups.size)
        assertTrue(groups[0].isToday)
        assertEquals("25/12/2026", groups[0].formattedDate)
        assertEquals(2, groups[0].events.size)
        assertEquals(SummaryEventType.ALWAYS_READY_ON, groups[0].events[0].type)
        assertEquals(SummaryEventType.RECEIPT_SENT, groups[0].events[1].type)

        assertFalse(groups[1].isToday)
        assertEquals("24/12/2026", groups[1].formattedDate)
        assertEquals(1, groups[1].events.size)
        assertEquals("21:15:00", LogPresentation.formatEventTime(groups[1].events[0].timestampMs, tz))
    }

    @Test
    fun groupSummaryByDayMergesNonMonotonicTimestampsWithoutDuplicateKeys() {
        val tz = TimeZone.getTimeZone("America/Sao_Paulo")
        val now = epoch(2026, Calendar.DECEMBER, 25, 19, 0, 0, tz)
        val eventsNonMonotonic = listOf(
            SummaryEvent(epoch(2026, Calendar.DECEMBER, 25, 18, 0, 0, tz), SummaryEventType.RECEIPT_SENT, null),
            SummaryEvent(epoch(2026, Calendar.DECEMBER, 24, 23, 55, 0, tz), SummaryEventType.FIRST_CONNECT_FAILED),
            SummaryEvent(epoch(2026, Calendar.DECEMBER, 25, 17, 0, 0, tz), SummaryEventType.TEST_SENT, 4),
        )

        val groups = LogPresentation.groupSummaryByDay(
            eventsNewestFirst = eventsNonMonotonic,
            nowMs = now,
            datePattern = "dd/MM/yyyy",
            locale = Locale.forLanguageTag("pt-BR"),
            timeZone = tz,
        )

        assertEquals(2, groups.size)
        assertEquals(groups.size, groups.map { it.dateKey }.distinct().size)
        assertEquals("2026-12-25", groups[0].dateKey)
        assertEquals(2, groups[0].events.size)
        assertEquals(SummaryEventType.RECEIPT_SENT, groups[0].events[0].type)
        assertEquals(SummaryEventType.TEST_SENT, groups[0].events[1].type)
        assertEquals("2026-12-24", groups[1].dateKey)
        assertEquals(1, groups[1].events.size)
        assertEquals(SummaryEventType.FIRST_CONNECT_FAILED, groups[1].events[0].type)
    }

    @Test
    fun fullLogParsesOldestFirstWithErrorHighlightAndStackTraceContinuations() {
        val raw = """
            12-25 16:37:33.679 [18470] I/Runner: always-ready mode on (pid=18470)
            12-25 16:38:08.512 [18470] E/BT: socket method #1 failed: timeout
            java.io.IOException: read failed
                at com.cyberlap.btprint.bt.BtPrinter.connect(BtPrinter.kt:120)
            12-25 16:38:10.357 [18470] I/BT: socket method #2 ok
        """.trimIndent()

        val entries = LogPresentation.parseFullLog(raw)
        assertEquals(3, entries.size)

        // Oldest first
        assertEquals("16:37:33.679 I/Runner", entries[0].header)
        assertEquals("always-ready mode on (pid=18470)", entries[0].message)
        assertFalse(entries[0].isError)

        // Error entry gets danger flag and absorbs stack trace lines
        assertEquals("16:38:08.512 E/BT", entries[1].header)
        assertTrue(entries[1].isError)
        assertTrue(entries[1].message.contains("socket method #1 failed: timeout"))
        assertTrue(entries[1].message.contains("java.io.IOException: read failed"))

        // Latest entry last
        assertEquals("16:38:10.357 I/BT", entries[2].header)
        assertEquals("socket method #2 ok", entries[2].message)
        assertFalse(entries[2].isError)
    }

    @Test
    fun emptyStateDisablesShareAndClear() {
        val empty = LogUiState()
        assertTrue(empty.isEmpty)
        assertFalse(empty.canShare)
        assertFalse(empty.canClear)

        val summaryOnly = LogUiState(
            summaryEventsNewestFirst = listOf(SummaryEvent(1000L, SummaryEventType.ALWAYS_READY_ON)),
            fullLogEntriesOldestFirst = emptyList(),
            hasShareableLogFile = false,
        )
        assertFalse(summaryOnly.isEmpty)
        assertFalse(summaryOnly.canShare)
        assertTrue(summaryOnly.canClear)

        val withLog = LogUiState(
            summaryEventsNewestFirst = emptyList(),
            fullLogEntriesOldestFirst = listOf(FullLogEntry("16:37:33.679 I/Runner", "ready", false)),
            hasShareableLogFile = true,
        )
        assertFalse(withLog.isEmpty)
        assertTrue(withLog.canShare)
        assertTrue(withLog.canClear)
    }

    @Test
    fun clearWipesBothAppLogAndSummaryEvents() {
        AppLog.init(ctx)
        AppLog.i("Runner", "always-ready mode on")
        val rotated = File(AppLog.file(ctx).parentFile, "iorder-print.log.1")
        rotated.writeText("12-24 10:00:00.000 [100] I/Main: older line\n")
        SummaryEvents.record(ctx, SummaryEventType.ALWAYS_READY_ON)
        SummaryEvents.recordSendSuccess(ctx, isTest = true, reusedConnection = false, connectDurationMs = 7000L)

        assertTrue(AppLog.read(ctx).isNotBlank())
        assertTrue(AppLog.file(ctx).exists())
        assertTrue(rotated.exists())
        assertEquals(2, SummaryEvents.readNewestFirst(ctx).size)

        AppLog.clear(ctx)
        SummaryEvents.clear(ctx)

        assertEquals("", AppLog.read(ctx))
        assertFalse(AppLog.file(ctx).exists())
        assertFalse(rotated.exists())
        assertTrue(SummaryEvents.readNewestFirst(ctx).isEmpty())
    }

    @Test
    fun sharedLogFilePreservesExactOriginalLinesWithDateAndPidAndExcludesCustomPrinterNames() {
        val prefs = Prefs(ctx)
        prefs.setCustomName("00:11:22:33:44:55", "Balcao Privado")

        AppLog.init(ctx)
        AppLog.i("Main", "opened; printer=00:11:22:33:44:55")
        AppLog.e("BT", "socket method #1 failed")

        val sharedFile = AppLog.file(ctx)
        assertTrue(sharedFile.exists())
        val exactContent = sharedFile.readText()
        val lines = exactContent.trim().lines()
        assertEquals(2, lines.size)

        // Full original lines keep MM-dd HH:mm:ss.SSS [pid] LEVEL/Tag: message
        val linePattern = Regex("""^\d{2}-\d{2} \d{2}:\d{2}:\d{2}\.\d{3} \[\d+] [IE]/\w+: .+$""")
        assertTrue("Line 0 format: ${lines[0]}", linePattern.matches(lines[0]))
        assertTrue("Line 1 format: ${lines[1]}", linePattern.matches(lines[1]))

        // Parsing for Completo display never mutates the shared file
        val parsed = LogPresentation.parseFullLog(AppLog.read(ctx))
        assertEquals(2, parsed.size)
        assertEquals(exactContent, sharedFile.readText())

        // Custom printer names never appear in shared log file or SummaryEvents
        assertFalse(exactContent.contains("Balcao Privado"))
    }

    @Test
    fun summaryStringsNeverSayImpressoInPtOrEn() {
        val ids = listOf(
            R.string.ds_event_always_ready_title,
            R.string.ds_event_always_ready_text,
            R.string.ds_event_test_sent_title,
            R.string.ds_event_receipt_sent_title,
            R.string.ds_event_connected_seconds,
            R.string.ds_event_reused_connection,
            R.string.ds_event_fallback_title,
            R.string.ds_event_fallback_text,
            R.string.ds_event_failed_title,
            R.string.ds_event_failed_text,
        )
        val forbidden = Regex("""\b(impresso|printed)\b""")
        for (tag in listOf("pt-BR", "en")) {
            val cfg = Configuration(ctx.resources.configuration).apply {
                setLocale(Locale.forLanguageTag(tag))
            }
            val localized = ctx.createConfigurationContext(cfg)
            for (id in ids) {
                val text = localized.getString(id, "7").lowercase(Locale.ROOT)
                assertFalse("String $id in $tag must not claim printed/impresso: $text", forbidden.containsMatchIn(text))
            }
        }
    }

    private fun epoch(year: Int, month: Int, day: Int, hour: Int, min: Int, sec: Int, tz: TimeZone): Long =
        Calendar.getInstance(tz).apply {
            set(year, month, day, hour, min, sec)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
}
