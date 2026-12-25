package com.cyberlap.btprint

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * Verifies the structured Resumo event store: persistence, newest-first ordering,
 * back-to-back neutral event deduplication, bounding, corrupt-line recovery, and clear().
 */
class SummaryEventsTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun recordsPersistsAndDeduplicatesBackToBackNeutralEvents() {
        var now = 1_000L
        val file = File(tempFolder.newFolder(), "summary_events.tsv")
        val log = SummaryEventLog(file, clock = { now })

        log.record(SummaryEventType.ALWAYS_READY_ON)
        now = 2_000L
        log.record(SummaryEventType.ALWAYS_READY_ON)
        now = 3_000L
        log.record(SummaryEventType.FIRST_CONNECT_FAILED)
        now = 4_000L
        log.record(SummaryEventType.TEST_SENT, connectSeconds = 7)
        now = 5_000L
        log.record(SummaryEventType.RECEIPT_SENT, connectSeconds = null)
        now = 6_000L
        log.record(SummaryEventType.ALWAYS_READY_ON)
        now = 7_000L
        log.record(SummaryEventType.PRINTER_NO_ANSWER)

        // Reload from disk in a new instance
        val reloaded = SummaryEventLog(file)
        val display = SummaryEventLog.forDisplayNewestFirst(reloaded.read())

        // Back-to-back ALWAYS_READY_ON at 1000 & 2000 collapsed to 2000; later ALWAYS_READY_ON at 6000 kept.
        assertEquals(6, display.size)
        assertEquals(SummaryEvent(7_000L, SummaryEventType.PRINTER_NO_ANSWER, null), display[0])
        assertEquals(SummaryEvent(6_000L, SummaryEventType.ALWAYS_READY_ON, null), display[1])
        assertEquals(SummaryEvent(5_000L, SummaryEventType.RECEIPT_SENT, null), display[2])
        assertEquals(SummaryEvent(4_000L, SummaryEventType.TEST_SENT, 7), display[3])
        assertEquals(SummaryEvent(3_000L, SummaryEventType.FIRST_CONNECT_FAILED, null), display[4])
        assertEquals(SummaryEvent(2_000L, SummaryEventType.ALWAYS_READY_ON, null), display[5])

        // Verify strict 3-column TSV format on disk (consecutive neutral events collapsed on write)
        val lines = file.readLines()
        assertEquals(6, lines.size)
        assertTrue(lines.all { it.split('\t').size == 3 })
    }

    @Test
    fun repeatedNeutralEventsDoNotEvictEarlierPrintOrErrorEvents() {
        var now = 1_000L
        val file = File(tempFolder.newFolder(), "no_evict.tsv")
        val log = SummaryEventLog(file, clock = { now++ })

        log.record(SummaryEventType.RECEIPT_SENT, connectSeconds = 2)
        log.record(SummaryEventType.PRINTER_NO_ANSWER)
        repeat(SummaryEventLog.MAX_EVENTS + 50) {
            log.record(SummaryEventType.ALWAYS_READY_ON)
        }

        val loaded = SummaryEventLog(file).read()
        assertEquals(3, loaded.size)
        assertEquals(SummaryEventType.RECEIPT_SENT, loaded[0].type)
        assertEquals(SummaryEventType.PRINTER_NO_ANSWER, loaded[1].type)
        assertEquals(SummaryEventType.ALWAYS_READY_ON, loaded[2].type)
    }

    @Test
    fun boundsHistoryToMaxEventsAndRecoversFromCorruptLines() {
        val file = File(tempFolder.newFolder(), "bounded.tsv")
        var now = 100L
        val log = SummaryEventLog(file, clock = { now++ })
        repeat(SummaryEventLog.MAX_EVENTS + 25) {
            log.record(SummaryEventType.TEST_SENT, connectSeconds = 2)
        }
        assertEquals(SummaryEventLog.MAX_EVENTS, log.read().size)

        // Inject corrupt lines and verify valid lines still load cleanly
        file.appendText("not-a-timestamp\tBAD_ENUM\txyz\n\n999999\tRECEIPT_SENT\t3\n")
        val recovered = SummaryEventLog(file).read()
        assertEquals(SummaryEventLog.MAX_EVENTS, recovered.size)
        assertEquals(SummaryEvent(999_999L, SummaryEventType.RECEIPT_SENT, 3), recovered.last())

        log.clear()
        assertTrue(log.events.value.isEmpty())
        assertFalse(file.exists())
    }

    @Test
    fun durationToSecondsRoundsWithMinimumOneSecond() {
        assertEquals(1, SummaryEventLog.durationToSeconds(0L))
        assertEquals(1, SummaryEventLog.durationToSeconds(400L))
        assertEquals(7, SummaryEventLog.durationToSeconds(7_022L))
    }
}
