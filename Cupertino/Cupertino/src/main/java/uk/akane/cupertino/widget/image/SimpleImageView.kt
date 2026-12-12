package uk.akane.cupertino.widget.image

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import android.view.ViewOutlineProvider
import androidx.appcompat.widget.AppCompatImageView
import androidx.core.content.withStyledAttributes
import uk.akane.cupertino.R

class SimpleImageView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : AppCompatImageView(context, attrs, defStyleAttr) {

    private var cornerRadiusPx: Float = 0f
    private var strokeWidthPx: Float = 0f
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.argb(26, 0, 0, 0)
    }

    init {
        context.withStyledAttributes(attrs, R.styleable.SimpleImageView, defStyleAttr, 0) {
            val dr = getDrawable(R.styleable.SimpleImageView_drawable)
            if (dr != null && drawable == null) {
                setImageDrawable(dr)
            }
            cornerRadiusPx = getDimension(R.styleable.SimpleImageView_cornerRadius, 0f)
        }
        scaleType = ScaleType.CENTER_CROP
        clipToOutline = true
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(
                    paddingLeft,
                    paddingTop,
                    view.width - paddingRight,
                    view.height - paddingBottom,
                    cornerRadiusPx
                )
            }
        }
    }

    fun updateCornerRadius(radius: Int) {
        updateCornerRadius(radius.toFloat())
    }

    fun updateCornerRadius(radius: Float) {
        if (cornerRadiusPx != radius) {
            cornerRadiusPx = radius
            invalidateOutline()
            invalidate()
        }
    }

    fun getCornerRadius(): Int = cornerRadiusPx.toInt()

    fun getStrokeWidth(): Float = strokeWidthPx

    fun setStroke(width: Float, color: Int) {
        val clampedWidth = width.coerceAtLeast(0f)
        if (strokeWidthPx != clampedWidth || strokePaint.color != color) {
            strokeWidthPx = clampedWidth
            strokePaint.color = color
            invalidate()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (strokeWidthPx > 0f) {
            strokePaint.strokeWidth = strokeWidthPx
            val half = strokeWidthPx / 2f
            canvas.drawRoundRect(
                paddingLeft + half,
                paddingTop + half,
                width - paddingRight - half,
                height - paddingBottom - half,
                cornerRadiusPx,
                cornerRadiusPx,
                strokePaint
            )
        }
    }
}
