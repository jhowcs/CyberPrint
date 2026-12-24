package com.cyberlap.btprint.bt

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectionDrainTest {

    // ---- Pure drain calculation ----

    @Test fun normalModeDrainWindowAndCap() {
        assertEquals(600L, ConnectionDrain.drainWindowMs(0, slowMode = false))
        assertEquals(600L, ConnectionDrain.drainWindowMs(-100, slowMode = false))
        assertEquals(700L, ConnectionDrain.drainWindowMs(4_000, slowMode = false))
        assertEquals(15_000L, ConnectionDrain.drainWindowMs(1_000_000, slowMode = false))
    }

    @Test fun slowModeDrainWindowAndCap() {
        assertEquals(1_500L, ConnectionDrain.drainWindowMs(0, slowMode = true))
        assertEquals(1_900L, ConnectionDrain.drainWindowMs(4_000, slowMode = true))
        assertEquals(45_000L, ConnectionDrain.drainWindowMs(1_000_000, slowMode = true))
    }

    @Test fun remainingDrainWaitsOnlyForHealthyUndrainedLink() {
        assertEquals(400L, ConnectionDrain.remainingDrainMs(drainUntilMs = 1_700L, nowMs = 1_300L, alive = true))
        assertEquals(0L, ConnectionDrain.remainingDrainMs(drainUntilMs = 1_700L, nowMs = 1_700L, alive = true))
        assertEquals(0L, ConnectionDrain.remainingDrainMs(drainUntilMs = 1_700L, nowMs = 5_000L, alive = true))
        assertEquals(0L, ConnectionDrain.remainingDrainMs(drainUntilMs = 1_700L, nowMs = 1_300L, alive = false))
    }

    // ---- LinkPool A -> B and A -> B -> A ordering with fakes ----

    private class FakeSocket(val mac: String) {
        var healthy = true
        var closed = false
    }

    private class Harness {
        var now = 1_000L
        val sleeps = mutableListOf<Long>()
        val closed = mutableListOf<String>()
        val sockets = mutableListOf<FakeSocket>()
        val pool = LinkPool<FakeSocket>(
            clock = { now },
            sleep = { ms -> sleeps += ms; now += ms },
            isHealthy = { it.healthy && !it.closed },
            closeLink = { it.closed = true; closed += it.mac },
        )

        fun printKeepOpen(mac: String, bytes: Int, slowMode: Boolean = false): FakeSocket {
            return pool.withLock {
                pool.disarmIdle()
                val (entry, _) = pool.acquire(mac) { FakeSocket(mac).also { sockets += it } }
                pool.recordWrite(entry, bytes, slowMode)
                now += 300L // mimics the 300 ms post-write pause in BtPrinter.print(keepOpen = true)
                pool.armIdle()
                entry.link
            }
        }
    }

    @Test fun switchingFromAToBDrainsRemainingTimeBeforeClosingA() {
        val h = Harness()
        // 4,000 bytes normal mode => 700 ms drain window; 300 ms already elapsed after write => 400 ms left.
        val sockA = h.printKeepOpen("AA:01", bytes = 4_000)
        val sockB = h.printKeepOpen("BB:02", bytes = 4_000)

        assertTrue(sockA.closed)
        assertFalse(sockB.closed)
        assertEquals(listOf("AA:01"), h.closed)
        assertEquals(listOf(400L), h.sleeps)
        assertEquals("BB:02", h.pool.heldMacForTest())
    }

    @Test fun lateDisconnectAfterAToBJobDoesNotCloseB() {
        val h = Harness()
        var savedMac = "AA:01"
        h.printKeepOpen("AA:01", bytes = 4_000)

        // User picks B; job on B wins the lock before the async disconnect runs.
        savedMac = "BB:02"
        val sockB = h.printKeepOpen("BB:02", bytes = 4_000)

        // Late async disconnect from choosing B checks current saved MAC.
        h.pool.disconnectIf("manual") { mac -> savedMac != mac }

        assertFalse("B must stay open", sockB.closed)
        assertEquals(listOf("AA:01"), h.closed)
        assertEquals(listOf(400L), h.sleeps)
        assertEquals("BB:02", h.pool.heldMacForTest())
    }

    @Test fun quickAToBToASwitchNeverClosesAAndReusesItWithoutWait() {
        val h = Harness()
        var savedMac = "AA:01"
        val sockA1 = h.printKeepOpen("AA:01", bytes = 4_000)

        // Rapid A -> B -> A before either async disconnect runs.
        savedMac = "BB:02"
        val disconnectFromAB = { h.pool.disconnectIf("manual") { mac -> savedMac != mac } }
        savedMac = "AA:01"
        val disconnectFromBA = { h.pool.disconnectIf("manual") { mac -> savedMac != mac } }

        // Next job on A runs, then both queued disconnects execute.
        val sockA2 = h.printKeepOpen("AA:01", bytes = 4_000)
        disconnectFromAB()
        disconnectFromBA()

        assertTrue("A should be reused", sockA1 === sockA2)
        assertFalse("A must stay open", sockA1.closed)
        assertTrue(h.closed.isEmpty())
        assertTrue(h.sleeps.isEmpty())
    }

    @Test fun deadOrAlreadyDrainedLinkClosesWithZeroExtraWait() {
        val h = Harness()
        val sockA = h.printKeepOpen("AA:01", bytes = 4_000)
        // Link dies before switching to B => no drain sleep.
        sockA.healthy = false
        h.printKeepOpen("BB:02", bytes = 4_000)
        assertTrue(h.sleeps.isEmpty())

        // Wait past the 700 ms drain window on B => no drain sleep when switching to C.
        h.now += 1_000L
        h.printKeepOpen("CC:03", bytes = 4_000)
        assertTrue(h.sleeps.isEmpty())
        assertEquals(listOf("AA:01", "BB:02"), h.closed)
    }

    @Test fun staleIdleTimerDoesNotCloseLinkUsedByNewerJob() {
        val h = Harness()
        var gen1 = 0L
        h.pool.withLock {
            val (entry, _) = h.pool.acquire("AA:01") { FakeSocket("AA:01") }
            h.pool.recordWrite(entry, 4_000, slowMode = false)
            gen1 = h.pool.armIdle()
        }
        // New job runs before stale idle callback executes.
        val sockA = h.printKeepOpen("AA:01", bytes = 4_000)
        h.pool.closeIdle(gen1)

        assertFalse(sockA.closed)
        assertEquals("AA:01", h.pool.heldMacForTest())
    }

    @Test fun switchingAwayWithNoImmediateJobFreesOldPrinterAfterRemainingDrain() {
        val h = Harness()
        var savedMac = "AA:01"
        val sockA = h.printKeepOpen("AA:01", bytes = 4_000)

        savedMac = "BB:02"
        h.pool.disconnectIf("manual") { mac -> savedMac != mac }

        assertTrue(sockA.closed)
        assertNull(h.pool.heldMacForTest())
        assertEquals(listOf(400L), h.sleeps)
    }
}
