package app.olauncher.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.util.TypedValue
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import app.olauncher.R
import app.olauncher.helper.dpToPx
import app.olauncher.helper.getColorFromAttr
import kotlin.math.ceil
import kotlin.math.min

/** Letters along the edge of the app list; touching or sliding over one jumps to its apps. */
class AzIndexView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    var onLetterSelected: ((String) -> Unit)? = null

    private var letters: List<String> = emptyList()
    private var selected = -1
    private val maxCellHeight = 28.dpToPx().toFloat()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.getColorFromAttr(R.attr.primaryColor)
        textAlign = Paint.Align.CENTER
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 12f, resources.displayMetrics)
    }

    fun setLetters(newLetters: List<String>) {
        if (letters == newLetters) return
        letters = newLetters
        invalidate()
    }

    private fun cellHeight(): Float = min(height.toFloat() / letters.size, maxCellHeight)

    private fun contentTop(): Float = (height - cellHeight() * letters.size) / 2

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (letters.isEmpty() || height == 0) return
        val cellHeight = cellHeight()
        val textHeight = paint.descent() - paint.ascent()
        // With the keyboard open there isn't room for every letter; all of them still react to touch
        val step = ceil(textHeight / cellHeight).toInt().coerceAtLeast(1)
        for (index in letters.indices step step) {
            paint.alpha = if (index == selected) 255 else 150
            val centerY = contentTop() + cellHeight * (index + 0.5f)
            canvas.drawText(letters[index], width / 2f, centerY - (paint.ascent() + paint.descent()) / 2, paint)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (letters.isEmpty()) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                val index = ((event.y - contentTop()) / cellHeight()).toInt().coerceIn(letters.indices)
                if (index != selected) {
                    selected = index
                    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    onLetterSelected?.invoke(letters[index])
                    invalidate()
                }
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                selected = -1
                invalidate()
            }
        }
        return true
    }
}
