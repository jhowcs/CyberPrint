package com.cyberlap.btprint.bt

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.cyberlap.btprint.AppLog
import com.cyberlap.btprint.R
import com.cyberlap.btprint.SummaryEventType
import com.cyberlap.btprint.SummaryEvents
import com.cyberlap.btprint.print.PrintException
import java.io.IOException
import java.util.UUID
import java.util.concurrent.Executors

/** Raw SPP (RFCOMM) transport to a Bluetooth ESC/POS printer. */
class BtPrinter(private val ctx: Context) {

    /** Result of a Bluetooth print or reconnect operation for Resumo event reporting. */
    data class PrintOutcome(
        val reusedConnection: Boolean,
        val connectDurationMs: Long,
    )

    companion object {
        private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
        private const val WRITE_CHUNK = 512
        private const val IDLE_CLOSE_MS = 60_000L

        fun hasPermission(ctx: Context): Boolean =
            Build.VERSION.SDK_INT < 31 ||
                ContextCompat.checkSelfPermission(ctx, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

        fun adapter(ctx: Context): BluetoothAdapter? =
            (ctx.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter

        @SuppressLint("MissingPermission")
        fun bondedDevices(ctx: Context): List<BluetoothDevice> {
            if (!hasPermission(ctx)) return emptyList()
            val a = adapter(ctx) ?: return emptyList()
            return try { a.bondedDevices?.toList() ?: emptyList() } catch (_: SecurityException) { emptyList() }
        }

        // ---- persistent connection (one printer at a time) ----
        private val main = Handler(Looper.getMainLooper())
        private val closeExecutor = Executors.newSingleThreadExecutor { r ->
            Thread(r, "iorderprint-bt-close").apply { isDaemon = true }
        }
        private var pendingIdle: Runnable? = null

        private class HeldSocket(val mac: String, val socket: BluetoothSocket) {
            @Volatile var alive = true
            // Mirrors what the printer sends back and, more importantly, notices
            // a remote hang-up (read returns -1 / throws) before the next job
            // silently writes into a dead socket.
            val reader = Thread({
                val buf = ByteArray(64)
                try {
                    val input = socket.inputStream
                    while (alive) {
                        val n = input.read(buf)
                        if (n < 0) break
                    }
                } catch (_: Exception) {}
                if (alive) AppLog.i("BT", "printer closed the link")
                alive = false
                if (PrinterLiveStateHolder.state.value.connectedMac == mac) {
                    PrinterLiveStateHolder.setConnectedMac(null)
                }
            }, "iorderprint-bt-reader").apply { isDaemon = true; start() }

            fun isHealthy(): Boolean = alive && socket.isConnected

            fun close() {
                alive = false
                try { socket.close() } catch (_: Exception) {}
                if (PrinterLiveStateHolder.state.value.connectedMac == mac) {
                    PrinterLiveStateHolder.setConnectedMac(null)
                }
            }
        }

        private val pool = LinkPool<HeldSocket>(
            clock = { SystemClock.elapsedRealtime() },
            sleep = { Thread.sleep(it) },
            isHealthy = { it.isHealthy() },
            closeLink = { it.close() },
            log = { AppLog.i("BT", it) },
        )

        private fun cancelPendingIdle() {
            pendingIdle?.let { main.removeCallbacks(it) }
            pendingIdle = null
        }

        private fun scheduleIdle(gen: Long) {
            cancelPendingIdle()
            val task = Runnable { closeExecutor.execute { pool.closeIdle(gen) } }
            pendingIdle = task
            main.postDelayed(task, IDLE_CLOSE_MS)
        }

        private fun drainCloseAsync(gen: Long, why: String) {
            closeExecutor.execute {
                pool.closeIdle(gen, why) { cancelPendingIdle() }
            }
        }

        /** Returns the MAC currently connected over a healthy RFCOMM link, or null. */
        fun connectedMac(): String? = pool.healthyHeldMac()

        /**
         * Asynchronously drops the cached connection off the main thread when [shouldClose]
         * returns true for the held printer's MAC under the lock. Never blocks the caller.
         */
        fun disconnectAsync(shouldClose: (String) -> Boolean = { true }) {
            closeExecutor.execute {
                pool.disconnectIf("manual") { mac ->
                    val close = shouldClose(mac)
                    if (close) cancelPendingIdle()
                    close
                }
                PrinterLiveStateHolder.setConnectedMac(pool.healthyHeldMac())
            }
        }
    }

    /**
     * Opens or verifies the Bluetooth connection to [mac] without sending any bytes.
     * Used by "Try again" so recovering from an error never reprints an order.
     */
    @SuppressLint("MissingPermission")
    @Throws(IOException::class)
    fun reconnect(mac: String, keepOpen: Boolean = true): PrintOutcome {
        if (!hasPermission(ctx)) throw PrintException(R.string.need_permission)
        val adapter = adapter(ctx) ?: throw PrintException(R.string.err_no_bluetooth)
        if (!adapter.isEnabled) throw PrintException(R.string.err_bluetooth_off)
        try { adapter.cancelDiscovery() } catch (_: Exception) {}

        var connectDurationMs = 0L
        try {
            val reused = pool.connectOnly(
                mac = mac,
                keepOpen = keepOpen,
                connect = {
                    val t0 = System.currentTimeMillis()
                    val held = connectHeld(adapter, mac)
                    connectDurationMs = System.currentTimeMillis() - t0
                    held
                },
                cancelPendingIdle = { cancelPendingIdle() },
                scheduleIdle = { gen -> scheduleIdle(gen) },
            )
            return PrintOutcome(reusedConnection = reused, connectDurationMs = connectDurationMs)
        } finally {
            PrinterLiveStateHolder.update(PrinterPhase.Idle, pool.healthyHeldMac())
        }
    }

    /**
     * Streams every chunk in order. Blocking — call off the main thread.
     * [interChunkDelayMs] > 0 selects slow mode (throttled writes, long drain).
     * [pace] throttles writes to roughly print speed.
     * [keepOpen] leaves the link up for the next job (closed after 60 s idle).
     */
    @SuppressLint("MissingPermission")
    @Throws(IOException::class)
    fun print(
        mac: String,
        chunks: List<ByteArray>,
        interChunkDelayMs: Long = 0,
        pace: Boolean = false,
        keepOpen: Boolean = true,
    ): PrintOutcome {
        if (!hasPermission(ctx)) throw PrintException(R.string.need_permission)
        val adapter = adapter(ctx) ?: throw PrintException(R.string.err_no_bluetooth)
        if (!adapter.isEnabled) throw PrintException(R.string.err_bluetooth_off)
        try { adapter.cancelDiscovery() } catch (_: Exception) {}

        val totalBytes = chunks.sumOf { it.size }
        val slowMode = interChunkDelayMs > 0
        var connectDurationMs = 0L

        try {
            val reused = pool.runJob(
                mac = mac,
                totalBytes = totalBytes,
                slowMode = slowMode,
                keepOpen = keepOpen,
                connect = {
                    val t0 = System.currentTimeMillis()
                    val held = connectHeld(adapter, mac)
                    connectDurationMs = System.currentTimeMillis() - t0
                    held
                },
                write = { link, written ->
                    PrinterLiveStateHolder.setPhase(PrinterPhase.Printing)
                    send(link.socket, chunks, interChunkDelayMs, pace, written)
                },
                onWriteFailure = { AppLog.e("BT", "write failed (${it.message})") },
                cancelPendingIdle = { cancelPendingIdle() },
                scheduleIdle = { gen -> scheduleIdle(gen) },
                scheduleDrainClose = { gen -> drainCloseAsync(gen, "cancelled") },
            )
            return PrintOutcome(reusedConnection = reused, connectDurationMs = connectDurationMs)
        } finally {
            PrinterLiveStateHolder.update(PrinterPhase.Idle, pool.healthyHeldMac())
        }
    }

    @SuppressLint("MissingPermission")
    @Throws(IOException::class)
    private fun connectHeld(adapter: BluetoothAdapter, mac: String): HeldSocket {
        PrinterLiveStateHolder.setPhase(PrinterPhase.Connecting)
        val device = adapter.getRemoteDevice(mac)
        AppLog.i("BT", "connecting to $mac")
        val t0 = System.currentTimeMillis()
        val socket = try {
            connect(device)
        } catch (first: IOException) {
            AppLog.e("BT", "connect failed (${first.message}), retrying in 1.5s")
            Thread.sleep(1500)
            try { connect(device) } catch (_: IOException) { throw first }
        }
        AppLog.i("BT", "connected in ${System.currentTimeMillis() - t0}ms")
        PrinterLiveStateHolder.setConnectedMac(mac)
        return HeldSocket(mac, socket)
    }

    @Throws(IOException::class)
    private fun send(socket: BluetoothSocket, chunks: List<ByteArray>, interChunkDelayMs: Long, pace: Boolean, written: (Int) -> Unit) {
        val out = socket.outputStream
        val totalBytes = chunks.sumOf { it.size }
        val paceBytesPerMs = if (interChunkDelayMs > 0) 4 else 10
        val t0 = System.currentTimeMillis()
        var first = true
        for (c in chunks) {
            var off = 0
            while (off < c.size) {
                // The very first write is one byte: if even that fails, nothing reached the printer.
                val n = if (first) 1 else minOf(WRITE_CHUNK, c.size - off)
                out.write(c, off, n)
                first = false
                written(n)
                off += n
                if (interChunkDelayMs > 0) Thread.sleep(interChunkDelayMs)
            }
            out.flush()
            if (pace) Thread.sleep((c.size / paceBytesPerMs).coerceAtLeast(3).toLong())
        }
        // Tail padding: some printers' Bluetooth modules forward data to the
        // print engine in fixed-size blocks and hold the last partial block
        // until more data arrives, so the final feed/cut only printed with the
        // NEXT job. 2 KB of no-op ESC a 0 pushes it through without output.
        val pad = ByteArray(2049) { i -> if (i % 3 == 0) 0x1B else if (i % 3 == 1) 'a'.code.toByte() else 0 }
        out.write(pad)
        out.flush()
        AppLog.i("BT", "wrote $totalBytes bytes + ${pad.size} pad in ${System.currentTimeMillis() - t0}ms")
    }

    @SuppressLint("MissingPermission")
    @Throws(IOException::class)
    private fun connect(device: BluetoothDevice): BluetoothSocket {
        var lastErr: IOException? = null
        // Attempt 1: secure SPP. Attempt 2: insecure. Attempt 3: reflection channel 1 (old clones).
        val attempts: List<() -> BluetoothSocket> = listOf(
            { device.createRfcommSocketToServiceRecord(SPP_UUID) },
            { device.createInsecureRfcommSocketToServiceRecord(SPP_UUID) },
            {
                val m = device.javaClass.getMethod("createRfcommSocket", Int::class.javaPrimitiveType)
                m.invoke(device, 1) as BluetoothSocket
            }
        )
        for ((i, make) in attempts.withIndex()) {
            var s: BluetoothSocket? = null
            try {
                s = make()
                s.connect()
                AppLog.i("BT", "socket method #${i + 1} ok")
                if (i > 0) {
                    SummaryEvents.record(ctx, SummaryEventType.FIRST_CONNECT_FAILED)
                }
                return s
            } catch (e: Exception) {
                AppLog.e("BT", "socket method #${i + 1} failed: ${e.message}")
                try { s?.close() } catch (_: Exception) {}
                lastErr = e as? IOException ?: IOException(e.message ?: e.javaClass.simpleName, e)
            }
        }
        throw lastErr ?: IOException("Unable to connect")
    }
}
