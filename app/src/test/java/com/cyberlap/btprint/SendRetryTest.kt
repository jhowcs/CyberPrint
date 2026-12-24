package com.cyberlap.btprint

import com.cyberlap.btprint.bt.SendRetry
import com.cyberlap.btprint.print.PrintException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.IOException

class SendRetryTest {
    /** Attempt n accepts `accepted[n]` bytes, then fails unless it is null (success). */
    private fun run(reused: Boolean, vararg accepted: Int?): Pair<Int, Int> {
        var attempts = 0
        var reconnects = 0
        SendRetry.send(
            link = 0,
            reused = reused,
            reconnect = { ++reconnects },
            write = { _, written ->
                val bytes = accepted[attempts++]
                if (bytes != null) {
                    if (bytes > 0) written(bytes)
                    throw IOException("link lost")
                }
            },
        )
        return attempts to reconnects
    }

    private fun checkPaper(block: () -> Unit) =
        assertEquals(R.string.err_check_paper, assertThrows(PrintException::class.java) { block() }.messageRes)

    @Test fun aSuccessfulSendRunsOnce() = assertEquals(1 to 0, run(reused = true, null))

    @Test fun aDeadReusedLinkThatTookNothingIsReplaced() = assertEquals(2 to 1, run(reused = true, 0, null))

    @Test fun nothingIsResentOnceBytesWereWritten() {
        checkPaper { run(reused = true, 1, null) }
        checkPaper { run(reused = true, 512, null) }
    }

    @Test fun aFreshLinkIsNeverRetried() = checkPaper { run(reused = false, 0, null) }

    @Test fun thereIsOnlyOneResend() = checkPaper { run(reused = true, 0, 0, null) }
}
