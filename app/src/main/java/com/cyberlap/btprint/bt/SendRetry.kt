package com.cyberlap.btprint.bt

import com.cyberlap.btprint.R
import com.cyberlap.btprint.print.PrintException
import java.io.IOException

/**
 * Decides when a failed transfer may be sent again. Printing an order twice is worse
 * than asking staff to retry, so the only automatic resend is over a reused link that
 * accepted nothing: it was already dead before this job.
 */
internal object SendRetry {
    /**
     * Runs [write] on [link]; it reports every byte the link accepted through its
     * second argument. Returns the link that carried the job.
     */
    @Throws(IOException::class)
    fun <L> send(
        link: L,
        reused: Boolean,
        reconnect: () -> L,
        write: (L, (Int) -> Unit) -> Unit,
        onFailure: (IOException) -> Unit = {},
    ): L {
        var written = 0
        try {
            write(link) { written += it }
            return link
        } catch (e: IOException) {
            onFailure(e)
            if (!reused || written > 0) throw PrintException(R.string.err_check_paper)
        }
        val fresh = reconnect()
        try {
            write(fresh) {}
        } catch (e: IOException) {
            onFailure(e)
            throw PrintException(R.string.err_check_paper)
        }
        return fresh
    }
}
