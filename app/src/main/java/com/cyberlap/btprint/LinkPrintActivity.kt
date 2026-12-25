package com.cyberlap.btprint

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.cyberlap.btprint.bt.BtPrinter
import com.cyberlap.btprint.print.JobRunnerService
import com.cyberlap.btprint.print.PrintPipeline
import com.cyberlap.btprint.print.PrintFailure

/**
 * One-tap entry point for the iOrder web app. From Chrome:
 *
 *   intent:base64,<data>#Intent;scheme=iorderprint;package=br.app.iorder.print;end;
 *
 * The bytes go to the printer unchanged, except that drawer and setup commands are
 * refused (see [PrintLink]). Never log the payload.
 */
class LinkPrintActivity : Activity() {

    private companion object {
        const val STATE_HANDLED = "handled"
        const val MAX_WAIT_MS = 1_500L
    }

    private var handled = false
    private val handler = Handler(Looper.getMainLooper())
    private val close = Runnable { finish() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppLog.init(this)
        // A recreated or history-relaunched activity must not print the receipt again.
        handled = savedInstanceState?.getBoolean(STATE_HANDLED) == true ||
            (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0
        if (handled) finish()
    }

    // Only a visible app may start a foreground service, so the job is queued here.
    override fun onResume() {
        super.onResume()
        if (handled) return
        handled = true
        if (handle()) handler.postDelayed(close, MAX_WAIT_MS) else finish()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_HANDLED, handled)
    }

    override fun onDestroy() {
        handler.removeCallbacks(close)
        JobRunnerService.forgetWaiter(close)
        super.onDestroy()
    }

    /** True when a job was queued and the activity should wait for the service. */
    private fun handle(): Boolean {
        val bytes = when (val r = PrintLink.parse(intent.dataString)) {
            is PrintLink.Result.Ok -> r.bytes
            PrintLink.Result.Empty -> return reject(R.string.link_empty)
            PrintLink.Result.Malformed -> return reject(R.string.link_malformed)
            PrintLink.Result.TooLarge -> return reject(R.string.link_too_large)
            PrintLink.Result.Blocked -> return reject(R.string.link_blocked)
        }
        AppLog.i("Link", "accepted ${bytes.size} bytes")
        val app = applicationContext
        val mac = Prefs(app).printerMac
        if (mac == null || !BtPrinter.hasPermission(app)) {
            toast(if (mac == null) R.string.no_printer else R.string.need_permission)
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return false
        }
        val work = Runnable {
            try {
                val outcome = PrintPipeline(app).send(listOf(bytes), mac)
                Prefs(app).lastError = null
                SummaryEvents.recordSendSuccess(
                    ctx = app,
                    isTest = false,
                    reusedConnection = outcome.reusedConnection,
                    connectDurationMs = outcome.connectDurationMs,
                )
            } catch (e: Exception) {
                AppLog.e("Link", "print failed", e)
                SummaryEvents.record(app, SummaryEventType.PRINTER_NO_ANSWER)
                PrintFailure.report(app, app.getString(R.string.app_name), e)
            }
        }
        val accepted = JobRunnerService.enqueue(app, work, close)
        toast(if (accepted) R.string.status_printing else R.string.err_queue_full)
        return accepted
    }

    private fun reject(message: Int): Boolean {
        AppLog.e("Link", "rejected: ${resources.getResourceEntryName(message)}")
        toast(message)
        return false
    }

    private fun toast(message: Int) = Toast.makeText(applicationContext, message, Toast.LENGTH_LONG).show()
}
