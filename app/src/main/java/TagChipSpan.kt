package com.example.nursync
import android.graphics.Color
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.text.style.ReplacementSpan

class TagChipSpan(
    private val bgColor: Int,
    private val textColor: Int,
    private val radius: Float,
    private val paddingH: Float,
    private val paddingV: Float
) : ReplacementSpan() {

    override fun getSize(
        paint: Paint,
        text: CharSequence,
        start: Int,
        end: Int,
        fm: Paint.FontMetricsInt?
    ): Int {
        val textWidth = paint.measureText(text, start, end)
        return (textWidth + 2 * paddingH).toInt()
    }

    override fun draw(
        canvas: Canvas,
        text: CharSequence,
        start: Int,
        end: Int,
        x: Float,
        top: Int,
        y: Int,
        bottom: Int,
        paint: Paint
    ) {
        val originalColor = paint.color
        val textWidth = paint.measureText(text, start, end)

        val fm = paint.fontMetrics
        val rect = RectF(
            x,
            y + fm.ascent - paddingV,
            x + textWidth + 2 * paddingH,
            y + fm.descent + paddingV
        )

        // background
        paint.color = bgColor
        canvas.drawRoundRect(rect, radius, radius, paint)

        // text
        paint.color = textColor
        canvas.drawText(text, start, end, x + paddingH, y.toFloat(), paint)

        paint.color = originalColor
    }
}
