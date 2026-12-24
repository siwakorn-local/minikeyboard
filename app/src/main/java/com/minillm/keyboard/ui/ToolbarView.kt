package com.minillm.keyboard.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View

enum class ToolbarAction { SETTINGS, CLIPBOARD, EMOJI, HIDE }

/**
 * Top toolbar with four actions: settings, clipboard, emoji and hide keyboard.
 * Icons are drawn with Canvas paths (no bitmaps, no vector inflation cost).
 */
@SuppressLint("ClickableViewAccessibility")
class ToolbarView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    interface Listener {
        fun onToolbarAction(action: ToolbarAction)
    }

    var listener: Listener? = null

    var activeAction: ToolbarAction? = null
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    private val actions = arrayOf(
        ToolbarAction.SETTINGS, ToolbarAction.CLIPBOARD, ToolbarAction.EMOJI, ToolbarAction.HIDE
    )
    private var pressedIndex = -1
    private var colors: KeyboardColors = KeyboardTheme.LIGHT

    private val density = resources.displayMetrics.density
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val path = Path()
    private val oval = RectF()

    init {
        isClickable = true
    }

    fun applyTheme(theme: KeyboardColors) {
        colors = theme
        invalidate()
    }

    private fun cellWidth(): Float = if (width <= 0) 0f else minOf(56f * density, width / 4f)

    private fun startX(): Float = width - cellWidth() * actions.size - 4f * density

    private fun indexAt(x: Float): Int {
        if (width == 0) return -1
        val cw = cellWidth()
        val start = startX()
        if (x < start - 8f * density) return -1
        val idx = ((x - start) / cw).toInt()
        return if (idx in actions.indices) idx else -1
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                pressedIndex = indexAt(event.x)
                invalidate()
                return pressedIndex >= 0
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
                val was = pressedIndex
                pressedIndex = -1
                invalidate()
                if (idx >= 0 && idx == was) {
                    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    listener?.onToolbarAction(actions[idx])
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
        val cw = cellWidth()
        val start = startX()
        val cy = height * 0.5f
        val unit = 15f * density
        for (i in actions.indices) {
            val cx = start + cw * (i + 0.5f)
            val active = actions[i] == activeAction
            val pressed = i == pressedIndex
            if (active || pressed) {
                fill.color = if (active) colors.keyPressed else colors.keyPressed
                canvas.drawCircle(cx, cy, 19f * density, fill)
            }
            val color = if (active || pressed) colors.toolbarActive else colors.toolbarIcon
            when (actions[i]) {
                ToolbarAction.SETTINGS -> drawGear(canvas, cx, cy, unit, color)
                ToolbarAction.CLIPBOARD -> drawClipboard(canvas, cx, cy, unit, color)
                ToolbarAction.EMOJI -> drawEmoji(canvas, cx, cy, unit, color)
                ToolbarAction.HIDE -> drawHide(canvas, cx, cy, unit, color)
            }
        }
    }

    private fun drawGear(canvas: Canvas, cx: Float, cy: Float, u: Float, color: Int) {
        stroke.color = color
        stroke.strokeWidth = 2f * density
        canvas.drawCircle(cx, cy, u * 0.58f, stroke)
        stroke.strokeWidth = 2.6f * density
        for (k in 0 until 8) {
            val angle = Math.toRadians((k * 45).toDouble())
            val cos = Math.cos(angle).toFloat()
            val sin = Math.sin(angle).toFloat()
            canvas.drawLine(cx + cos * u * 0.84f, cy + sin * u * 0.84f, cx + cos * u * 1.2f, cy + sin * u * 1.2f, stroke)
        }
        fill.color = color
        canvas.drawCircle(cx, cy, u * 0.22f, fill)
    }

    private fun drawClipboard(canvas: Canvas, cx: Float, cy: Float, u: Float, color: Int) {
        stroke.color = color
        stroke.strokeWidth = 2f * density
        oval.set(cx - u * 0.72f, cy - u * 0.55f, cx + u * 0.72f, cy + u * 1.05f)
        canvas.drawRoundRect(oval, u * 0.28f, u * 0.28f, stroke)
        fill.color = color
        oval.set(cx - u * 0.42f, cy - u * 0.95f, cx + u * 0.42f, cy - u * 0.45f)
        canvas.drawRoundRect(oval, u * 0.2f, u * 0.2f, fill)
        stroke.strokeWidth = 1.8f * density
        canvas.drawLine(cx - u * 0.36f, cy + u * 0.1f, cx + u * 0.36f, cy + u * 0.1f, stroke)
        canvas.drawLine(cx - u * 0.36f, cy + u * 0.5f, cx + u * 0.36f, cy + u * 0.5f, stroke)
    }

    private fun drawEmoji(canvas: Canvas, cx: Float, cy: Float, u: Float, color: Int) {
        stroke.color = color
        stroke.strokeWidth = 2f * density
        canvas.drawCircle(cx, cy, u, stroke)
        fill.color = color
        canvas.drawCircle(cx - u * 0.36f, cy - u * 0.2f, u * 0.14f, fill)
        canvas.drawCircle(cx + u * 0.36f, cy - u * 0.2f, u * 0.14f, fill)
        oval.set(cx - u * 0.52f, cy - u * 0.36f, cx + u * 0.52f, cy + u * 0.56f)
        canvas.drawArc(oval, 22f, 136f, false, stroke)
    }

    private fun drawHide(canvas: Canvas, cx: Float, cy: Float, u: Float, color: Int) {
        stroke.color = color
        stroke.strokeWidth = 2f * density
        oval.set(cx - u * 1.05f, cy - u * 0.95f, cx + u * 1.05f, cy + u * 0.35f)
        canvas.drawRoundRect(oval, u * 0.3f, u * 0.3f, stroke)
        fill.color = color
        canvas.drawCircle(cx - u * 0.55f, cy - u * 0.42f, u * 0.12f, fill)
        canvas.drawCircle(cx, cy - u * 0.42f, u * 0.12f, fill)
        canvas.drawCircle(cx + u * 0.55f, cy - u * 0.42f, u * 0.12f, fill)
        stroke.strokeWidth = 2f * density
        canvas.drawLine(cx - u * 0.42f, cy - u * 0.08f, cx + u * 0.42f, cy - u * 0.08f, stroke)
        path.reset()
        path.moveTo(cx - u * 0.45f, cy + u * 0.72f)
        path.lineTo(cx, cy + u * 1.12f)
        path.lineTo(cx + u * 0.45f, cy + u * 0.72f)
        canvas.drawPath(path, stroke)
    }
}
