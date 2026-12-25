package com.cyberlap.btprint.print

import android.content.Context
import android.content.Intent
import com.cyberlap.btprint.SummaryEventType
import com.cyberlap.btprint.SummaryEvents
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Verifies JobRunnerService records ALWAYS_READY_ON only when always-ready transitions
 * from off to on, not on repeated startReady() calls (such as MainActivity.onResume()).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class JobRunnerServiceReadyEventTest {

    private lateinit var ctx: Context

    @Before
    fun setUp() {
        ctx = RuntimeEnvironment.getApplication()
        JobRunnerService.resetReadyModeForTest()
        SummaryEvents.resetForTest()
        SummaryEvents.clear(ctx)
    }

    @After
    fun tearDown() {
        JobRunnerService.resetReadyModeForTest()
        SummaryEvents.clear(ctx)
        SummaryEvents.resetForTest()
    }

    @Test
    fun recordsAlwaysReadyOnlyOnOffToOnTransition() {
        val controller = Robolectric.buildService(JobRunnerService::class.java).create()
        val service = controller.get()

        // First transition: off -> on records ALWAYS_READY_ON
        service.onStartCommand(Intent(ctx, JobRunnerService::class.java).setAction("ready"), 0, 1)
        SummaryEvents.record(ctx, SummaryEventType.TEST_SENT, connectSeconds = 2)

        // Repeated ready call while already on (e.g. MainActivity.onResume): must NOT record again
        service.onStartCommand(Intent(ctx, JobRunnerService::class.java).setAction("ready"), 0, 2)
        val afterRepeated = SummaryEvents.readNewestFirst(ctx)
        assertEquals(
            listOf(SummaryEventType.TEST_SENT, SummaryEventType.ALWAYS_READY_ON),
            afterRepeated.map { it.type },
        )

        // Turn off, then turn back on: must record a new ALWAYS_READY_ON
        service.onStartCommand(Intent(ctx, JobRunnerService::class.java).setAction("stop_ready"), 0, 3)
        service.onStartCommand(Intent(ctx, JobRunnerService::class.java).setAction("ready"), 0, 4)
        val afterRestart = SummaryEvents.readNewestFirst(ctx)
        assertEquals(
            listOf(
                SummaryEventType.ALWAYS_READY_ON,
                SummaryEventType.TEST_SENT,
                SummaryEventType.ALWAYS_READY_ON,
            ),
            afterRestart.map { it.type },
        )

        controller.destroy()
    }

    @Test
    fun refusedForegroundStartDoesNotRecordAlwaysReadyOrLeaveReadyModeOn() {
        val controller = Robolectric.buildService(JobRunnerService::class.java).create()
        val service = controller.get()

        JobRunnerService.startForegroundOverrideForTest = { false }
        val refusedResult = service.onStartCommand(
            Intent(ctx, JobRunnerService::class.java).setAction("ready"),
            0,
            1,
        )
        assertEquals(android.app.Service.START_NOT_STICKY, refusedResult)
        assertEquals(emptyList<SummaryEventType>(), SummaryEvents.readNewestFirst(ctx).map { it.type })

        // Once foreground succeeds, readyMode transitions from false -> true and records once.
        JobRunnerService.startForegroundOverrideForTest = null
        val acceptedResult = service.onStartCommand(
            Intent(ctx, JobRunnerService::class.java).setAction("ready"),
            0,
            2,
        )
        assertEquals(android.app.Service.START_STICKY, acceptedResult)
        assertEquals(
            listOf(SummaryEventType.ALWAYS_READY_ON),
            SummaryEvents.readNewestFirst(ctx).map { it.type },
        )

        controller.destroy()
    }
}
