package uk.akane.cupertino.widget

import android.content.Context
import android.graphics.Color
import android.util.AttributeSet
import androidx.appcompat.widget.AppCompatTextView
import androidx.core.content.withStyledAttributes
import uk.akane.cupertino.R

class OverlayTextView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : AppCompatTextView(context, attrs, defStyleAttr) {

    var textViewLayer: Int = 0
        set(value) {
            field = value
            applyLayerColor()
        }

    init {
        context.withStyledAttributes(attrs, R.styleable.OverlayTextView, defStyleAttr, 0) {
            textViewLayer = getInt(R.styleable.OverlayTextView_textViewLayer, 0)
        }
        applyLayerColor()
    }

    private fun applyLayerColor() {
        val color = when (textViewLayer) {
            1 -> Color.argb(180, 255, 255, 255)
            2 -> Color.argb(130, 255, 255, 255)
            else -> Color.WHITE
        }
        setTextColor(color)
    }
}
