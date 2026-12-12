package uk.akane.cupertino.widget.button

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.Drawable
import android.util.AttributeSet
import android.view.View
import android.widget.Checkable
import androidx.core.content.ContextCompat
import androidx.core.content.withStyledAttributes
import uk.akane.cupertino.R

class OverlayPillButton @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr), Checkable {

    private var iconDrawable: Drawable? = null
    private var iconSizePx: Int = 0
    private var cornerRadiusPx: Float = 0f
    private var checkedState = false

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    init {
        isClickable = true
        isFocusable = true
        context.withStyledAttributes(attrs, R.styleable.OverlayPillButton, defStyleAttr, 0) {
            iconDrawable = getDrawable(R.styleable.OverlayPillButton_icon)?.mutate()
            iconSizePx = getDimensionPixelSize(R.styleable.OverlayPillButton_iconSize, 0)
            cornerRadiusPx = getDimension(R.styleable.OverlayPillButton_cornerRadius, 20f)
        }
    }

    fun setIconResource(resId: Int) {
        iconDrawable = ContextCompat.getDrawable(context, resId)?.mutate()
        invalidate()
    }

    override fun isChecked(): Boolean = checkedState

    override fun setChecked(checked: Boolean) {
        if (checkedState != checked) {
            checkedState = checked
            invalidate()
        }
    }

    override fun toggle() {
        isChecked = !checkedState
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        bgPaint.color = if (checkedState) Color.argb(225, 255, 255, 255) else Color.argb(40, 255, 255, 255)
        canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), cornerRadiusPx, cornerRadiusPx, bgPaint)

        val dr = iconDrawable ?: return
        val size = if (iconSizePx > 0) iconSizePx else minOf(width, height)
        val cx = width / 2
        val cy = height / 2
        val half = size / 2
        dr.setBounds(cx - half, cy - half, cx + half, cy + half)
        dr.setTint(if (checkedState) Color.BLACK else Color.WHITE)
        dr.draw(canvas)
    }
}
