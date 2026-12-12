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

class OverlayBackgroundButton @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr), Checkable {

    fun interface OnCheckedChangeListener {
        fun onCheckedChanged(button: OverlayBackgroundButton, isChecked: Boolean)
    }

    private var iconDrawable: Drawable? = null
    private var iconSizePx: Int = 0
    private var checkedState = false
    private var checkedChangeListener: OnCheckedChangeListener? = null

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    init {
        isClickable = true
        isFocusable = true
        context.withStyledAttributes(attrs, R.styleable.OverlayBackgroundButton, defStyleAttr, 0) {
            iconDrawable = getDrawable(R.styleable.OverlayBackgroundButton_icon)?.mutate()
            iconSizePx = getDimensionPixelSize(R.styleable.OverlayBackgroundButton_iconSize, 0)
        }
    }

    fun setOnCheckedChangeListener(listener: OnCheckedChangeListener?) {
        checkedChangeListener = listener
    }

    fun setIconResource(resId: Int) {
        iconDrawable = ContextCompat.getDrawable(context, resId)?.mutate()
        invalidate()
    }

    override fun isChecked(): Boolean = checkedState

    override fun setChecked(checked: Boolean) {
        if (checkedState != checked) {
            checkedState = checked
            checkedChangeListener?.onCheckedChanged(this, checkedState)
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
        val radius = minOf(width, height) / 2f
        bgPaint.color = if (checkedState) Color.argb(95, 255, 255, 255) else Color.argb(40, 255, 255, 255)
        canvas.drawCircle(cx, cy, radius, bgPaint)

        val dr = iconDrawable ?: return
        val size = if (iconSizePx > 0) iconSizePx else (minOf(width, height) * 0.65f).toInt()
        val half = size / 2
        dr.setBounds(cx.toInt() - half, cy.toInt() - half, cx.toInt() + half, cy.toInt() + half)
        dr.setTint(Color.WHITE)
        dr.draw(canvas)
    }
}
