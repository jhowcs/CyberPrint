package com.cyberlap.btprint.text

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint

/** Renders receipt text to a bitmap with Android fonts, so accents print on any firmware. */
object TextRenderer {
    /** [cols] monospace characters fill the paper width. */
    fun render(text: String, dots: Int, cols: Int, padding: Int = 8): Bitmap {
        val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            typeface = Typeface.MONOSPACE
            textSize = 100f
        }
        val width = dots - padding * 2
        paint.textSize = 100f * width / (paint.measureText("0") * cols) * 0.99f
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setIncludePad(true)
            .setLineSpacing(2f, 1.05f)
            .build()
        val bmp = Bitmap.createBitmap(dots, layout.height + padding * 2, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.WHITE)
        c.translate(padding.toFloat(), padding.toFloat())
        layout.draw(c)
        return bmp
    }
}
