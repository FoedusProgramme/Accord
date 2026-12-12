package uk.akane.cupertino.widget.popup

import android.animation.ValueAnimator
import android.content.Context
import android.content.res.Resources
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.RenderNode
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.text.TextPaint
import android.view.MotionEvent
import android.view.View
import androidx.core.animation.doOnEnd
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import uk.akane.cupertino.R
import uk.akane.cupertino.widget.dpToPx
import uk.akane.cupertino.widget.utils.AnimationUtils

interface PopupMenuHost {
    val popupHostView: View

    fun showPopupMenu(
        entries: PopupHelper.PopupEntries,
        locationX: Int,
        locationY: Int,
        anchorFromTop: Boolean = false,
        backgroundView: View? = null,
        onDismiss: (() -> Unit)? = null
    )
}

fun PopupMenuHost.showPopupMenuFromAnchor(
    entries: PopupHelper.PopupEntries,
    anchorView: View,
    showBelow: Boolean = false,
    alignToRight: Boolean = true,
    anchorOffsetY: Int = 0,
    belowGapPx: Int = 0,
    backgroundView: View? = null,
    onDismiss: (() -> Unit)? = null
) {
    val hostLoc = IntArray(2)
    val anchorLoc = IntArray(2)
    popupHostView.getLocationInWindow(hostLoc)
    anchorView.getLocationInWindow(anchorLoc)

    val x = if (alignToRight) {
        anchorLoc[0] - hostLoc[0] + anchorView.width
    } else {
        anchorLoc[0] - hostLoc[0]
    }
    val y = if (showBelow) {
        anchorLoc[1] - hostLoc[1] + anchorView.height + anchorOffsetY + belowGapPx
    } else {
        anchorLoc[1] - hostLoc[1] - anchorOffsetY
    }
    showPopupMenu(entries, x, y, anchorFromTop = showBelow, backgroundView = backgroundView, onDismiss = onDismiss)
}

fun PopupMenuHost.showPopupMenuFromAnchorRect(
    entries: PopupHelper.PopupEntries,
    anchorView: View,
    anchorRect: RectF,
    showBelow: Boolean = false,
    alignToRight: Boolean = true,
    anchorOffsetY: Int = 0,
    belowGapPx: Int = 0,
    backgroundView: View? = null,
    onDismiss: (() -> Unit)? = null
) {
    val hostLoc = IntArray(2)
    val anchorLoc = IntArray(2)
    popupHostView.getLocationInWindow(hostLoc)
    anchorView.getLocationInWindow(anchorLoc)

    val x = if (alignToRight) {
        (anchorLoc[0] - hostLoc[0] + anchorRect.right).toInt()
    } else {
        (anchorLoc[0] - hostLoc[0] + anchorRect.left).toInt()
    }
    val y = if (showBelow) {
        (anchorLoc[1] - hostLoc[1] + anchorRect.bottom + anchorOffsetY + belowGapPx).toInt()
    } else {
        (anchorLoc[1] - hostLoc[1] + anchorRect.top - anchorOffsetY).toInt()
    }
    showPopupMenu(entries, x, y, anchorFromTop = showBelow, backgroundView = backgroundView, onDismiss = onDismiss)
}

class PopupHelper(
    private val context: Context,
    private val contentRenderNode: RenderNode,
    private val typeface: Typeface?
) {
    sealed class PopupItem {
        data class MenuEntry(
            val icon: Drawable?,
            val title: String,
            val isDestructive: Boolean = false,
            val onClick: (() -> Unit)? = null
        ) : PopupItem()

        data object Spacer : PopupItem()
    }

    data class PopupEntries(val items: List<PopupItem>)

    class PopupMenuBuilder {
        private val items = mutableListOf<PopupItem>()

        fun addMenuEntry(
            resources: Resources,
            iconRes: Int,
            titleRes: Int,
            onClick: (() -> Unit)? = null
        ): PopupMenuBuilder {
            val icon = ResourcesCompat.getDrawable(resources, iconRes, null)?.mutate()
            items.add(PopupItem.MenuEntry(icon, resources.getString(titleRes), false, onClick))
            return this
        }

        fun addMenuEntry(
            icon: Drawable?,
            title: String,
            isDestructive: Boolean = false,
            onClick: (() -> Unit)? = null
        ): PopupMenuBuilder {
            items.add(PopupItem.MenuEntry(icon?.mutate(), title, isDestructive, onClick))
            return this
        }

        fun addDestructiveMenuEntry(
            resources: Resources,
            iconRes: Int,
            titleRes: Int,
            onClick: (() -> Unit)? = null
        ): PopupMenuBuilder {
            val icon = ResourcesCompat.getDrawable(resources, iconRes, null)?.mutate()
            items.add(PopupItem.MenuEntry(icon, resources.getString(titleRes), true, onClick))
            return this
        }

        fun addSpacer(): PopupMenuBuilder {
            items.add(PopupItem.Spacer)
            return this
        }

        fun build(): PopupEntries = PopupEntries(items.toList())
    }

    var transformFraction: Float = 0f
        private set

    private var currentEntries: PopupEntries? = null
    private var dismissCallback: (() -> Unit)? = null
    private var invalidateCallback: (() -> Unit)? = null
    private var doOnStartCallback: (() -> Unit)? = null
    private var doOnEndCallback: (() -> Unit)? = null
    private var animator: ValueAnimator? = null

    private val popupRect = RectF()
    private val itemRects = mutableListOf<Pair<RectF, PopupItem.MenuEntry>>()
    private var pressedIndex = -1

    private val menuWidthPx = 250f.dpToPx(context)
    private val entryHeightPx = 46f.dpToPx(context)
    private val spacerHeightPx = 8f.dpToPx(context)
    private val cornerRadiusPx = 14f.dpToPx(context)
    private val iconSizePx = 20f.dpToPx(context)
    private val horizontalPaddingPx = 16f.dpToPx(context)

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.popupSurfaceColor)
        setShadowLayer(18f.dpToPx(context), 0f, 6f.dpToPx(context), 0x40000000)
    }

    private val pressedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x1A808080
    }

    private val spacerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.popupDividerColor)
    }

    private val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.popupTextColor)
        textSize = 15f * context.resources.displayMetrics.scaledDensity
        this.typeface = this@PopupHelper.typeface
    }

    private val destructiveTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.popupDestructiveColor)
        textSize = 15f * context.resources.displayMetrics.scaledDensity
        this.typeface = this@PopupHelper.typeface
    }

    private var anchorX = 0f
    private var anchorY = 0f
    private var anchorFromTop = false

    fun callUpPopup(
        isDismiss: Boolean,
        entryList: PopupEntries?,
        locationX: Int = 0,
        locationY: Int = 0,
        anchorFromTop: Boolean = false,
        backgroundRenderNode: RenderNode? = null,
        dismissAction: (() -> Unit)? = null,
        invalidate: () -> Unit = {},
        doOnStart: () -> Unit = {},
        doOnEnd: () -> Unit = {}
    ) {
        this.invalidateCallback = invalidate
        this.doOnStartCallback = doOnStart
        this.doOnEndCallback = doOnEnd

        if (!isDismiss && entryList != null) {
            currentEntries = entryList
            dismissCallback = dismissAction
            anchorX = locationX.toFloat()
            anchorY = locationY.toFloat()
            this.anchorFromTop = anchorFromTop
            pressedIndex = -1
            computeBounds()
            animateTo(1f)
        } else {
            animateTo(0f) {
                currentEntries = null
                itemRects.clear()
                dismissCallback?.invoke()
                dismissCallback = null
            }
        }
    }

    private fun computeBounds() {
        val entries = currentEntries ?: return
        var totalHeight = 0f
        entries.items.forEach { item ->
            totalHeight += when (item) {
                is PopupItem.MenuEntry -> entryHeightPx
                is PopupItem.Spacer -> spacerHeightPx
            }
        }

        val left = (anchorX - menuWidthPx).coerceAtLeast(16f.dpToPx(context))
        val top = if (anchorFromTop) {
            anchorY
        } else {
            (anchorY - totalHeight).coerceAtLeast(24f.dpToPx(context))
        }
        popupRect.set(left, top, left + menuWidthPx, top + totalHeight)

        itemRects.clear()
        var curTop = top
        entries.items.forEach { item ->
            when (item) {
                is PopupItem.MenuEntry -> {
                    itemRects.add(RectF(left, curTop, left + menuWidthPx, curTop + entryHeightPx) to item)
                    curTop += entryHeightPx
                }
                is PopupItem.Spacer -> {
                    curTop += spacerHeightPx
                }
            }
        }
    }

    private fun animateTo(target: Float, onComplete: (() -> Unit)? = null) {
        animator?.cancel()
        doOnStartCallback?.invoke()
        animator = ValueAnimator.ofFloat(transformFraction, target).apply {
            duration = AnimationUtils.FAST_DURATION
            interpolator = AnimationUtils.easingStandardInterpolator
            addUpdateListener {
                transformFraction = it.animatedValue as Float
                invalidateCallback?.invoke()
            }
            doOnEnd {
                doOnEndCallback?.invoke()
                onComplete?.invoke()
            }
            start()
        }
    }

    fun isInsidePopupMenu(x: Float, y: Float): Boolean {
        return transformFraction > 0f && popupRect.contains(x, y)
    }

    fun onTouchEvent(event: MotionEvent): Boolean {
        if (transformFraction != 1f || currentEntries == null) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                pressedIndex = itemRects.indexOfFirst { it.first.contains(event.x, event.y) }
                invalidateCallback?.invoke()
                return pressedIndex >= 0
            }
            MotionEvent.ACTION_MOVE -> {
                val newIdx = itemRects.indexOfFirst { it.first.contains(event.x, event.y) }
                if (newIdx != pressedIndex) {
                    pressedIndex = newIdx
                    invalidateCallback?.invoke()
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                val idx = itemRects.indexOfFirst { it.first.contains(event.x, event.y) }
                val clickedEntry = if (idx >= 0 && idx == pressedIndex) itemRects[idx].second else null
                pressedIndex = -1
                invalidateCallback?.invoke()
                if (clickedEntry != null) {
                    callUpPopup(
                        isDismiss = true,
                        entryList = null,
                        invalidate = invalidateCallback ?: {},
                        doOnStart = doOnStartCallback ?: {},
                        doOnEnd = {
                            doOnEndCallback?.invoke()
                            clickedEntry.onClick?.invoke()
                        }
                    )
                }
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                pressedIndex = -1
                invalidateCallback?.invoke()
                return true
            }
        }
        return false
    }

    fun drawPopup(canvas: Canvas) {
        val entries = currentEntries ?: return
        if (transformFraction <= 0f) return

        canvas.save()
        val pivotX = popupRect.right
        val pivotY = if (anchorFromTop) popupRect.top else popupRect.bottom
        val scale = 0.85f + 0.15f * transformFraction
        canvas.scale(scale, scale, pivotX, pivotY)

        val alpha = (transformFraction * 255).toInt().coerceIn(0, 255)
        bgPaint.alpha = alpha
        canvas.drawRoundRect(popupRect, cornerRadiusPx, cornerRadiusPx, bgPaint)

        var curTop = popupRect.top
        var entryIdx = 0
        entries.items.forEach { item ->
            when (item) {
                is PopupItem.MenuEntry -> {
                    val rect = RectF(popupRect.left, curTop, popupRect.right, curTop + entryHeightPx)
                    if (entryIdx == pressedIndex) {
                        canvas.drawRect(rect, pressedPaint)
                    }
                    val paint = if (item.isDestructive) destructiveTextPaint else textPaint
                    paint.alpha = alpha
                    val fm = paint.fontMetrics
                    val baseline = rect.centerY() - (fm.ascent + fm.descent) / 2f
                    canvas.drawText(item.title, rect.left + horizontalPaddingPx, baseline, paint)

                    item.icon?.let { dr ->
                        val iconLeft = (rect.right - horizontalPaddingPx - iconSizePx).toInt()
                        val iconTop = (rect.centerY() - iconSizePx / 2f).toInt()
                        dr.setBounds(iconLeft, iconTop, iconLeft + iconSizePx.toInt(), iconTop + iconSizePx.toInt())
                        dr.setTint(paint.color)
                        dr.alpha = alpha
                        dr.draw(canvas)
                    }
                    curTop += entryHeightPx
                    entryIdx++
                }
                is PopupItem.Spacer -> {
                    spacerPaint.alpha = alpha
                    canvas.drawRect(
                        popupRect.left,
                        curTop,
                        popupRect.right,
                        curTop + spacerHeightPx,
                        spacerPaint
                    )
                    curTop += spacerHeightPx
                }
            }
        }
        canvas.restore()
    }
}
