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

open class OverlayButton @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr), Checkable {

    private var iconDrawable: Drawable? = null
    private var iconSizePx: Int = 0
    private var checkedState = false
    private var viewLayer: Int = 1

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(215, 255, 255, 255)
        style = Paint.Style.FILL
    }

    init {
        isClickable = true
        isFocusable = true
        context.withStyledAttributes(attrs, R.styleable.OverlayButton, defStyleAttr, 0) {
            iconDrawable = getDrawable(R.styleable.OverlayButton_icon)?.mutate()
            iconSizePx = getDimensionPixelSize(R.styleable.OverlayButton_iconSize, 0)
            viewLayer = getInt(R.styleable.OverlayButton_viewLayer, 1)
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
            refreshDrawableState()
            invalidate()
        }
    }

    override fun toggle() {
        isChecked = !checkedState
    }

    override fun performClick(): Boolean {
        toggle()
        return super.performClick()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val radius = (minOf(width, height) / 2f) * 0.9f
        if (checkedState) {
            canvas.drawCircle(cx, cy, radius, bgPaint)
        }
        val dr = iconDrawable ?: return
        val size = if (iconSizePx > 0) iconSizePx else minOf(width, height)
        val half = size / 2
        dr.setBounds(cx.toInt() - half, cy.toInt() - half, cx.toInt() + half, cy.toInt() + half)
        dr.setTint(if (checkedState) Color.BLACK else Color.argb(200, 255, 255, 255))
        dr.draw(canvas)
    }
}
