package uk.akane.cupertino.widget.utils

import android.animation.ArgbEvaluator
import android.animation.TimeInterpolator
import android.animation.ValueAnimator
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.view.Choreographer
import android.view.animation.DecelerateInterpolator
import android.view.animation.PathInterpolator
import androidx.core.animation.doOnEnd as ktxDoOnEnd
import kotlin.math.abs
import kotlin.math.sqrt

object AnimationUtils {
    const val FASTEST_DURATION = 150L
    const val FAST_DURATION = 200L
    const val MID_DURATION = 300L
    const val LONG_DURATION = 450L

    val easingStandardInterpolator: TimeInterpolator = PathInterpolator(0.2f, 0f, 0f, 1f)
    val decelerateInterpolator: TimeInterpolator = DecelerateInterpolator()
    val addXfermode = PorterDuffXfermode(PorterDuff.Mode.ADD)

    inline fun <reified T> createValAnimator(
        from: T,
        to: T,
        duration: Long = MID_DURATION,
        interpolator: TimeInterpolator = easingStandardInterpolator,
        isArgb: Boolean = false,
        crossinline doOnEnd: () -> Unit = {},
        crossinline onUpdate: (T) -> Unit
    ): ValueAnimator {
        val animator = when {
            isArgb && from is Int && to is Int -> ValueAnimator.ofObject(ArgbEvaluator(), from, to)
            from is Float && to is Float -> ValueAnimator.ofFloat(from, to)
            from is Int && to is Int -> ValueAnimator.ofInt(from, to)
            else -> throw IllegalArgumentException("Unsupported animator type: ${T::class.java}")
        }
        animator.duration = duration
        animator.interpolator = interpolator
        animator.addUpdateListener { va ->
            @Suppress("UNCHECKED_CAST")
            onUpdate(va.animatedValue as T)
        }
        animator.ktxDoOnEnd { doOnEnd() }
        animator.start()
        return animator
    }

    abstract class Animator<T>(
        initialValue: T,
        var targetValue: T
    ) {
        var currentValue: T = initialValue
            protected set
        var startDelay: Long = 0L

        fun interface ValueUpdateListener<T> {
            fun onValueUpdate(animator: Animator<T>)
        }

        abstract fun start()
        abstract fun animateTo(target: T)
        abstract fun snapTo(value: T)
    }

    class LinearAnimator<T>(
        private val initialValue: T,
        targetValue: T,
        startDelay: Long = 0L,
        private val duration: Long = MID_DURATION,
        private val interpolator: TimeInterpolator? = null,
        private val listener: ValueUpdateListener<T>,
        private val lerp: (T, T, Float) -> T
    ) : Animator<T>(initialValue, targetValue) {

        private var valueAnimator: ValueAnimator? = null

        init {
            this.startDelay = startDelay
        }

        override fun start() {
            animateFromTo(initialValue, targetValue)
        }

        override fun animateTo(target: T) {
            targetValue = target
            animateFromTo(currentValue, target)
        }

        override fun snapTo(value: T) {
            valueAnimator?.cancel()
            currentValue = value
            targetValue = value
            listener.onValueUpdate(this)
        }

        private fun animateFromTo(from: T, to: T) {
            valueAnimator?.cancel()
            valueAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
                this.duration = this@LinearAnimator.duration
                this.startDelay = this@LinearAnimator.startDelay
                this.interpolator = this@LinearAnimator.interpolator ?: easingStandardInterpolator
                addUpdateListener { va ->
                    currentValue = lerp(from, to, va.animatedFraction)
                    listener.onValueUpdate(this@LinearAnimator)
                }
                start()
            }
        }
    }

    class SpringAnimator(
        initialValue: Float,
        private val stiffness: Float = 300f,
        private val dampingRatio: Float = 1f,
        private val valueThreshold: Float = 0.5f,
        private val minValue: Float = -Float.MAX_VALUE,
        private val maxValue: Float = Float.MAX_VALUE,
        private val listener: ValueUpdateListener<Float>
    ) : Animator<Float>(initialValue, initialValue) {

        private var velocity = 0f
        private var lastFrameNanos = 0L
        private var running = false

        private val frameCallback = object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                if (!running) return
                val dt = if (lastFrameNanos == 0L) 0.016f
                else ((frameTimeNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0.001f, 0.032f)
                lastFrameNanos = frameTimeNanos

                val damping = 2f * dampingRatio * sqrt(stiffness)
                val displacement = currentValue - targetValue
                val acceleration = -stiffness * displacement - damping * velocity
                velocity += acceleration * dt
                currentValue = (currentValue + velocity * dt).coerceIn(minValue, maxValue)

                listener.onValueUpdate(this@SpringAnimator)

                if (abs(currentValue - targetValue) < valueThreshold && abs(velocity) < valueThreshold) {
                    currentValue = targetValue
                    velocity = 0f
                    running = false
                    listener.onValueUpdate(this@SpringAnimator)
                } else {
                    Choreographer.getInstance().postFrameCallback(this)
                }
            }
        }

        override fun start() {
            animateTo(targetValue)
        }

        override fun animateTo(target: Float) {
            targetValue = target.coerceIn(minValue, maxValue)
            if (!running) {
                running = true
                lastFrameNanos = 0L
                Choreographer.getInstance().postFrameCallback(frameCallback)
            }
        }

        override fun snapTo(value: Float) {
            running = false
            Choreographer.getInstance().removeFrameCallback(frameCallback)
            val clamped = value.coerceIn(minValue, maxValue)
            currentValue = clamped
            targetValue = clamped
            velocity = 0f
            listener.onValueUpdate(this)
        }
    }
}
