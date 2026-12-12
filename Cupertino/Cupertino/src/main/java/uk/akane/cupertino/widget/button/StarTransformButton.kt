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
import uk.akane.cupertino.R

class StarTransformButton @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr), Checkable {

    private var checkedState = false
    private val starDrawable: Drawable? =
        ContextCompat.getDrawable(context, R.drawable.ic_star_filled)?.mutate()

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(40, 255, 255, 255)
        style = Paint.Style.FILL
    }

    init {
        isClickable = true
        isFocusable = true
    }

    override fun isChecked(): Boolean = checkedState

    override fun setChecked(checked: Boolean) {
        if (checkedState != checked) {
            checkedState = checked
            animate()
                .scaleX(1.15f)
                .scaleY(1.15f)
                .setDuration(100L)
                .withEndAction {
                    animate().scaleX(1f).scaleY(1f).setDuration(120L).start()
                }
                .start()
            invalidate()
        }
    }

    override fun toggle() {
        isChecked = !checkedState
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val radius = minOf(width, height) / 2f
        canvas.drawCircle(cx, cy, radius, bgPaint)

        val dr = starDrawable ?: return
        val iconSize = (minOf(width, height) * 0.56f).toInt()
        val half = iconSize / 2
        dr.setBounds(cx.toInt() - half, cy.toInt() - half, cx.toInt() + half, cy.toInt() + half)
        dr.setTint(if (checkedState) Color.WHITE else Color.argb(140, 255, 255, 255))
        dr.draw(canvas)
    }
}
