package com.cyberlap.btprint.bt

import java.io.IOException

/**
 * Pure drain timing rules for Bluetooth RFCOMM links.
 *
 * When a kept-open link is deliberately closed (switching printers, turning off
 * keep-connection, or closing after a job), we wait the remainder of the normal
 * drain window counted from the last write so the phone's RFCOMM buffer finishes
 * flushing the end of the receipt.
 */
internal object ConnectionDrain {
    const val NORMAL_CAP_MS = 15_000L
    const val SLOW_CAP_MS = 45_000L

    fun maxDrainMs(slowMode: Boolean): Long = if (slowMode) SLOW_CAP_MS else NORMAL_CAP_MS

    fun drainWindowMs(totalBytes: Int, slowMode: Boolean): Long {
        val bytes = totalBytes.coerceAtLeast(0).toLong()
        return if (slowMode) (1_500L + bytes / 10L).coerceAtMost(SLOW_CAP_MS)
        else (600L + bytes / 40L).coerceAtMost(NORMAL_CAP_MS)
    }

    fun remainingDrainMs(drainUntilMs: Long, nowMs: Long, alive: Boolean): Long {
        if (!alive) return 0L
        return (drainUntilMs - nowMs).coerceAtLeast(0L)
    }
}

/**
 * Manages the single cached Bluetooth connection under one lock, with remaining-drain
 * waits before deliberate closes and generation-guarded idle cleanup.
 *
 * Generic over the underlying link [S] so printer-switch ordering (A -> B, A -> B -> A),
 * drain timing, and failure/cancel cleanup can be unit-tested with fakes.
 */
internal class LinkPool<S>(
    private val clock: () -> Long,
    private val sleep: (Long) -> Unit,
    private val isHealthy: (S) -> Boolean,
    private val closeLink: (S) -> Unit,
    private val log: (String) -> Unit = {},
) {
    internal class Entry<S>(val mac: String, val link: S) {
        var drainUntilMs: Long = 0L
        var reusable: Boolean = true
    }

    private val lock = Any()
    private var held: Entry<S>? = null
    private var idleGen: Long = 0L

    fun <T> withLock(block: () -> T): T = synchronized(lock) { block() }

    /**
     * Runs a full print job under [lock]: acquires or reuses a link for [mac],
     * writes via [SendRetry.send], extends the drain deadline, and either keeps
     * the link open with an idle timer or drains and closes it.
     *
     * Any failure or cancel during the write closes the socket immediately so a
     * half-written link is never reused. A cancel during an acquire drain wait,
     * the post-write pause, or the keep-open-off close leaves the draining
     * receipt intact and always schedules a close.
     */
    fun runJob(
        mac: String,
        totalBytes: Int,
        slowMode: Boolean,
        keepOpen: Boolean,
        connect: () -> S,
        write: (S, (Int) -> Unit) -> Unit,
        onWriteFailure: (IOException) -> Unit = {},
        cancelPendingIdle: () -> Unit = {},
        scheduleIdle: (Long) -> Unit = {},
        scheduleDrainClose: (Long) -> Unit = {},
        onExit: (String?) -> Unit = {},
    ): Boolean = synchronized(lock) {
        cancelPendingIdle()
        disarmIdle()
        var idleArmed = false
        var reused = false
        try {
            val (initial, initialReused) = acquire(mac, connect)
            reused = initialReused
            val entry = try {
                SendRetry.send(
                    link = initial,
                    reused = initialReused,
                    reconnect = {
                        reused = false
                        closeHeld("stale", drain = false)
                        acquire(mac, connect).first
                    },
                    write = { l, written -> write(l.link, written) },
                    onFailure = onWriteFailure,
                )
            } catch (t: Throwable) {
                val h = held
                val stillDraining = t !is IOException &&
                    h != null &&
                    ConnectionDrain.remainingDrainMs(h.drainUntilMs, clock(), isHealthy(h.link)) > 0L
                if (stillDraining) {
                    h!!.reusable = false
                } else {
                    closeHeld("write error", drain = false)
                }
                throw t
            }
            recordWrite(entry, totalBytes, slowMode)
            if (keepOpen) {
                sleep(300L)
                scheduleIdle(armIdle())
                idleArmed = true
            } else {
                closeHeld("job done", drain = true)
            }
            reused
        } finally {
            val stillHeld = held
            if (stillHeld != null && !idleArmed) {
                val gen = armIdle()
                scheduleIdle(gen)
                if (!keepOpen || stillHeld.mac != mac || !stillHeld.reusable) {
                    scheduleDrainClose(gen)
                }
            }
            onExit(healthyHeldMacLocked())
        }
    }

    /**
     * Opens or verifies a connection to [mac] without writing any bytes (used by "Try again").
     * Returns true if an already-open healthy connection was reused.
     */
    fun connectOnly(
        mac: String,
        keepOpen: Boolean,
        connect: () -> S,
        cancelPendingIdle: () -> Unit = {},
        scheduleIdle: (Long) -> Unit = {},
        scheduleDrainClose: (Long) -> Unit = {},
        onExit: (String?) -> Unit = {},
    ): Boolean = synchronized(lock) {
        cancelPendingIdle()
        disarmIdle()
        var idleArmed = false
        try {
            val (_, reused) = acquire(mac, connect)
            if (keepOpen) {
                scheduleIdle(armIdle())
                idleArmed = true
            } else {
                closeHeld("check done", drain = true)
            }
            reused
        } finally {
            val stillHeld = held
            if (stillHeld != null && !idleArmed) {
                val gen = armIdle()
                scheduleIdle(gen)
                if (!keepOpen || stillHeld.mac != mac || !stillHeld.reusable) {
                    scheduleDrainClose(gen)
                }
            }
            onExit(healthyHeldMacLocked())
        }
    }

    /** Must be called under [withLock]. Returns a healthy link for [mac] and whether it was reused. */
    fun acquire(mac: String, connect: () -> S): Pair<Entry<S>, Boolean> {
        held?.let { h ->
            if (h.mac == mac && h.reusable && isHealthy(h.link)) {
                log("reusing open connection to $mac")
                return h to true
            }
            val different = h.mac != mac
            val drain = different || !h.reusable
            val why = when {
                !h.reusable -> "tainted"
                different -> "different printer"
                else -> "dead"
            }
            closeHeld(why = why, drain = drain)
        }
        val entry = Entry(mac, connect())
        held = entry
        return entry to false
    }

    /**
     * Must be called under [withLock] right after bytes are flushed to [entry].
     * Extends from the later of now and the existing deadline, caps at now + the
     * mode cap, and never moves an existing deadline earlier.
     */
    fun recordWrite(entry: Entry<S>, totalBytes: Int, slowMode: Boolean) {
        val now = clock()
        val window = ConnectionDrain.drainWindowMs(totalBytes, slowMode)
        val cap = ConnectionDrain.maxDrainMs(slowMode)
        val extended = (maxOf(now, entry.drainUntilMs) + window).coerceAtMost(now + cap)
        entry.drainUntilMs = maxOf(entry.drainUntilMs, extended)
    }

    /** Must be called under [withLock]. */
    fun disarmIdle() {
        idleGen++
    }

    /** Must be called under [withLock]. Returns a token to pass to [closeIdle]. */
    fun armIdle(): Long = ++idleGen

    /** Must be called under [withLock]. */
    fun closeHeld(why: String, drain: Boolean) {
        val h = held ?: return
        if (drain) {
            val waitMs = ConnectionDrain.remainingDrainMs(h.drainUntilMs, clock(), isHealthy(h.link))
            if (waitMs > 0L) {
                log("drain ${waitMs}ms before close ($why)")
                sleep(waitMs)
            }
        }
        held = null
        closeLink(h.link)
        log("connection closed ($why)")
    }

    /** Closes the cached link if [shouldClose] returns true for its MAC under the lock. */
    fun disconnectIf(why: String = "manual", shouldClose: (String) -> Boolean) = synchronized(lock) {
        val h = held ?: return@synchronized
        if (!shouldClose(h.mac)) return@synchronized
        idleGen++
        closeHeld(why, drain = true)
    }

    /** Closes the cached link only if no newer job or disconnect has run since [expectedGen]. */
    fun closeIdle(expectedGen: Long, why: String = "idle", onClose: () -> Unit = {}) = synchronized(lock) {
        if (idleGen != expectedGen) return@synchronized
        onClose()
        closeHeld(why, drain = true)
    }

    private fun healthyHeldMacLocked(): String? =
        held?.takeIf { it.reusable && isHealthy(it.link) }?.mac

    /** Returns the MAC of the currently held healthy connection, or null if none is open. */
    fun healthyHeldMac(): String? = synchronized(lock) { healthyHeldMacLocked() }

    internal fun heldMacForTest(): String? = synchronized(lock) { held?.mac }
}
