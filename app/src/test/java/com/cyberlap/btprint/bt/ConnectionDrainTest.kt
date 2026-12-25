package com.cyberlap.btprint.bt

import com.cyberlap.btprint.print.PrintException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException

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
        val idleScheduled = mutableListOf<Long>()
        val drainCloseScheduled = mutableListOf<Long>()
        var sleepHook: ((Long) -> Unit)? = null
        val pool = LinkPool<FakeSocket>(
            clock = { now },
            sleep = { ms ->
                sleepHook?.invoke(ms)
                sleeps += ms
                now += ms
            },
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

        fun runJob(
            mac: String,
            bytes: Int,
            slowMode: Boolean = false,
            keepOpen: Boolean = true,
            write: (FakeSocket, (Int) -> Unit) -> Unit = { _, written -> written(bytes) },
        ): FakeSocket {
            var used: FakeSocket? = null
            pool.runJob(
                mac = mac,
                totalBytes = bytes,
                slowMode = slowMode,
                keepOpen = keepOpen,
                connect = { FakeSocket(mac).also { sockets += it } },
                write = { sock, written ->
                    used = sock
                    write(sock, written)
                },
                scheduleIdle = { idleScheduled += it },
                scheduleDrainClose = { drainCloseScheduled += it },
            )
            return used!!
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

    // ---- Finding 1: drain deadline accumulation and caps ----

    @Test fun longThenShortJobExtendsDrainAndCapsAtModeLimit() {
        val h = Harness()
        // Job 1: 200,000 bytes normal mode => 5,600 ms window; drainUntil = 6,600; +300 ms pause => t = 1,300.
        h.printKeepOpen("AA:01", bytes = 200_000)
        h.now += 20L // t = 1,320
        // Job 2: 1,000 bytes normal mode => 625 ms window; extended from 6,600 => 7,225; +300 ms pause => t = 1,620.
        h.printKeepOpen("AA:01", bytes = 1_000)

        // Switch to B at t = 1,620 => remaining drain = 7,225 - 1,620 = 5,605 ms (>= Job 1's 4,980 ms left, <= 15,000 ms).
        h.printKeepOpen("BB:02", bytes = 1_000)
        assertEquals(listOf(5_605L), h.sleeps)

        // Two max-size normal-mode jobs back-to-back must stay capped at now + 15,000 ms.
        h.sleeps.clear()
        h.printKeepOpen("BB:02", bytes = 1_000_000)
        h.printKeepOpen("BB:02", bytes = 1_000_000)
        h.printKeepOpen("CC:03", bytes = 1_000)
        assertEquals(listOf(14_700L), h.sleeps)
    }

    @Test fun slowThenNormalModeNeverShortensExistingDrainDeadline() {
        val h = Harness()
        // Job 1 (slow): 200,000 bytes => 21,500 ms window; drainUntil = 22,500; +300 ms pause => t = 1,300.
        h.printKeepOpen("AA:01", bytes = 200_000, slowMode = true)
        h.now += 20L // t = 1,320
        // Slow mode switched off between jobs. Job 2 (normal): 1,000 bytes; normal cap (1,320 + 15,000 = 16,320)
        // must not pull the existing 22,500 deadline earlier. +300 ms pause => t = 1,620.
        h.printKeepOpen("AA:01", bytes = 1_000, slowMode = false)

        // Switch to B at t = 1,620 => remaining drain = 22,500 - 1,620 = 20,880 ms.
        h.printKeepOpen("BB:02", bytes = 1_000, slowMode = false)
        assertEquals(listOf(20_880L), h.sleeps)
    }

    // ---- Finding 2: cancel and non-IOException cleanup ----

    @Test fun cancelDuringAcquireDrainLeavesDrainingReceiptIntactAndSchedulesClose() {
        val h = Harness()
        val sockA = h.runJob("AA:01", bytes = 4_000, keepOpen = true)
        h.sleeps.clear()
        h.idleScheduled.clear()
        h.drainCloseScheduled.clear()

        // Cancel Job B while it waits for Printer A's remaining 400 ms drain.
        h.sleepHook = { throw InterruptedException("cancelled during drain") }
        try {
            h.runJob("BB:02", bytes = 4_000, keepOpen = true)
            fail("expected InterruptedException")
        } catch (_: InterruptedException) {
            // expected
        }
        h.sleepHook = null

        assertFalse("draining printer A must not be cut off", sockA.closed)
        assertEquals("AA:01", h.pool.heldMacForTest())
        assertEquals(1, h.idleScheduled.size)
        assertEquals(h.idleScheduled, h.drainCloseScheduled)

        // Scheduled off-thread drain close finishes A's 400 ms drain and frees it.
        h.pool.closeIdle(h.drainCloseScheduled.single(), why = "cancelled")
        assertTrue(sockA.closed)
        assertNull(h.pool.heldMacForTest())
        assertEquals(listOf(400L), h.sleeps)
    }

    @Test fun cancelMidWriteOnFreshOrDrainedLinkClosesImmediately() {
        // (a1) Fresh link cancelled mid-write closes at once with zero drain sleep.
        val h = Harness()
        var writeAttempts = 0
        try {
            h.runJob("AA:01", bytes = 4_000, keepOpen = true) { _, written ->
                writeAttempts++
                written(128)
                throw InterruptedException("cancelled mid-write on fresh link")
            }
            fail("expected InterruptedException")
        } catch (_: InterruptedException) {
            // expected
        }
        val freshSock = h.sockets.single()
        assertEquals("must not retry on cancel", 1, writeAttempts)
        assertTrue("fresh half-written socket must close immediately", freshSock.closed)
        assertNull(h.pool.heldMacForTest())
        assertTrue(h.sleeps.isEmpty())
        assertTrue(h.idleScheduled.isEmpty())
        assertTrue(h.drainCloseScheduled.isEmpty())

        // (a2) Already-drained reused link cancelled mid-write also closes immediately.
        val sock1 = h.runJob("AA:01", bytes = 4_000, keepOpen = true)
        assertNotSame(freshSock, sock1)
        h.now += 1_000L // past Job 1's 700 ms drain window
        h.sleeps.clear()
        h.idleScheduled.clear()
        h.drainCloseScheduled.clear()

        var writeAttempts2 = 0
        try {
            h.runJob("AA:01", bytes = 4_000, keepOpen = true) { _, written ->
                writeAttempts2++
                written(128)
                throw InterruptedException("cancelled mid-write after drain finished")
            }
            fail("expected InterruptedException")
        } catch (_: InterruptedException) {
            // expected
        }

        assertEquals("must not retry on cancel", 1, writeAttempts2)
        assertTrue("already-drained half-written socket must close immediately", sock1.closed)
        assertNull(h.pool.heldMacForTest())
        assertTrue(h.sleeps.isEmpty())
        assertTrue(h.idleScheduled.isEmpty())
        assertTrue(h.drainCloseScheduled.isEmpty())

        val sock2 = h.runJob("AA:01", bytes = 4_000, keepOpen = true)
        assertNotSame(sock1, sock2)
        assertFalse(sock2.closed)
    }

    @Test fun cancelMidWriteOnReusedDrainingLinkPreservesFirstReceiptAndUsesFreshLink() {
        val h = Harness()
        // Job 1 (slow): 200,000 bytes => 21,500 ms window; drainUntil = 22,500; +300 ms pause => t = 1,300.
        val sock1 = h.runJob("AA:01", bytes = 200_000, slowMode = true, keepOpen = true)
        h.now += 50L // t = 1,350 (21,150 ms of Job 1's drain remaining)
        h.sleeps.clear()
        h.idleScheduled.clear()
        h.drainCloseScheduled.clear()

        // Job 2 reuses AA:01 and is cancelled mid-write.
        var job2Attempts = 0
        try {
            h.runJob("AA:01", bytes = 4_000, slowMode = true, keepOpen = true) { _, written ->
                job2Attempts++
                written(128)
                throw InterruptedException("cancelled mid-write while job 1 drains")
            }
            fail("expected InterruptedException")
        } catch (_: InterruptedException) {
            // expected
        }

        assertEquals("must not retry on cancel", 1, job2Attempts)
        assertFalse("must not cut off still-draining job 1", sock1.closed)
        assertEquals("AA:01", h.pool.heldMacForTest())
        assertTrue(h.sleeps.isEmpty())
        assertEquals(1, h.idleScheduled.size)
        assertEquals(h.idleScheduled, h.drainCloseScheduled)

        // Scheduled drain close finishes Job 1's full remaining 21,150 ms, then closes sock1.
        h.pool.closeIdle(h.drainCloseScheduled.single(), why = "cancelled")
        assertTrue(sock1.closed)
        assertNull(h.pool.heldMacForTest())
        assertEquals(listOf(21_150L), h.sleeps)

        // Next job on AA:01 connects a brand-new link and writes once.
        var job3Attempts = 0
        val sock2 = h.runJob("AA:01", bytes = 4_000, keepOpen = true) { _, written ->
            job3Attempts++
            written(4_000)
        }
        assertEquals(1, job3Attempts)
        assertNotSame(sock1, sock2)
        assertFalse(sock2.closed)
    }

    @Test fun samePrinterJobDuringTaintedDrainWaitsFullDrainAndConnectsFreshLink() {
        val h = Harness()
        // Job 1: 4,000 bytes => 700 ms window, 300 ms pause => 400 ms remaining.
        val sock1 = h.runJob("AA:01", bytes = 4_000, keepOpen = true)
        h.sleeps.clear()
        h.idleScheduled.clear()
        h.drainCloseScheduled.clear()

        try {
            h.runJob("AA:01", bytes = 4_000, keepOpen = true) { _, written ->
                written(64)
                throw InterruptedException("cancelled mid-write")
            }
            fail("expected InterruptedException")
        } catch (_: InterruptedException) {
            // expected
        }
        val staleGen = h.drainCloseScheduled.single()
        assertFalse(sock1.closed)

        // Job 3 for the SAME printer arrives before the off-thread drain close runs.
        var job3Writes = 0
        val sock2 = h.runJob("AA:01", bytes = 4_000, keepOpen = true) { _, written ->
            job3Writes++
            written(4_000)
        }

        assertEquals("job 3 must write exactly once", 1, job3Writes)
        assertTrue("tainted sock1 must close after draining", sock1.closed)
        assertNotSame("tainted sock1 must never be reused", sock1, sock2)
        assertEquals("must wait Job 1's 400 ms drain, then Job 3's 300 ms pause", listOf(400L, 300L), h.sleeps)

        // Late drain-close from Job 2 must be a no-op and leave sock2 open.
        h.pool.closeIdle(staleGen, why = "cancelled")
        assertFalse(sock2.closed)
        assertEquals("AA:01", h.pool.heldMacForTest())
    }

    @Test fun differentPrinterJobDuringTaintedDrainWaitsFullDrainThenConnectsB() {
        val h = Harness()
        val sockA = h.runJob("AA:01", bytes = 4_000, keepOpen = true)
        h.sleeps.clear()
        h.idleScheduled.clear()
        h.drainCloseScheduled.clear()

        try {
            h.runJob("AA:01", bytes = 4_000, keepOpen = true) { _, written ->
                written(64)
                throw InterruptedException("cancelled mid-write")
            }
            fail("expected InterruptedException")
        } catch (_: InterruptedException) {
            // expected
        }
        val staleGen = h.drainCloseScheduled.single()
        assertFalse(sockA.closed)

        // Job 3 for a DIFFERENT printer arrives before the off-thread drain close runs.
        var job3Writes = 0
        val sockB = h.runJob("BB:02", bytes = 4_000, keepOpen = true) { _, written ->
            job3Writes++
            written(4_000)
        }

        assertEquals("job 3 must write exactly once", 1, job3Writes)
        assertTrue(sockA.closed)
        assertEquals("BB:02", sockB.mac)
        assertEquals(listOf(400L, 300L), h.sleeps)

        // Late drain-close from Job 2 must not touch sockB.
        h.pool.closeIdle(staleGen, why = "cancelled")
        assertFalse(sockB.closed)
        assertEquals("BB:02", h.pool.heldMacForTest())
    }

    @Test fun securityExceptionMidWriteClosesDrainedSocketEvenWhenThreadInterrupted() {
        val h = Harness()
        val sock1 = h.runJob("AA:01", bytes = 4_000, keepOpen = true)
        h.now += 1_000L // past Job 1's drain window
        h.sleeps.clear()
        h.idleScheduled.clear()
        h.drainCloseScheduled.clear()

        var writeAttempts = 0
        try {
            h.runJob("AA:01", bytes = 4_000, keepOpen = true) { _, written ->
                writeAttempts++
                written(64)
                Thread.currentThread().interrupt()
                throw SecurityException("BLUETOOTH_CONNECT revoked")
            }
            fail("expected SecurityException")
        } catch (e: SecurityException) {
            assertEquals("BLUETOOTH_CONNECT revoked", e.message)
        } finally {
            Thread.interrupted() // clear interrupt flag for test runner
        }

        assertEquals("must not retry on SecurityException", 1, writeAttempts)
        assertTrue("socket must close immediately even if thread is interrupted", sock1.closed)
        assertNull(h.pool.heldMacForTest())
        assertTrue(h.sleeps.isEmpty())

        val sock2 = h.runJob("AA:01", bytes = 4_000, keepOpen = true)
        assertNotSame(sock1, sock2)
    }

    @Test fun cancelDuringKeepOpenPauseArmsIdleWithoutCuttingReceipt() {
        val h = Harness()
        // Throw on the 300 ms post-write pause.
        h.sleepHook = { ms -> if (ms == 300L) throw InterruptedException("cancelled in pause") }
        try {
            h.runJob("AA:01", bytes = 4_000, keepOpen = true)
            fail("expected InterruptedException")
        } catch (_: InterruptedException) {
            // expected
        }
        h.sleepHook = null

        val sock = h.sockets.single()
        assertFalse("draining receipt must not be cut off", sock.closed)
        assertEquals("AA:01", h.pool.heldMacForTest())
        assertEquals(1, h.idleScheduled.size)
        assertTrue("keepOpen on same printer relies on idle timer", h.drainCloseScheduled.isEmpty())

        h.pool.closeIdle(h.idleScheduled.single())
        assertTrue(sock.closed)
        assertEquals(listOf(700L), h.sleeps)
    }

    @Test fun cancelDuringKeepOpenOffDrainLeavesReceiptAndSchedulesClose() {
        val h = Harness()
        // keepOpen = false drains 700 ms immediately after write; cancel during that sleep.
        h.sleepHook = { throw InterruptedException("cancelled in keepOpen-off drain") }
        try {
            h.runJob("AA:01", bytes = 4_000, keepOpen = false)
            fail("expected InterruptedException")
        } catch (_: InterruptedException) {
            // expected
        }
        h.sleepHook = null

        val sock = h.sockets.single()
        assertFalse("draining receipt must not be cut off", sock.closed)
        assertEquals("AA:01", h.pool.heldMacForTest())
        assertEquals(1, h.idleScheduled.size)
        assertEquals(h.idleScheduled, h.drainCloseScheduled)

        // Scheduled off-thread drain close finishes the 700 ms drain and closes the link.
        h.pool.closeIdle(h.drainCloseScheduled.single(), why = "cancelled")
        assertTrue(sock.closed)
        assertNull(h.pool.heldMacForTest())
        assertEquals(listOf(700L), h.sleeps)
    }

    @Test fun oneRetryRulePreservedOnReusedLink() {
        val h = Harness()
        val sock1 = h.runJob("AA:01", bytes = 4_000, keepOpen = true)

        // Failure with 0 bytes accepted retries once on a fresh link.
        var attempts = 0
        val sock2 = h.runJob("AA:01", bytes = 4_000, keepOpen = true) { _, written ->
            attempts++
            if (attempts == 1) throw IOException("stale socket")
            written(4_000)
        }
        assertEquals(2, attempts)
        assertTrue(sock1.closed)
        assertNotSame(sock1, sock2)

        // Failure after 1 byte accepted never retries and closes the socket.
        var attempts2 = 0
        try {
            h.runJob("AA:01", bytes = 4_000, keepOpen = true) { _, written ->
                attempts2++
                written(1)
                throw IOException("dropped mid-job")
            }
            fail("expected PrintException")
        } catch (_: PrintException) {
            // expected
        }
        assertEquals("must never print twice after any byte was accepted", 1, attempts2)
        assertTrue(sock2.closed)
        assertNull(h.pool.heldMacForTest())

        // A subsequent job reuses nothing and connects a fresh socket.
        val sock3 = h.runJob("AA:01", bytes = 4_000, keepOpen = true)
        assertNotSame(sock2, sock3)
        assertSame(sock3, h.runJob("AA:01", bytes = 4_000, keepOpen = true))
    }

    @Test fun connectOnlyOpensAndHoldsWithoutWritingBytes() {
        val h = Harness()
        var connects = 0
        val reused1 = h.pool.connectOnly(
            mac = "AA:01",
            keepOpen = true,
            connect = { connects++; FakeSocket("AA:01") },
            scheduleIdle = { h.idleScheduled += it },
        )
        assertFalse(reused1)
        assertEquals(1, connects)
        assertEquals("AA:01", h.pool.healthyHeldMac())
        assertEquals(1, h.idleScheduled.size)

        // Second connectOnly reuses the open link without reconnecting.
        val reused2 = h.pool.connectOnly(
            mac = "AA:01",
            keepOpen = true,
            connect = { connects++; FakeSocket("AA:01") },
            scheduleIdle = { h.idleScheduled += it },
        )
        assertTrue(reused2)
        assertEquals(1, connects)

        // When keepOpen is false, connectOnly closes immediately after verifying (0 ms on fresh link).
        var exitMac: String? = "unset"
        val reused3 = h.pool.connectOnly(
            mac = "AA:01",
            keepOpen = false,
            connect = { connects++; FakeSocket("AA:01") },
            scheduleIdle = { h.idleScheduled += it },
            onExit = { exitMac = it },
        )
        assertTrue(reused3)
        assertNull(h.pool.healthyHeldMac())
        assertNull(exitMac)
        assertTrue(h.sleeps.isEmpty())
    }

    @Test fun connectOnlyKeepOpenFalseDrainsReusedLinkAndRecoversOnInterrupt() {
        val h = Harness()
        // Job 1 leaves 400 ms of drain on AA:01.
        val sockA = h.runJob("AA:01", bytes = 4_000, keepOpen = true)
        h.sleeps.clear()
        h.idleScheduled.clear()
        h.drainCloseScheduled.clear()

        // connectOnly(keepOpen = false) on AA:01 must finish the remaining 400 ms drain before closing.
        var exitMac: String? = "unset"
        val reused = h.pool.connectOnly(
            mac = "AA:01",
            keepOpen = false,
            connect = { FakeSocket("AA:01") },
            scheduleIdle = { h.idleScheduled += it },
            scheduleDrainClose = { h.drainCloseScheduled += it },
            onExit = { exitMac = it },
        )
        assertTrue(reused)
        assertTrue(sockA.closed)
        assertNull(exitMac)
        assertEquals(listOf(400L), h.sleeps)

        // Now interrupt connectOnly while switching from a draining link to BB:02:
        // must leave AA:01 intact, arm idle + drain close, and report AA:01 to onExit.
        val sockA2 = h.runJob("AA:01", bytes = 4_000, keepOpen = true)
        h.sleeps.clear()
        h.idleScheduled.clear()
        h.drainCloseScheduled.clear()
        h.sleepHook = { throw InterruptedException("cancelled during connectOnly drain") }
        var interruptedExitMac: String? = null
        try {
            h.pool.connectOnly(
                mac = "BB:02",
                keepOpen = true,
                connect = { FakeSocket("BB:02") },
                scheduleIdle = { h.idleScheduled += it },
                scheduleDrainClose = { h.drainCloseScheduled += it },
                onExit = { interruptedExitMac = it },
            )
            fail("expected InterruptedException")
        } catch (_: InterruptedException) {
            // expected
        }
        h.sleepHook = null

        assertFalse(sockA2.closed)
        assertEquals("AA:01", interruptedExitMac)
        assertEquals(1, h.idleScheduled.size)
        assertEquals(h.idleScheduled, h.drainCloseScheduled)
    }

    @Test fun runJobReportsHealthyMacToOnExitInsideLock() {
        val h = Harness()
        val observed = mutableListOf<String?>()
        h.pool.runJob(
            mac = "AA:01",
            totalBytes = 4_000,
            slowMode = false,
            keepOpen = true,
            connect = { FakeSocket("AA:01") },
            write = { _, written -> written(4_000) },
            onExit = { observed += it },
        )
        h.pool.runJob(
            mac = "AA:01",
            totalBytes = 4_000,
            slowMode = false,
            keepOpen = false,
            connect = { FakeSocket("AA:01") },
            write = { _, written -> written(4_000) },
            onExit = { observed += it },
        )
        assertEquals(listOf("AA:01", null), observed)
    }
}
