package com.cyberlap.btprint.print

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.cyberlap.btprint.AppLog
import com.cyberlap.btprint.R
import com.cyberlap.btprint.SummaryEventType
import com.cyberlap.btprint.SummaryEvents
import com.cyberlap.btprint.bt.BtPrinter
import com.cyberlap.btprint.Prefs
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.Executors

/**
 * Foreground service that executes queued print transfers. Aggressive OEM ROMs
 * freeze background processes mid-Bluetooth-transfer, which delayed jobs until
 * the app was opened and truncated long receipts; a foreground service with a
 * visible notification is exempt from that freezing.
 */
class JobRunnerService : Service() {

    companion object {
        private const val CHANNEL = "print_progress"
        private const val NOTIF_ID = 10
        private val jobs = JobQueue(
            Executors.newSingleThreadExecutor { Thread(it, "iorderprint-runner") },
            onError = { AppLog.e("Runner", "job or service start failed", it) },
        )
        private val foregroundWaiters = CopyOnWriteArraySet<Runnable>()
        private const val ACTION_KEEPALIVE = "keepalive"
        private const val ACTION_READY = "ready"
        private const val ACTION_STOP_READY = "stop_ready"
        private const val KEEPALIVE_MS = 120_000L
        @Volatile private var readyMode = false
        @Volatile internal var startForegroundOverrideForTest: (() -> Boolean)? = null

        internal fun resetReadyModeForTest() {
            readyMode = false
            startForegroundOverrideForTest = null
        }

        /**
         * Always-ready mode: some ROMs (Tecno/Infinix HiOS, MIUI...) refuse to
         * spawn a third-party print service's process for the system print
         * dialog unless the app is already running, so the printer shows as
         * "not available" until the user opens the app. A persistent, silent
         * foreground service keeps the process alive so binding is instant.
         */
        fun startReady(ctx: Context) {
            // Android 14+ kills the app if this service type starts without Bluetooth access.
            if (!BtPrinter.hasPermission(ctx)) return
            try {
                ContextCompat.startForegroundService(ctx, Intent(ctx, JobRunnerService::class.java).setAction(ACTION_READY))
            } catch (e: Exception) {
                AppLog.e("Runner", "ready mode refused: ${e.message}")
            }
        }

        fun stopReady(ctx: Context) {
            readyMode = false
            try { ctx.startService(Intent(ctx, JobRunnerService::class.java).setAction(ACTION_STOP_READY)) } catch (_: Exception) {}
        }

        /**
         * Queues a print job. Returns false when too many are already waiting; the caller
         * must tell the user. [onForeground] runs once the service holds the foreground.
         */
        fun enqueue(ctx: Context, work: Runnable, onForeground: Runnable? = null): Boolean {
            onForeground?.let { foregroundWaiters.add(it) }
            val accepted = jobs.submit(work) {
                // Without Bluetooth access this service type cannot start; the job reports it.
                check(BtPrinter.hasPermission(ctx)) { "no Bluetooth permission" }
                ContextCompat.startForegroundService(ctx, Intent(ctx, JobRunnerService::class.java))
            }
            if (!accepted) {
                AppLog.e("Runner", "queue full, job refused")
                onForeground?.let { foregroundWaiters.remove(it) }
            }
            return accepted
        }

        fun forgetWaiter(onForeground: Runnable) { foregroundWaiters.remove(onForeground) }

        /** Keep the process un-frozen while the system print dialog is open. */
        fun keepAlive(ctx: Context) {
            if (!BtPrinter.hasPermission(ctx)) return
            try {
                ContextCompat.startForegroundService(ctx, Intent(ctx, JobRunnerService::class.java).setAction(ACTION_KEEPALIVE))
            } catch (e: Exception) {
                AppLog.e("Runner", "keepalive refused: ${e.message}")
            }
        }
    }

    @Volatile private var keepUntil = 0L
    private var inForeground = false
    private var lastStartId = 0
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStartId = startId
        if (intent == null) {
            // Restarted by the system after the process was killed. Only always-ready mode
            // survives that, and this was not startForegroundService, so stopping is safe.
            AppLog.init(this)
            if (!Prefs(this).alwaysReady || !BtPrinter.hasPermission(this)) {
                stopSelf(startId)
                return START_NOT_STICKY
            }
        }
        if (intent?.action == ACTION_STOP_READY) {
            readyMode = false
        }
        // Every start goes to the foreground before anything may stop the service:
        // Android 8+ kills an app that stops a startForegroundService start without it.
        if (!startInForeground() && !inForeground) {
            if (jobs.hasWaiting) jobs.drain()
            stopSelf(startId)
            return START_NOT_STICKY
        }
        if (intent == null || intent.action == ACTION_READY) {
            val wasReady = readyMode
            readyMode = true
            AppLog.i("Runner", "always-ready mode on (pid=${android.os.Process.myPid()})")
            if (!wasReady) {
                SummaryEvents.record(this, SummaryEventType.ALWAYS_READY_ON)
            }
            handler.removeCallbacks(heartbeat)
            handler.postDelayed(heartbeat, 60_000)
        }
        foregroundWaiters.forEach { if (foregroundWaiters.remove(it)) it.run() }
        if (intent?.action == ACTION_KEEPALIVE) {
            keepUntil = System.currentTimeMillis() + KEEPALIVE_MS
            AppLog.i("Runner", "keepalive for ${KEEPALIVE_MS / 1000}s")
            handler.postDelayed({ stopIfIdle() }, KEEPALIVE_MS + 500)
        }
        if (jobs.hasWaiting) jobs.drain { handler.post { stopIfIdle() } }
        if (intent?.action == ACTION_STOP_READY) handler.post { stopIfIdle() }
        return if (readyMode) START_STICKY else START_NOT_STICKY
    }

    private val heartbeat = object : Runnable {
        override fun run() {
            if (!readyMode) return
            AppLog.i("Runner", "alive (pid=${android.os.Process.myPid()})")
            handler.postDelayed(this, 60_000)
        }
    }

    override fun onDestroy() {
        AppLog.i("Runner", "service destroyed (readyMode=$readyMode)")
        readyMode = false
        handler.removeCallbacks(heartbeat)
        super.onDestroy()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        AppLog.i("Runner", "task removed (app swiped away)")
        if (readyMode) startReady(applicationContext)
        super.onTaskRemoved(rootIntent)
    }

    private fun stopIfIdle() {
        if (readyMode) { startInForeground(); return }
        if (!jobs.isBusy && System.currentTimeMillis() >= keepUntil) {
            AppLog.i("Runner", "idle, stopping")
            // Keeps running if a newer start is still on its way.
            stopSelf(lastStartId)
        }
    }

    /** False when Android refuses (background start limits, Bluetooth access revoked). */
    private fun startInForeground(): Boolean {
        startForegroundOverrideForTest?.let { override ->
            val ok = override()
            if (ok) inForeground = true
            return ok
        }
        return try {
            val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, getString(R.string.notif_channel_progress), NotificationManager.IMPORTANCE_MIN)
            )
            val busy = jobs.isBusy
            val notif = NotificationCompat.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_printer)
                .setContentTitle(getString(if (busy) R.string.status_printing else R.string.ready_notif))
                .setPriority(NotificationCompat.PRIORITY_MIN)
                .setSilent(true)
                .setOngoing(true)
                .build()
            val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE else 0
            ServiceCompat.startForeground(this, NOTIF_ID, notif, type)
            inForeground = true
            true
        } catch (e: Exception) {
            AppLog.e("Runner", "foreground refused: ${e.message}")
            false
        }
    }
}
