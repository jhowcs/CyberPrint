package com.cyberlap.btprint.text

/** Lays out the test receipt in a fixed number of monospace columns. */
object TestReceipt {
    fun columns(paperMm: Int) = if (paperMm <= 58) 28 else 40

    fun center(text: String, cols: Int): String = " ".repeat(maxOf(0, (cols - text.length) / 2)) + text

    /** Name on the left, price flush right; a long name is cut, never the price. */
    fun row(left: String, right: String, cols: Int): String {
        val name = left.take(maxOf(0, cols - right.length - 1))
        return name + " ".repeat(maxOf(1, cols - name.length - right.length)) + right
    }

    fun rule(cols: Int) = "-".repeat(cols)
}
