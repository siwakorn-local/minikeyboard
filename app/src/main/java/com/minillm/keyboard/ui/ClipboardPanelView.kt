package com.minillm.keyboard.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import kotlin.math.max
import kotlin.math.min

/**
 * Clipboard panel shown in place of the keys. Lists recent clipboard entries
 * as tappable cards; tapping a card pastes it into the editor.
 */
@SuppressLint("ClickableViewAccessibility")
class ClipboardPanelView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    interface Listener {
        fun onClipboardPaste(text: String)
        fun onClipboardBack()
        fun onClipboardClear()
    }

    var listener: Listener? = null

    private var colors: KeyboardColors = KeyboardTheme.LIGHT
    private val items = ArrayList<String>(6)
    private val previews = ArrayList<String>(6)
    private var pressedItem = -1
    private var pressedButton = -1 // 0 = back, 1 = clear

    private val density = resources.displayMetrics.density
    private val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    }
    private val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        textAlign = Paint.Align.CENTER
    }
    private val buttonPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val tmp = RectF()

    private var backRect = RectF()
    private var clearRect = RectF()
    private var cardsTop = 0f
    private var cardH = 0f
    private var visibleCount = 0
    private var bottomTop = 0f
    private val cardRects = ArrayList<RectF>(6)

    init {
        isClickable = true
    }

    fun applyTheme(theme: KeyboardColors) {
        colors = theme
        invalidate()
    }

    fun setItems(list: List<String>) {
        items.clear()
        previews.clear()
        for (item in list) {
            if (items.size >= MAX_VISIBLE) break
            items.add(item)
            previews.add(item.replace('\n', ' ').replace('\r', ' '))
        }
        pressedItem = -1
        pressedButton = -1
        rebuildCards()
        invalidate()
    }

    private fun dp(v: Float) = v * density

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        rebuildCards()
    }

    private fun rebuildCards() {
        cardRects.clear()
        if (width == 0 || height == 0) return
        val side = dp(12f)
        val gap = dp(6f)
        cardH = dp(52f)
        val bottomH = dp(44f)
        bottomTop = height - bottomH - dp(4f)
        cardsTop = dp(38f)
        val buttonGap = dp(8f)
        val buttonW = min(dp(140f), (width - side * 2 - buttonGap) / 2f)
        val buttonTop = bottomTop + dp(5f)
        backRect.set(side, buttonTop, side + buttonW, buttonTop + bottomH - dp(10f))
        clearRect.set(width - side - buttonW, buttonTop, width - side, buttonTop + bottomH - dp(10f))
        val available = bottomTop - cardsTop - dp(6f)
        val fit = ((available + gap) / (cardH + gap)).toInt()
        visibleCount = fit.coerceIn(0, min(items.size, MAX_VISIBLE))
        for (i in 0 until visibleCount) {
            val top = cardsTop + i * (cardH + gap)
            cardRects.add(RectF(side, top, width - side, top + cardH))
        }
    }

    private fun itemAt(x: Float, y: Float): Int {
        for (i in cardRects.indices) {
            if (cardRects[i].contains(x, y)) return i
        }
        return -1
    }

    private fun buttonAt(x: Float, y: Float): Int {
        if (backRect.contains(x, y)) return 0
        if (clearRect.contains(x, y)) return 1
        return -1
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val x = event.x
        val y = event.y
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                pressedButton = buttonAt(x, y)
                pressedItem = if (pressedButton < 0) itemAt(x, y) else -1
                invalidate()
                return pressedButton >= 0 || pressedItem >= 0
            }
            MotionEvent.ACTION_MOVE -> {
                val b = buttonAt(x, y)
                val i = if (b < 0) itemAt(x, y) else -1
                if (b != pressedButton || i != pressedItem) {
                    pressedButton = b
                    pressedItem = i
                    invalidate()
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                val b = pressedButton
                val i = pressedItem
                pressedButton = -1
                pressedItem = -1
                invalidate()
                if (b >= 0 && b == buttonAt(x, y)) {
                    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    if (b == 0) listener?.onClipboardBack() else listener?.onClipboardClear()
                    performClick()
                } else if (i >= 0 && i == itemAt(x, y) && i < items.size) {
                    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    listener?.onClipboardPaste(items[i])
                    performClick()
                }
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                pressedButton = -1
                pressedItem = -1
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
        canvas.drawColor(colors.background)
        val side = dp(14f)

        // Header
        titlePaint.color = colors.textPrimary
        titlePaint.textSize = dp(16f)
        val titleBaseline = dp(26f)
        canvas.drawText("Clipboard", side, titleBaseline, titlePaint)
        if (items.isNotEmpty()) {
            bodyPaint.color = colors.textSecondary
            bodyPaint.textSize = dp(12f)
            bodyPaint.textAlign = Paint.Align.RIGHT
            canvas.drawText("${items.size} item" + (if (items.size == 1) "" else "s") + "  ·  tap to paste", width - side, titleBaseline, bodyPaint)
            bodyPaint.textAlign = Paint.Align.LEFT
        }

        if (items.isEmpty() || visibleCount == 0) {
            hintPaint.color = colors.textSecondary
            hintPaint.textSize = dp(14f)
            val cy = (dp(40f) + bottomTop) / 2f
            canvas.drawText("No clipboard items yet", width / 2f, cy - dp(4f), hintPaint)
            hintPaint.textSize = dp(12.5f)
            canvas.drawText("Copy text in any app, then open Clipboard again", width / 2f, cy + dp(18f), hintPaint)
        } else {
            val radius = dp(13f)
            bodyPaint.textSize = dp(15f)
            val fm = bodyPaint.fontMetrics
            for (i in 0 until visibleCount) {
                val r = cardRects[i]
                fill.color = if (i == pressedItem) colors.cardPressed else colors.cardBackground
                canvas.drawRoundRect(r, radius, radius, fill)
                bodyPaint.color = colors.textPrimary
                val baseline = r.centerY() - (fm.ascent + fm.descent) / 2f
                val save = canvas.save()
                canvas.clipRect(r.left + dp(14f), r.top, r.right - dp(14f), r.bottom)
                canvas.drawText(previews[i], r.left + dp(14f), baseline, bodyPaint)
                canvas.restoreToCount(save)
            }
        }

        drawButton(canvas, backRect, "Back", pressedButton == 0)
        drawButton(canvas, clearRect, "Clear history", pressedButton == 1)
    }

    private fun drawButton(canvas: Canvas, rect: RectF, label: String, pressed: Boolean) {
        val radius = dp(11f)
        fill.color = if (pressed) colors.keySpecialPressed else colors.keySpecial
        canvas.drawRoundRect(rect, radius, radius, fill)
        buttonPaint.color = if (pressed) colors.toolbarActive else colors.textPrimary
        buttonPaint.textSize = max(dp(12f), rect.height() * 0.36f)
        val fm = buttonPaint.fontMetrics
        canvas.drawText(label, rect.centerX(), rect.centerY() - (fm.ascent + fm.descent) / 2f, buttonPaint)
    }

    companion object {
        private const val MAX_VISIBLE = 6
    }
}
