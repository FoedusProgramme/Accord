package uk.akane.cupertino.widget

import android.animation.TimeInterpolator
import android.content.Context
import android.graphics.Path
import android.view.View
import uk.akane.cupertino.widget.utils.AnimationUtils

fun Int.dpToPx(context: Context): Int =
    (this * context.resources.displayMetrics.density).toInt()

fun Float.dpToPx(context: Context): Float =
    this * context.resources.displayMetrics.density

fun Path.continuousRoundRect(
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
    radius: Float
) {
    addRoundRect(left, top, right, bottom, radius, radius, Path.Direction.CW)
}

fun View.fadOutAnimation(
    duration: Long = AnimationUtils.FAST_DURATION,
    interpolator: TimeInterpolator = AnimationUtils.easingStandardInterpolator,
    completion: (() -> Unit)? = null
) {
    animate().cancel()
    animate()
        .alpha(0f)
        .setDuration(duration)
        .setInterpolator(interpolator)
        .withEndAction {
            visibility = View.GONE
            completion?.invoke()
        }
        .start()
}
