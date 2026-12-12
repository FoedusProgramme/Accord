package uk.akane.cupertino.widget.image

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.Animatable
import android.util.AttributeSet
import androidx.appcompat.widget.AppCompatImageView
import androidx.core.content.withStyledAttributes
import uk.akane.cupertino.R

class OverlayHintView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : AppCompatImageView(context, attrs, defStyleAttr) {

    var transformValue: Float = 0f
        set(value) {
            field = value.coerceIn(0f, 1f)
            val s = 1f + field * 0.15f
            scaleX = s
            scaleY = s
        }

    init {
        context.withStyledAttributes(attrs, R.styleable.OverlayHintView, defStyleAttr, 0) {
            getDrawable(R.styleable.OverlayHintView_icon)?.let { setImageDrawable(it) }
        }
        setColorFilter(Color.argb(180, 255, 255, 255))
        scaleType = ScaleType.CENTER_INSIDE
    }

    fun playAnim() {
        (drawable as? Animatable)?.start()
        animate().cancel()
        animate()
            .scaleX(1.18f)
            .scaleY(1.18f)
            .setDuration(120L)
            .withEndAction {
                animate().scaleX(1f).scaleY(1f).setDuration(150L).start()
            }
            .start()
    }
}
