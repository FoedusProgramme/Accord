package uk.akane.cupertino.widget.special

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import androidx.core.graphics.ColorUtils
import kotlin.math.cos
import kotlin.math.sin

class BlendView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    var isRunning: Boolean = false
        private set

    private var colorPrimary = Color.rgb(42, 46, 62)
    private var colorSecondary = Color.rgb(24, 26, 36)
    private var colorAccent = Color.rgb(92, 68, 110)

    private var angleRad = 0f
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val orbPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dimPaint = Paint().apply {
        color = Color.argb(95, 0, 0, 0)
    }

    private var rotationAnimator: ValueAnimator? = null

    fun setImageBitmap(bitmap: Bitmap?) {
        if (bitmap == null || bitmap.width <= 0 || bitmap.height <= 0) {
            colorPrimary = Color.rgb(42, 46, 62)
            colorSecondary = Color.rgb(24, 26, 36)
            colorAccent = Color.rgb(92, 68, 110)
            invalidate()
            return
        }
        val readable = if (bitmap.config == Bitmap.Config.HARDWARE) {
            bitmap.copy(Bitmap.Config.ARGB_8888, false)
        } else {
            bitmap
        } ?: run {
            colorPrimary = Color.rgb(42, 46, 62)
            colorSecondary = Color.rgb(24, 26, 36)
            colorAccent = Color.rgb(92, 68, 110)
            invalidate()
            return
        }
        val w = readable.width
        val h = readable.height
        val c1 = readable.getPixel(w / 4, h / 4)
        val c2 = readable.getPixel((w * 3) / 4, h / 3)
        val c3 = readable.getPixel(w / 2, (h * 3) / 4)

        colorPrimary = darkenForBackdrop(c1)
        colorSecondary = darkenForBackdrop(c2)
        colorAccent = darkenForBackdrop(c3)
        invalidate()
    }

    private fun darkenForBackdrop(color: Int): Int {
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(color, hsl)
        hsl[1] = (hsl[1] * 1.15f).coerceIn(0.15f, 0.85f)
        hsl[2] = hsl[2].coerceIn(0.14f, 0.42f)
        return ColorUtils.HSLToColor(hsl)
    }

    fun startRotationAnimation() {
        if (isRunning) return
        isRunning = true
        rotationAnimator?.cancel()
        rotationAnimator = ValueAnimator.ofFloat(0f, (Math.PI * 2).toFloat()).apply {
            duration = 24000L
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener {
                angleRad = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    fun stopRotationAnimation() {
        isRunning = false
        rotationAnimator?.cancel()
        rotationAnimator = null
    }

    override fun onDetachedFromWindow() {
        stopRotationAnimation()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        paint.shader = LinearGradient(
            0f, 0f, w, h,
            intArrayOf(colorPrimary, colorSecondary, colorAccent),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w, h, paint)

        val ox1 = w * (0.5f + 0.35f * cos(angleRad))
        val oy1 = h * (0.35f + 0.25f * sin(angleRad))
        val r = maxOf(w, h) * 0.7f
        orbPaint.shader = RadialGradient(
            ox1, oy1, r,
            intArrayOf(ColorUtils.setAlphaComponent(colorAccent, 180), Color.TRANSPARENT),
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w, h, orbPaint)

        canvas.drawRect(0f, 0f, w, h, dimPaint)
    }
}
