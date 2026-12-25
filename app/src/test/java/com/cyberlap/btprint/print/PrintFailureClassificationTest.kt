package com.cyberlap.btprint.print

import android.content.Context
import com.cyberlap.btprint.Prefs
import com.cyberlap.btprint.R
import com.cyberlap.btprint.SettingsStore
import com.cyberlap.btprint.SummaryEventType
import com.cyberlap.btprint.SummaryEvents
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
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PrintFailureClassificationTest {

    private lateinit var ctx: Context

    @Before
    fun setUp() {
        ctx = RuntimeEnvironment.getApplication()
        SummaryEvents.resetForTest()
        SummaryEvents.clear(ctx)
        Prefs(ctx).lastError = null
    }

    @After
    fun tearDown() {
        SummaryEvents.clear(ctx)
        SummaryEvents.resetForTest()
        Prefs(ctx).lastError = null
    }

    @Test
    fun classifiesOnlyConnectionAndSendFailuresAsPrinterUnreachable() {
        assertTrue(PrintFailure.isPrinterUnreachable(IOException("read failed, socket might closed")))
        assertTrue(PrintFailure.isPrinterUnreachable(PrintException(R.string.err_printer)))
        assertTrue(PrintFailure.isPrinterUnreachable(PrintException(R.string.err_check_paper)))

        assertFalse(PrintFailure.isPrinterUnreachable(PrintException(R.string.need_permission)))
        assertFalse(PrintFailure.isPrinterUnreachable(PrintException(R.string.err_bluetooth_off)))
        assertFalse(PrintFailure.isPrinterUnreachable(PrintException(R.string.err_no_bluetooth)))
        assertFalse(PrintFailure.isPrinterUnreachable(PrintException(R.string.no_printer)))
        assertFalse(PrintFailure.isPrinterUnreachable(PrintException(R.string.nothing_to_print)))
        assertFalse(PrintFailure.isPrinterUnreachable(SecurityException("denied")))
        assertFalse(PrintFailure.isPrinterUnreachable(IllegalStateException("service error")))
    }

    @Test
    fun nonPrinterStageFailureKeepsOwnMessageAndDoesNotTriggerNoAnswer() {
        val prefs = Prefs(ctx)
        val msg = PrintFailure.report(
            ctx = ctx,
            jobLabel = "Order #1",
            e = IOException("cannot open PDF"),
            isPrinterStage = false,
        )

        assertEquals(ctx.getString(R.string.err_print_service), msg)
        assertEquals(msg, prefs.lastError)
        assertFalse(prefs.lastErrorIsPrinter)
        assertTrue(SummaryEvents.readNewestFirst(ctx).none { it.type == SummaryEventType.PRINTER_NO_ANSWER })

        // An explicit PrintException messageRes still wins even when isPrinterStage is false.
        val explicitMsg = PrintFailure.report(
            ctx = ctx,
            jobLabel = "Order #1b",
            e = PrintException(R.string.nothing_to_print),
            isPrinterStage = false,
        )
        assertEquals(ctx.getString(R.string.nothing_to_print), explicitMsg)
        assertEquals(explicitMsg, prefs.lastError)
        assertFalse(prefs.lastErrorIsPrinter)
    }

    @Test
    fun printerStageConnectionFailureFlagsPrinterErrorAndRecordsResumoEvent() {
        val prefs = Prefs(ctx)
        val msg = PrintFailure.report(
            ctx = ctx,
            jobLabel = "Order #2",
            e = IOException("bt connect timeout"),
            isPrinterStage = true,
        )

        assertEquals(ctx.getString(R.string.err_printer), msg)
        assertTrue(prefs.lastErrorIsPrinter)
        assertTrue(SummaryEvents.readNewestFirst(ctx).any { it.type == SummaryEventType.PRINTER_NO_ANSWER })
    }
}
