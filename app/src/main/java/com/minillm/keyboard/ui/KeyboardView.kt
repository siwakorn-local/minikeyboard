package com.minillm.keyboard.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Custom-drawn key area. It owns hit testing, pressed feedback, long-press
 * alternate popups and backspace key-up notifications. All paints, paths and
 * key rectangles are reused between frames; onDraw performs no allocations in
 * steady state (except glyph shaping inside drawText).
 */
@SuppressLint("ClickableViewAccessibility")
class KeyboardView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    interface Listener {
        fun onKeyDown(key: Key)
        fun onKeyUp(key: Key)
        fun onKeyTap(key: Key)
        fun onAlternateChosen(alternate: String)
    }

    var listener: Listener? = null

    var longPressEnabled: Boolean = true
    var hapticEnabled: Boolean = true

    var mode: KeyboardMode = KeyboardMode.THAI
        private set
    var shiftState: ShiftState = ShiftState.OFF
        private set

    var enterLabel: String? = null
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    private var colors: KeyboardColors = KeyboardTheme.LIGHT
    private var layout: List<List<Key>> = KeyboardLayouts.THAI

    private val density = resources.displayMetrics.density
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop

    private val keyRects = ArrayList<Array<RectF>>(5)
    private var rowTops = FloatArray(0)
    private var rowHeights = FloatArray(0)

    // Paints (allocated once)
    private val keyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    }
    private val textMediumPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
    private val iconStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val popupShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0x33000000
    }
    private val iconFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val path = Path()
    private val popupRect = RectF()
    private val tmpRect = RectF()

    // Touch state
    private var pressedKey: Key? = null
    private var pressedRow = -1
    private var pressedCol = -1
    private var downX = 0f
    private var downY = 0f

    // Long-press popup state
    private var popupActive = false
    private var popupItems: Array<String>? = null
    private var popupCellW = 0f
    private var selectedAlt = 0

    private val handler = Handler(Looper.getMainLooper())
    private val longPressRunnable = Runnable { beginPopup() }

    init {
        isClickable = true
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    fun applyTheme(theme: KeyboardColors) {
        colors = theme
        invalidate()
    }

    /** Switch mode and/or shift state. Passing the same state is a cheap no-op. */
    fun setKeyboard(newMode: KeyboardMode, newShift: ShiftState) {
        val newLayout = KeyboardLayouts.layoutFor(newMode, newShift)
        if (newMode == mode && newShift == shiftState && newLayout === layout) {
            shiftState = newShift
            return
        }
        cancelPress()
        mode = newMode
        shiftState = newShift
        layout = newLayout
        rebuildGeometry()
        invalidate()
    }

    /** Cancel any in-flight press and hide the alternate popup. */
    fun cancelPress() {
        handler.removeCallbacks(longPressRunnable)
        val key = pressedKey
        if (key != null) {
            pressedKey = null
            listener?.onKeyUp(key)
        }
        pressedKey = null
        pressedRow = -1
        pressedCol = -1
        popupActive = false
        popupItems = null
        invalidate()
    }

    override fun onDetachedFromWindow() {
        handler.removeCallbacks(longPressRunnable)
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        rebuildGeometry()
    }

    private fun rebuildGeometry() {
        keyRects.clear()
        val rows = layout.size
        if (rows == 0 || width == 0 || height == 0) return
        val side = dp(4f)
        val vPad = dp(5f)
        val gap = dp(6f)
        val left = side
        val right = width - side
        val top = vPad
        val bottom = height - vPad
        val rowH = max(1f, (bottom - top - gap * (rows - 1)) / rows)
        if (rowTops.size != rows) {
            rowTops = FloatArray(rows)
            rowHeights = FloatArray(rows)
        }
        for (r in 0 until rows) {
            val row = layout[r]
            rowTops[r] = top + r * (rowH + gap)
            rowHeights[r] = rowH
            var totalWeight = 0f
            for (k in row) totalWeight += k.weight
            val usable = right - left - gap * (row.size - 1)
            val rects = Array(row.size) { RectF() }
            var x = left
            for (i in row.indices) {
                val w = usable * row[i].weight / totalWeight
                rects[i].set(x, rowTops[r], x + w, rowTops[r] + rowH)
                x += w + gap
            }
            keyRects.add(rects)
        }
    }

    private fun dp(value: Float): Float = value * density

    private fun findRow(x: Float, y: Float): Int {
        for (r in rowTops.indices) {
            if (y >= rowTops[r] && y <= rowTops[r] + rowHeights[r]) return r
        }
        return -1
    }

    private fun findCol(r: Int, x: Float): Int {
        if (r < 0 || r >= keyRects.size) return -1
        val rects = keyRects[r]
        for (c in rects.indices) {
            val rect = rects[c]
            if (x >= rect.left - dp(3f) && x <= rect.right + dp(3f)) return c
        }
        return -1
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!isEnabled) return false
        val x = event.x
        val y = event.y
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val r = findRow(x, y)
                if (r < 0) return false
                val c = findCol(r, x)
                if (c < 0) return false
                val key = layout[r][c]
                pressedKey = key
                pressedRow = r
                pressedCol = c
                downX = x
                downY = y
                popupActive = false
                popupItems = null
                parent?.requestDisallowInterceptTouchEvent(true)
                if (hapticEnabled) {
                    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                }
                listener?.onKeyDown(key)
                if (longPressEnabled && key.hasAlternates) {
                    handler.postDelayed(longPressRunnable, 320L)
                }
                invalidate()
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val key = pressedKey ?: return true
                if (popupActive) {
                    val items = popupItems ?: return true
                    val idx = ((x - popupRect.left) / popupCellW).toInt().coerceIn(0, items.size - 1)
                    if (idx != selectedAlt) {
                        selectedAlt = idx
                        invalidate()
                    }
                    return true
                }
                // Once the finger leaves the key, cancel the press (and any pending long press).
                val rect = keyRects.getOrNull(pressedRow)?.getOrNull(pressedCol)
                if (rect == null || !rect.contains(x, y)) {
                    if (abs(x - downX) > touchSlop || abs(y - downY) > touchSlop || rect == null) {
                        handler.removeCallbacks(longPressRunnable)
                        pressedKey = null
                        pressedRow = -1
                        pressedCol = -1
                        listener?.onKeyUp(key)
                        invalidate()
                    }
                }
                return true
            }

            MotionEvent.ACTION_UP -> {
                handler.removeCallbacks(longPressRunnable)
                val key = pressedKey
                val row = pressedRow
                val col = pressedCol
                if (popupActive) {
                    val items = popupItems
                    val idx = selectedAlt
                    popupActive = false
                    popupItems = null
                    pressedKey = null
                    pressedRow = -1
                    pressedCol = -1
                    if (key != null) listener?.onKeyUp(key)
                    if (items != null && idx in items.indices) {
                        listener?.onAlternateChosen(items[idx])
                    }
                    invalidate()
                    performClick()
                    return true
                }
                pressedKey = null
                pressedRow = -1
                pressedCol = -1
                if (key != null) {
                    listener?.onKeyUp(key)
                    val rect = keyRects.getOrNull(row)?.getOrNull(col)
                    if (rect != null && rect.contains(x, y)) {
                        listener?.onKeyTap(key)
                    }
                    invalidate()
                    performClick()
                    return true
                }
                invalidate()
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                cancelPress()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    private fun beginPopup() {
        val key = pressedKey ?: return
        val items = key.alternates ?: return
        if (items.size <= 1 || pressedRow < 0 || pressedRow >= keyRects.size) return
        val rect = keyRects[pressedRow].getOrNull(pressedCol) ?: return
        popupItems = items
        popupActive = true
        selectedAlt = 0
        layoutPopup(rect, items.size)
        if (hapticEnabled) performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        invalidate()
    }

    private fun layoutPopup(keyRect: RectF, count: Int) {
        val margin = dp(6f)
        val maxWidth = width - margin * 2
        val cellW = min(max(keyRect.width(), dp(48f)), maxWidth / count)
        val popupH = max(rowHeights.getOrElse(pressedRow) { dp(44f) } + dp(4f), dp(46f))
        val totalW = cellW * count
        var left = keyRect.centerX() - totalW / 2f
        left = left.coerceIn(margin, max(margin, width - margin - totalW))
        var top = keyRect.top - popupH - dp(8f)
        if (top < dp(4f)) top = dp(4f)
        popupRect.set(left, top, left + totalW, top + popupH)
        popupCellW = cellW
    }

    override fun onDraw(canvas: Canvas) {
        val rows = layout.size
        if (rows == 0 || keyRects.size != rows) return
        val pressed = if (popupActive) null else pressedKey
        for (r in 0 until rows) {
            val row = layout[r]
            val rects = keyRects[r]
            val rowH = rowHeights[r]
            for (c in row.indices) {
                val key = row[c]
                drawKey(canvas, key, rects[c], key === pressed, rowH)
            }
        }
        if (popupActive) drawPopup(canvas)
    }

    private fun keyColor(key: Key, pressed: Boolean): Int = when {
        key.type == KeyType.ENTER -> if (pressed) colors.keyAccentPressed else colors.keyAccent
        key.special -> if (pressed) colors.keySpecialPressed else colors.keySpecial
        else -> if (pressed) colors.keyPressed else colors.keyBackground
    }

    private fun drawKey(canvas: Canvas, key: Key, rect: RectF, pressed: Boolean, rowH: Float) {
        val radius = min(dp(11f), rect.height() * 0.24f)
        if (!key.special && key.type != KeyType.ENTER) {
            // Soft drop shadow under regular keys only (One UI look, no blur cost).
            shadowPaint.color = colors.keyShadow
            canvas.drawRoundRect(rect.left, rect.top + dp(1.2f), rect.right, rect.bottom + dp(1.2f), radius, radius, shadowPaint)
        } else if (key.type == KeyType.ENTER) {
            shadowPaint.color = if (pressed) 0x22000000 else 0x2A000000
            canvas.drawRoundRect(rect.left, rect.top + dp(1.2f), rect.right, rect.bottom + dp(1.2f), radius, radius, shadowPaint)
        }
        keyPaint.color = keyColor(key, pressed)
        canvas.drawRoundRect(rect, radius, radius, keyPaint)

        when (key.type) {
            KeyType.SHIFT -> drawShiftIcon(canvas, rect, rowH)
            KeyType.BACKSPACE -> drawBackspaceIcon(canvas, rect, rowH, colors.textPrimary)
            KeyType.ENTER -> {
                val label = enterLabel
                if (label.isNullOrEmpty()) {
                    drawEnterIcon(canvas, rect, rowH, colors.textAccent)
                } else {
                    drawLabel(canvas, label, rect, rowH, true, colors.textAccent)
                }
            }
            KeyType.SPACE -> drawLabel(canvas, key.label, rect, rowH * 0.72f, true, if (pressed) colors.textPrimary else colors.textSecondary)
            KeyType.LANGUAGE -> {
                val text = if (mode == KeyboardMode.THAI) "ไทย" else "EN"
                drawLabel(canvas, text, rect, rowH * 0.74f, true, if (pressed) colors.toolbarActive else colors.textPrimary)
            }
            KeyType.NUMBERS, KeyType.SYMBOLS, KeyType.LETTERS ->
                drawLabel(canvas, key.label, rect, rowH * 0.74f, true, if (pressed) colors.toolbarActive else colors.textPrimary)
            KeyType.CHARACTER -> drawLabel(canvas, key.label, rect, rowH, false, colors.textPrimary)
        }
    }

    private fun drawLabel(canvas: Canvas, text: String, rect: RectF, rowH: Float, small: Boolean, color: Int) {
        val paint = if (small) textMediumPaint else textPaint
        paint.color = color
        paint.textSize = if (small) rowH * 0.27f else rowH * 0.38f
        val fm = paint.fontMetrics
        val baseline = rect.centerY() - (fm.ascent + fm.descent) / 2f
        canvas.drawText(text, rect.centerX(), baseline, paint)
    }

    private fun drawShiftIcon(canvas: Canvas, rect: RectF, rowH: Float) {
        val active = shiftState != ShiftState.OFF
        val color = if (active) colors.toolbarActive else colors.textPrimary
        iconFill.color = color
        val cx = rect.centerX()
        val cy = rect.centerY() - dp(1f)
        val s = rowH * 0.2f
        path.reset()
        path.moveTo(cx, cy - s)
        path.lineTo(cx + s, cy + s * 0.08f)
        path.lineTo(cx + s * 0.42f, cy + s * 0.08f)
        path.lineTo(cx + s * 0.42f, cy + s)
        path.lineTo(cx - s * 0.42f, cy + s)
        path.lineTo(cx - s * 0.42f, cy + s * 0.08f)
        path.lineTo(cx - s, cy + s * 0.08f)
        path.close()
        canvas.drawPath(path, iconFill)
        if (shiftState == ShiftState.LOCKED) {
            iconFill.color = colors.toolbarActive
            canvas.drawRoundRect(cx - s * 0.7f, cy + s + dp(3.5f), cx + s * 0.7f, cy + s + dp(5.6f), dp(1f), dp(1f), iconFill)
        }
    }

    private fun drawBackspaceIcon(canvas: Canvas, rect: RectF, rowH: Float, color: Int) {
        iconStroke.color = color
        iconStroke.strokeWidth = max(dp(1.8f), rowH * 0.035f)
        val cx = rect.centerX()
        val cy = rect.centerY()
        val s = rowH * 0.2f
        path.reset()
        path.moveTo(cx - s * 1.55f, cy)
        path.lineTo(cx - s * 0.6f, cy - s * 0.9f)
        path.lineTo(cx + s * 1.35f, cy - s * 0.9f)
        path.quadTo(cx + s * 1.65f, cy - s * 0.9f, cx + s * 1.65f, cy - s * 0.58f)
        path.lineTo(cx + s * 1.65f, cy + s * 0.58f)
        path.quadTo(cx + s * 1.65f, cy + s * 0.9f, cx + s * 1.35f, cy + s * 0.9f)
        path.lineTo(cx - s * 0.6f, cy + s * 0.9f)
        path.close()
        canvas.drawPath(path, iconStroke)
        path.reset()
        path.moveTo(cx - s * 0.15f, cy - s * 0.36f)
        path.lineTo(cx + s * 0.55f, cy + s * 0.36f)
        path.moveTo(cx + s * 0.55f, cy - s * 0.36f)
        path.lineTo(cx - s * 0.15f, cy + s * 0.36f)
        canvas.drawPath(path, iconStroke)
    }

    private fun drawEnterIcon(canvas: Canvas, rect: RectF, rowH: Float, color: Int) {
        iconStroke.color = color
        iconStroke.strokeWidth = max(dp(2f), rowH * 0.04f)
        val cx = rect.centerX()
        val cy = rect.centerY()
        val s = rowH * 0.21f
        path.reset()
        path.moveTo(cx + s * 1.25f, cy - s * 0.72f)
        path.lineTo(cx + s * 1.25f, cy + s * 0.15f)
        path.lineTo(cx - s * 1.05f, cy + s * 0.15f)
        path.moveTo(cx - s * 0.5f, cy - s * 0.4f)
        path.lineTo(cx - s * 1.08f, cy + s * 0.15f)
        path.lineTo(cx - s * 0.5f, cy + s * 0.7f)
        canvas.drawPath(path, iconStroke)
    }

    private fun drawPopup(canvas: Canvas) {
        val items = popupItems ?: return
        val radius = dp(13f)
        canvas.drawRoundRect(popupRect.left, popupRect.top + dp(2f), popupRect.right, popupRect.bottom + dp(2f), radius, radius, popupShadowPaint)
        keyPaint.color = colors.popupBackground
        canvas.drawRoundRect(popupRect, radius, radius, keyPaint)

        textPaint.textSize = popupRect.height() * 0.4f
        val fm = textPaint.fontMetrics
        val baseline = popupRect.centerY() - (fm.ascent + fm.descent) / 2f
        for (i in items.indices) {
            val left = popupRect.left + i * popupCellW
            tmpRect.set(left + dp(3f), popupRect.top + dp(3f), left + popupCellW - dp(3f), popupRect.bottom - dp(3f))
            val selected = i == selectedAlt
            if (selected) {
                keyPaint.color = colors.popupSelected
                canvas.drawRoundRect(tmpRect, dp(10f), dp(10f), keyPaint)
            }
            textPaint.color = if (selected) colors.textAccent else colors.textPrimary
            canvas.drawText(items[i], tmpRect.centerX(), baseline, textPaint)
        }
    }
}
