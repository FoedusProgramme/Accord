package uk.akane.cupertino.widget.divider

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import uk.akane.cupertino.widget.dpToPx

class OverlayDivider @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val pillWidthPx = 36f.dpToPx(context)
    private val pillHeightPx = 5f.dpToPx(context)
    private val defaultHeightPx = 12f.dpToPx(context).toInt()

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(90, 255, 255, 255)
        style = Paint.Style.FILL
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val desiredW = pillWidthPx.toInt() + paddingLeft + paddingRight
        val desiredH = defaultHeightPx + paddingTop + paddingBottom
        setMeasuredDimension(
            resolveSize(desiredW, widthMeasureSpec),
            resolveSize(desiredH, heightMeasureSpec)
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val halfW = (pillWidthPx / 2f).coerceAtMost(width / 2f)
        val halfH = (pillHeightPx / 2f).coerceAtMost(height / 2f)
        val r = halfH
        canvas.drawRoundRect(cx - halfW, cy - halfH, cx + halfW, cy + halfH, r, r, paint)
    }
}
