package com.minillm.keyboard.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.min

/**
 * Word suggestion strip. Shows up to five real candidates supplied by the
 * vocabulary engine; renders nothing when there are no candidates.
 */
@SuppressLint("ClickableViewAccessibility")
class SuggestionBarView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    interface Listener {
        fun onSuggestionSelected(index: Int)
    }

    var listener: Listener? = null

    private val suggestions = arrayOfNulls<String>(MAX_SUGGESTIONS)
    private var count = 0
    private var pressedIndex = -1
    private var colors: KeyboardColors = KeyboardTheme.LIGHT

    private val density = resources.displayMetrics.density
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
    private val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 1f }
    private val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    init {
        isClickable = true
    }

    fun applyTheme(theme: KeyboardColors) {
        colors = theme
        invalidate()
    }

    fun setSuggestions(list: List<String>) {
        val n = min(list.size, MAX_SUGGESTIONS)
        var changed = n != count
        for (i in 0 until n) {
            val value = list[i]
            if (suggestions[i] != value) {
                suggestions[i] = value
                changed = true
            }
        }
        for (i in n until count) suggestions[i] = null
        count = n
        if (pressedIndex >= n) pressedIndex = -1
        if (changed) invalidate()
    }

    fun clear() {
        if (count == 0) return
        for (i in 0 until count) suggestions[i] = null
        count = 0
        pressedIndex = -1
        invalidate()
    }

    private fun indexAt(x: Float): Int {
        if (count == 0 || width == 0) return -1
        val cell = width.toFloat() / count
        return (x / cell).toInt().coerceIn(0, count - 1)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (count == 0) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                pressedIndex = indexAt(event.x)
                invalidate()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val idx = indexAt(event.x)
                if (idx != pressedIndex) {
                    pressedIndex = idx
                    invalidate()
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                val idx = indexAt(event.x)
                val wasPressed = pressedIndex
                pressedIndex = -1
                invalidate()
                if (idx >= 0 && idx == wasPressed && idx < count) {
                    listener?.onSuggestionSelected(idx)
                    performClick()
                }
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                pressedIndex = -1
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(colors.barBackground)
        if (count == 0) return
        val cellW = width.toFloat() / count
        val pad = 8f * density
        val radius = 9f * density
        textPaint.textSize = min(16f * density, height * 0.4f)
        val fm = textPaint.fontMetrics
        val baseline = height * 0.5f - (fm.ascent + fm.descent) / 2f
        dividerPaint.color = colors.divider
        for (i in 0 until count) {
            val left = i * cellW
            if (i > 0) {
                val x = left
                canvas.drawLine(x, height * 0.28f, x, height * 0.72f, dividerPaint)
            }
            val text = suggestions[i] ?: continue
            if (i == pressedIndex) {
                highlightPaint.color = colors.keyPressed
                canvas.drawRoundRect(left + 3f * density, 4f * density, left + cellW - 3f * density, height - 4f * density, radius, radius, highlightPaint)
            }
            textPaint.color = colors.suggestionText
            val save = canvas.save()
            canvas.clipRect(left + pad * 0.5f, 0f, left + cellW - pad * 0.5f, height.toFloat())
            canvas.drawText(text, left + cellW * 0.5f, baseline, textPaint)
            canvas.restoreToCount(save)
        }
    }

    companion object {
        const val MAX_SUGGESTIONS = 5
    }
}
