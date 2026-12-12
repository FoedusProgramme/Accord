package uk.akane.cupertino.widget.slider

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import androidx.core.content.withStyledAttributes
import uk.akane.cupertino.R
import uk.akane.cupertino.widget.dpToPx

class OverlaySlider @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    interface ValueChangeListener {
        fun onStartTracking(slider: OverlaySlider) {}
        fun onValueChanged(slider: OverlaySlider, value: Float, fromUser: Boolean) {}
        fun onStopTracking(slider: OverlaySlider) {}
    }

    interface EmphasizeListener {
        fun onEmphasizeProgressLeft(translationX: Float) {}
        fun onEmphasizeProgressRight(translationX: Float) {}
        fun onEmphasizeAll(fraction: Float) {}
        fun onEmphasizeStartLeft() {}
        fun onEmphasizeStartRight() {}
        fun onEmphasizeVertical(translationX: Float, translationY: Float) {}
    }

    var valueFrom: Float = 0f
        set(value) {
            field = value
            this.value = this.value.coerceIn(field, valueTo)
            invalidate()
        }

    var valueTo: Float = 100f
        set(value) {
            field = value.coerceAtLeast(valueFrom + 0.0001f)
            this.value = this.value.coerceIn(valueFrom, field)
            invalidate()
        }

    var value: Float = 0f
        set(v) {
            val clamped = v.coerceIn(valueFrom, valueTo)
            if (field != clamped) {
                field = clamped
                valueListeners.forEach { it.onValueChanged(this, field, isTracking) }
                invalidate()
            }
        }

    private var momentum: Boolean = false
    private var resizeFactor: Float = 2.0f
    private var overshoot: Boolean = false
    private var sidePaddingPx: Float = 0f

    private var isTracking = false
    private var emphasizeFraction = 0f
    private val valueListeners = mutableListOf<ValueChangeListener>()
    private val emphasizeListeners = mutableListOf<EmphasizeListener>()

    private val trackBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(65, 255, 255, 255)
        style = Paint.Style.FILL
    }
    private val trackActivePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(230, 255, 255, 255)
        style = Paint.Style.FILL
    }

    init {
        context.withStyledAttributes(attrs, R.styleable.OverlaySlider, defStyleAttr, 0) {
            momentum = getBoolean(R.styleable.OverlaySlider_momentum, false)
            resizeFactor = getFloat(R.styleable.OverlaySlider_resizeFactor, 2.0f)
            overshoot = getBoolean(R.styleable.OverlaySlider_overshoot, false)
            sidePaddingPx = getDimension(R.styleable.OverlaySlider_sidePadding, 0f)
        }
        isClickable = true
        isFocusable = true
    }

    fun addValueChangeListener(listener: ValueChangeListener) {
        if (!valueListeners.contains(listener)) valueListeners.add(listener)
    }

    fun addEmphasizeListener(listener: EmphasizeListener) {
        if (!emphasizeListeners.contains(listener)) emphasizeListeners.add(listener)
    }

    private fun progressFraction(): Float {
        val span = valueTo - valueFrom
        return if (span <= 0f) 0f else ((value - valueFrom) / span).coerceIn(0f, 1f)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val usableWidth = (width - sidePaddingPx * 2f).coerceAtLeast(1f)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                isTracking = true
                emphasizeFraction = 1f
                emphasizeListeners.forEach {
                    it.onEmphasizeAll(1f)
                    it.onEmphasizeVertical(0f, -4f.dpToPx(context))
                }
                valueListeners.forEach { it.onStartTracking(this) }
                updateValueFromX(event.x, usableWidth)
                invalidate()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (isTracking) {
                    updateValueFromX(event.x, usableWidth)
                    if (overshoot) {
                        val raw = (event.x - sidePaddingPx) / usableWidth
                        if (raw < 0f) {
                            emphasizeListeners.forEach { it.onEmphasizeStartLeft() }
                        } else if (raw > 1f) {
                            emphasizeListeners.forEach { it.onEmphasizeStartRight() }
                        }
                    }
                    invalidate()
                    return true
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (isTracking) {
                    isTracking = false
                    emphasizeFraction = 0f
                    emphasizeListeners.forEach {
                        it.onEmphasizeAll(0f)
                        it.onEmphasizeVertical(0f, 0f)
                    }
                    valueListeners.forEach { it.onStopTracking(this) }
                    parent?.requestDisallowInterceptTouchEvent(false)
                    invalidate()
                    return true
                }
            }
        }
        return super.onTouchEvent(event)
    }

    private fun updateValueFromX(x: Float, usableWidth: Float) {
        val fraction = ((x - sidePaddingPx) / usableWidth).coerceIn(0f, 1f)
        val newValue = valueFrom + fraction * (valueTo - valueFrom)
        value = newValue
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val baseHeight = 5f.dpToPx(context)
        val activeHeight = baseHeight * (1f + emphasizeFraction * (resizeFactor - 1f).coerceAtLeast(0.4f))
        val cy = height / 2f
        val top = cy - activeHeight / 2f
        val bottom = cy + activeHeight / 2f
        val left = sidePaddingPx
        val right = width - sidePaddingPx
        val radius = activeHeight / 2f

        canvas.drawRoundRect(left, top, right, bottom, radius, radius, trackBgPaint)

        val fillRight = left + (right - left) * progressFraction()
        if (fillRight > left) {
            canvas.drawRoundRect(left, top, fillRight, bottom, radius, radius, trackActivePaint)
        }
    }
}
