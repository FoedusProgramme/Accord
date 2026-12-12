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

class StateAnimatedVectorButton @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var defaultIcon: Drawable? = null
    private var stateIcon: Drawable? = null
    private var currentDrawable: Drawable? = null
    private var iconSizePx: Int = 0
    private var isStateActive: Boolean? = null

    init {
        isClickable = true
        isFocusable = true
        context.withStyledAttributes(attrs, R.styleable.StateAnimatedVectorButton, defStyleAttr, 0) {
            defaultIcon = getDrawable(R.styleable.StateAnimatedVectorButton_icon)?.mutate()
            stateIcon = getDrawable(R.styleable.StateAnimatedVectorButton_iconState)?.mutate()
            iconSizePx = getDimensionPixelSize(R.styleable.StateAnimatedVectorButton_iconSize, 0)
        }
        // Default unstarted state is paused -> show play triangle (frame 0 of stateIcon/ic_pause_anim).
        currentDrawable = newDrawableInstance(stateIcon ?: defaultIcon)?.also { it.callback = this }
    }

    private fun newDrawableInstance(template: Drawable?): Drawable? {
        return template?.constantState?.newDrawable(resources)?.mutate() ?: template?.mutate()
    }

    override fun verifyDrawable(who: Drawable): Boolean {
        return who === currentDrawable || super.verifyDrawable(who)
    }

    fun playAnimation(toPausedState: Boolean, animate: Boolean = true) {
        if (isStateActive == toPausedState) return
        isStateActive = toPausedState
        // ic_pause_anim (stateIcon): frame 0 = play (>), animates > -> ||
        // ic_play_anim (defaultIcon): frame 0 = pause (||), animates || -> >
        val nextDrawable = if (animate) {
            if (toPausedState) newDrawableInstance(defaultIcon) else newDrawableInstance(stateIcon)
        } else {
            if (toPausedState) newDrawableInstance(stateIcon) else newDrawableInstance(defaultIcon)
        }
        currentDrawable?.callback = null
        currentDrawable = nextDrawable?.also { it.callback = this }
        if (animate) {
            (currentDrawable as? Animatable)?.start()
            animate()
                .scaleX(0.92f)
                .scaleY(0.92f)
                .setDuration(90L)
                .withEndAction {
                    animate().scaleX(1f).scaleY(1f).setDuration(120L).start()
                }
                .start()
        }
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val dr = currentDrawable ?: return
        val size = if (iconSizePx > 0) iconSizePx else minOf(width, height)
        val cx = width / 2
        val cy = height / 2
        val half = size / 2
        dr.setBounds(cx - half, cy - half, cx + half, cy + half)
        dr.setTint(Color.WHITE)
        dr.draw(canvas)
    }
}
