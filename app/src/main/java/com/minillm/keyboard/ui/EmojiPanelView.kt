package com.minillm.keyboard.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import kotlin.math.max
import kotlin.math.min

/**
 * Full keyboard-height emoji picker: 4 pages x 32 emoji with page navigation,
 * a backspace action and a key to return to the letter layout.
 */
@SuppressLint("ClickableViewAccessibility")
class EmojiPanelView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    interface Listener {
        fun onEmojiSelected(emoji: String)
        fun onEmojiBackspace()
        fun onEmojiBackToLetters()
    }

    var listener: Listener? = null

    private var colors: KeyboardColors = KeyboardTheme.LIGHT
    private var page = 0
    private var pressedGrid = -1
    private var pressedBottom = -1

    private val density = resources.displayMetrics.density
    private val cellPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val emojiPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
    private val iconStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val path = Path()
    private val tmp = RectF()

    private var cellW = 0f
    private var cellH = 0f
    private var gridLeft = 0f
    private var gridTop = 0f
    private var bottomTop = 0f
    private var bottomCellW = 0f

    init {
        isClickable = true
    }

    fun applyTheme(theme: KeyboardColors) {
        colors = theme
        invalidate()
    }

    fun reset() {
        page = 0
        pressedGrid = -1
        pressedBottom = -1
        invalidate()
    }

    private fun dp(v: Float) = v * density

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val gap = dp(5f)
        val side = dp(4f)
        bottomCellW = w / 5f
        bottomTop = h - dp(46f)
        gridLeft = side
        gridTop = dp(5f)
        val gridW = w - side * 2
        val gridH = bottomTop - gridTop - dp(6f)
        cellW = (gridW - gap * (COLS - 1)) / COLS
        cellH = (gridH - gap * (ROWS - 1)) / ROWS
    }

    private fun emojiIndexAt(x: Float, y: Float): Int {
        if (cellW <= 0f || cellH <= 0f) return -1
        val r = ((y - gridTop) / (cellH + dp(5f))).toInt()
        val c = ((x - gridLeft) / (cellW + dp(5f))).toInt()
        if (r !in 0 until ROWS || c !in 0 until COLS) return -1
        val left = gridLeft + c * (cellW + dp(5f))
        val top = gridTop + r * (cellH + dp(5f))
        if (x < left || x > left + cellW || y < top || y > top + cellH) return -1
        return r * COLS + c
    }

    private fun bottomIndexAt(x: Float, y: Float): Int {
        if (y < bottomTop) return -1
        return (x / bottomCellW).toInt().coerceIn(0, 4)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val x = event.x
        val y = event.y
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                pressedGrid = emojiIndexAt(x, y)
                pressedBottom = if (pressedGrid < 0) bottomIndexAt(x, y) else -1
                invalidate()
                return pressedGrid >= 0 || pressedBottom >= 0
            }
            MotionEvent.ACTION_MOVE -> {
                val g = emojiIndexAt(x, y)
                val b = if (g < 0) bottomIndexAt(x, y) else -1
                if (g != pressedGrid || b != pressedBottom) {
                    pressedGrid = g
                    pressedBottom = b
                    invalidate()
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                val g = pressedGrid
                val b = pressedBottom
                pressedGrid = -1
                pressedBottom = -1
                invalidate()
                if (g >= 0 && g == emojiIndexAt(x, y)) {
                    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    listener?.onEmojiSelected(PAGES[page][g])
                    performClick()
                } else if (b >= 0 && b == bottomIndexAt(x, y)) {
                    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    when (b) {
                        0 -> listener?.onEmojiBackToLetters()
                        1 -> {
                            page = (page + PAGES.size - 1) % PAGES.size
                            invalidate()
                        }
                        2 -> Unit
                        3 -> {
                            page = (page + 1) % PAGES.size
                            invalidate()
                        }
                        4 -> listener?.onEmojiBackspace()
                    }
                    performClick()
                }
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                pressedGrid = -1
                pressedBottom = -1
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
        if (cellW <= 0f) return
        val gap = dp(5f)
        val radius = dp(10f)
        val items = PAGES[page]
        emojiPaint.textSize = min(cellW, cellH) * 0.56f
        val fm = emojiPaint.fontMetrics
        for (i in 0 until ROWS * COLS) {
            val r = i / COLS
            val c = i % COLS
            val left = gridLeft + c * (cellW + gap)
            val top = gridTop + r * (cellH + gap)
            tmp.set(left, top, left + cellW, top + cellH)
            val pressed = i == pressedGrid
            cellPaint.color = if (pressed) colors.keyPressed else colors.keyBackground
            canvas.drawRoundRect(tmp, radius, radius, cellPaint)
            val baseline = tmp.centerY() - (fm.ascent + fm.descent) / 2f
            canvas.drawText(items[i], tmp.centerX(), baseline, emojiPaint)
        }

        // Bottom navigation row: letters | prev | page | next | backspace
        val barH = max(dp(38f), height * 0.12f)
        val barTop = bottomTop + dp(4f)
        val barBottom = barTop + barH
        for (i in 0 until 5) {
            val left = i * bottomCellW + dp(3f)
            val right = (i + 1) * bottomCellW - dp(3f)
            tmp.set(left, barTop, right, barBottom)
            val pressed = i == pressedBottom
            val special = i != 2
            cellPaint.color = when {
                !special -> colors.background
                pressed -> colors.keySpecialPressed
                else -> colors.keySpecial
            }
            if (special) canvas.drawRoundRect(tmp, radius, radius, cellPaint)
            val cx = tmp.centerX()
            val cy = tmp.centerY()
            when (i) {
                0 -> {
                    labelPaint.color = if (pressed) colors.toolbarActive else colors.textPrimary
                    labelPaint.textSize = barH * 0.4f
                    val lfm = labelPaint.fontMetrics
                    canvas.drawText("กข", cx, cy - (lfm.ascent + lfm.descent) / 2f, labelPaint)
                }
                1, 3 -> {
                    iconStroke.color = colors.toolbarIcon
                    iconStroke.strokeWidth = max(dp(2f), barH * 0.06f)
                    val s = barH * 0.16f
                    val dir = if (i == 1) -1f else 1f
                    path.reset()
                    path.moveTo(cx - dir * s * 0.5f, cy - s)
                    path.lineTo(cx + dir * s * 0.6f, cy)
                    path.lineTo(cx - dir * s * 0.5f, cy + s)
                    canvas.drawPath(path, iconStroke)
                }
                2 -> {
                    labelPaint.color = colors.textSecondary
                    labelPaint.textSize = barH * 0.34f
                    val lfm = labelPaint.fontMetrics
                    canvas.drawText("${page + 1}/${PAGES.size}", cx, cy - (lfm.ascent + lfm.descent) / 2f, labelPaint)
                }
                4 -> {
                    val color = if (pressed) colors.toolbarActive else colors.textPrimary
                    iconStroke.color = color
                    iconStroke.strokeWidth = max(dp(1.8f), barH * 0.055f)
                    val s = barH * 0.19f
                    path.reset()
                    path.moveTo(cx - s * 1.5f, cy)
                    path.lineTo(cx - s * 0.6f, cy - s * 0.9f)
                    path.lineTo(cx + s * 1.3f, cy - s * 0.9f)
                    path.lineTo(cx + s * 1.3f, cy + s * 0.9f)
                    path.lineTo(cx - s * 0.6f, cy + s * 0.9f)
                    path.close()
                    canvas.drawPath(path, iconStroke)
                    path.reset()
                    path.moveTo(cx - s * 0.1f, cy - s * 0.35f)
                    path.lineTo(cx + s * 0.55f, cy + s * 0.35f)
                    path.moveTo(cx + s * 0.55f, cy - s * 0.35f)
                    path.lineTo(cx - s * 0.1f, cy + s * 0.35f)
                    canvas.drawPath(path, iconStroke)
                }
            }
        }
    }

    companion object {
        private const val COLS = 8
        private const val ROWS = 4

        private val PAGES: Array<Array<String>> = arrayOf(
            arrayOf(
                "😀", "😃", "😄", "😁", "😆", "😅", "😂", "🤣",
                "😊", "😇", "🙂", "🙃", "😉", "😌", "😍", "🥰",
                "😘", "😗", "😙", "😚", "😋", "😛", "😝", "😜",
                "🤪", "🤨", "🧐", "🤓", "😎", "🤩", "🥳", "😏"
            ),
            arrayOf(
                "😒", "😞", "😔", "😟", "😕", "🙁", "☹️", "😣",
                "😖", "😫", "😩", "🥺", "😢", "😭", "😤", "😠",
                "😡", "🤯", "😳", "🥵", "🥶", "😱", "😨", "😰",
                "😥", "😓", "🤗", "🤔", "🤭", "🤫", "🤥", "😶"
            ),
            arrayOf(
                "👍", "👎", "👌", "✌️", "🤞", "🤟", "🤘", "🤙",
                "👈", "👉", "👆", "👇", "☝️", "✋", "🤚", "🖐️",
                "🖖", "👋", "🤝", "🙏", "💪", "👏", "🙌", "👐",
                "🤲", "💅", "💖", "💗", "💓", "💞", "💕", "❤️"
            ),
            arrayOf(
                "🔥", "✨", "⭐", "🌟", "💡", "✅", "❌", "⚡",
                "🎉", "🎊", "🎁", "🎂", "☕", "🍕", "🍔", "🍜",
                "🍎", "🌸", "🌺", "🌈", "☀️", "🌙", "☁️", "❄️",
                "🚗", "✈️", "🏠", "📱", "💻", "📷", "🎵", "💙"
            )
        )
    }
}
