package com.cyberlap.btprint

import com.cyberlap.btprint.print.JobQueue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class JobQueueTest {
    /** Holds tasks until [runAll], standing in for the printer thread. */
    private class Manual : Executor {
        private val tasks = ArrayDeque<Runnable>()
        override fun execute(command: Runnable) { tasks.addLast(command) }
        fun runAll() { while (tasks.isNotEmpty()) tasks.removeFirst().run() }
    }

    @Test fun aRefusedStartRunsTheJobOnce() {
        val thread = Manual()
        val queue = JobQueue(thread)
        var runs = 0
        assertTrue(queue.submit({ runs++ }) { throw IllegalStateException("start refused") })
        queue.drain() // a later service start must not repeat it
        thread.runAll()
        assertEquals(1, runs)
        assertFalse(queue.isBusy)
    }

    @Test fun aJobAlreadyDrainedIsNotRunAgainByTheFallback() {
        val thread = Manual()
        val queue = JobQueue(thread)
        var runs = 0
        queue.submit({ runs++ }) {
            queue.drain()
            thread.runAll()
            throw IllegalStateException("refused after the job was taken")
        }
        thread.runAll()
        assertEquals(1, runs)
    }

    @Test fun theNinthPendingJobIsRefused() {
        val thread = Manual()
        val queue = JobQueue(thread)
        var runs = 0
        repeat(JobQueue.MAX_JOBS) { assertTrue(queue.submit({ runs++ }) {}) }
        assertFalse(queue.submit({ runs += 100 }) {})
        queue.drain()
        thread.runAll()
        assertEquals(8, runs)
        assertTrue(queue.submit({ runs++ }) {})
    }

    @Test fun aRunningJobCountsTowardsTheCap() {
        val thread = Manual()
        val queue = JobQueue(thread, capacity = 1)
        var accepted = true
        queue.submit({ accepted = queue.submit({}) {} }) {}
        queue.drain()
        thread.runAll()
        assertFalse(accepted)
    }

    @Test fun aJobQueuedWhileTheWorkerIsExitingStillRuns() {
        val thread = Executors.newSingleThreadExecutor()
        val queue = JobQueue(thread)
        val exiting = CountDownLatch(1)
        val release = CountDownLatch(1)
        val ran = CountDownLatch(1)
        // The first drain has found the queue empty but has not returned yet.
        queue.drain { exiting.countDown(); release.await() }
        assertTrue(exiting.await(5, TimeUnit.SECONDS))
        queue.submit({ ran.countDown() }) { queue.drain() }
        release.countDown()
        assertTrue(ran.await(5, TimeUnit.SECONDS))
        thread.shutdown()
    }

    @Test fun aCrashingOrInterruptedJobDoesNotStopTheNext() {
        val thread = Manual()
        val errors = ArrayList<Throwable>()
        val queue = JobQueue(thread, onError = { errors += it })
        var interrupted = true
        queue.submit({ Thread.currentThread().interrupt(); error("boom") }) {}
        queue.submit({ interrupted = Thread.currentThread().isInterrupted }) {}
        queue.drain()
        thread.runAll()
        assertEquals(1, errors.size)
        assertFalse(interrupted)
    }
}
