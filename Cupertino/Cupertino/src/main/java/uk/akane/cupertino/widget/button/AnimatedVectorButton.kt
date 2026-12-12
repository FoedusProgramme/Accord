package uk.akane.cupertino.widget.button

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.Animatable
import android.graphics.drawable.Drawable
import android.util.AttributeSet
import android.view.View
import androidx.core.content.withStyledAttributes
import uk.akane.cupertino.R

class AnimatedVectorButton @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var iconDrawable: Drawable? = null
    private var iconSizePx: Int = 0

    init {
        isClickable = true
        isFocusable = true
        context.withStyledAttributes(attrs, R.styleable.AnimatedVectorButton, defStyleAttr, 0) {
            iconDrawable = getDrawable(R.styleable.AnimatedVectorButton_icon)?.mutate()
            iconSizePx = getDimensionPixelSize(R.styleable.AnimatedVectorButton_iconSize, 0)
        }
    }

    override fun performClick(): Boolean {
        (iconDrawable as? Animatable)?.start()
        animate()
            .scaleX(0.9f)
            .scaleY(0.9f)
            .setDuration(90L)
            .withEndAction {
                animate().scaleX(1f).scaleY(1f).setDuration(120L).start()
            }
            .start()
        return super.performClick()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val dr = iconDrawable ?: return
        val size = if (iconSizePx > 0) iconSizePx else minOf(width, height)
        val cx = width / 2
        val cy = height / 2
        val half = size / 2
        dr.setBounds(cx - half, cy - half, cx + half, cy + half)
        dr.setTint(Color.WHITE)
        dr.draw(canvas)
    }
}
