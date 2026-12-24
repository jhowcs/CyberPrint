package com.cyberlap.btprint.print

import java.util.concurrent.Executor

/**
 * Print jobs waiting for the single printer thread. A job leaves the queue exactly
 * once, so it can never run twice, and at most [capacity] jobs are unfinished.
 *
 * [executor] must run tasks one at a time, in order. Every [drain] is a new task, so
 * a job added while an earlier drain is finishing is picked up, not stranded.
 */
class JobQueue(
    private val executor: Executor,
    private val capacity: Int = MAX_JOBS,
    private val onError: (Throwable) -> Unit = {},
) {
    companion object { const val MAX_JOBS = 8 }

    private val waiting = ArrayDeque<Runnable>()
    private var running = 0

    val hasWaiting: Boolean @Synchronized get() = waiting.isNotEmpty()
    val isBusy: Boolean @Synchronized get() = running > 0 || waiting.isNotEmpty()

    /**
     * Queues [job] and asks [startRunner] to get it drained. If that throws, the job
     * runs without it. Returns false, leaving the job untouched, when the queue is full.
     */
    fun submit(job: Runnable, startRunner: () -> Unit): Boolean {
        synchronized(this) {
            if (waiting.size + running >= capacity) return false
            waiting.addLast(job)
        }
        try {
            startRunner()
        } catch (e: Exception) {
            onError(e)
            runIfStillWaiting(job)
        }
        return true
    }

    fun drain(onIdle: () -> Unit = {}) {
        executor.execute {
            while (true) run(take() ?: break)
            onIdle()
        }
    }

    private fun runIfStillWaiting(job: Runnable) {
        synchronized(this) {
            if (!waiting.remove(job)) return
            running++
        }
        executor.execute { run(job) }
    }

    @Synchronized
    private fun take(): Runnable? = waiting.removeFirstOrNull()?.also { running++ }

    private fun run(job: Runnable) {
        try {
            job.run()
        } catch (t: Throwable) {
            onError(t)
        } finally {
            // A cancelled job must not leave the shared thread interrupted for the next one.
            Thread.interrupted()
            synchronized(this) { running-- }
        }
    }
}
