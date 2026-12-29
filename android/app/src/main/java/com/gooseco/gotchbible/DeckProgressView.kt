package com.gooseco.gotchbible

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import kotlin.math.ceil
import kotlin.math.min

/**
 * One dot per card in the deck, in rows of 26: filled dots are the cards
 * reached so far. Sits on the suit-coloured workout screen, so it draws in
 * white and translucent white.
 */
class DeckProgressView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {

    var total = 52
        set(value) { field = value; requestLayout(); invalidate() }
    var filled = 0
        set(value) { field = value; invalidate() }

    private val perRow = 26
    private val density = resources.displayMetrics.density
    private val gap = 3 * density
    private val on = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val off = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x4DFFFFFF }

    private fun rows() = ceil(total / perRow.toDouble()).toInt().coerceAtLeast(1)

    private fun dotSize(width: Int) =
        min(10 * density, (width - paddingLeft - paddingRight - gap * (perRow - 1)) / perRow)

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val dot = dotSize(width)
        val height = (rows() * dot + (rows() - 1) * gap).toInt() + paddingTop + paddingBottom
        setMeasuredDimension(width, resolveSize(height, heightMeasureSpec))
    }

    override fun onDraw(canvas: Canvas) {
        val dot = dotSize(width)
        val r = dot / 2
        for (i in 0 until total) {
            val x = paddingLeft + (i % perRow) * (dot + gap) + r
            val y = paddingTop + (i / perRow) * (dot + gap) + r
            canvas.drawCircle(x, y, r, if (i < filled) on else off)
        }
    }
}
