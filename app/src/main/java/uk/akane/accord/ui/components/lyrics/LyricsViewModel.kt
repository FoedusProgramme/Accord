package uk.akane.accord.ui.components.lyrics

import android.content.Context
import android.os.Bundle
import android.view.View
import androidx.core.view.doOnLayout
import androidx.core.view.forEach
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import uk.akane.accord.logic.player.SemanticLyrics
import uk.akane.accord.ui.components.FadingVerticalEdgeLayout
import uk.akane.accord.ui.components.scroll.ListenableNestedScrollView
import kotlin.math.roundToInt

class LyricsViewModel(private val context: Context) {
    private val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())

    private val lyrics = MutableStateFlow(Lyrics.Empty)
    private var isSynced = false
    private var scrollViewRef: ListenableNestedScrollView? = null
    private var lyricsViewRef: LyricsView? = null
    private var isUserScrolling = false
    private var isLayoutFinished = false
    private var currentActiveIndex = -1
    private var syncJob: Job? = null
    private var scrollListenerJob: Job? = null
    private var positionProvider: (() -> Long)? = null
    private var seekHandler: ((Long) -> Unit)? = null

    fun attach(
        view: View,
        positionProvider: () -> Long,
        onSeek: (Long) -> Unit
    ) {
        this.positionProvider = positionProvider
        this.seekHandler = onSeek

        val fadingEdgeLayout = view as FadingVerticalEdgeLayout
        val scrollView = fadingEdgeLayout.getChildAt(0) as ListenableNestedScrollView
        val lyricsView = scrollView.getChildAt(0) as LyricsView
        scrollViewRef = scrollView
        lyricsViewRef = lyricsView

        lyricsView.onLineClickListener = { timestamp ->
            seekHandler?.invoke(timestamp)
        }

        val lifecycle = (context as? LifecycleOwner)?.lifecycle
        scrollListenerJob?.cancel()
        scrollListenerJob = scope.launch {
            lifecycle?.repeatOnLifecycle(Lifecycle.State.STARTED) {
                scrollView.collectUserAction(
                    onActionStart = {
                        scrollView.isVerticalScrollBarEnabled = true
                        lyricsView.forEach { child ->
                            (child as? LyricsLineView)?.let { lineView ->
                                lineView.animations.cancelBlur()
                                lineView.visibility = View.VISIBLE
                            }
                        }
                        isUserScrolling = true
                    },
                    onActionEnd = {
                        isUserScrolling = false
                    }
                )
            }
        }

        renderLyrics()
    }

    fun onViewCreated(view: View, savedInstanceState: Bundle? = null) {
        attach(view, positionProvider ?: { 0L }, seekHandler ?: {})
    }

    fun setSemanticLyrics(semanticLyrics: SemanticLyrics?) {
        val converted = when (semanticLyrics) {
            is SemanticLyrics.SyncedLyrics -> {
                isSynced = true
                val lines = semanticLyrics.text
                    .filter { it.text.isNotBlank() }
                    .map { line ->
                        LyricsLine(
                            timestamp = line.start.toLong(),
                            agent = line.speaker?.name,
                            text = line.text,
                            background = null
                        )
                    }
                if (lines.isNotEmpty()) Lyrics(lines) else {
                    isSynced = false
                    Lyrics(listOf(LyricsLine(-1L, null, "No lyrics available", null)))
                }
            }
            is SemanticLyrics.UnsyncedLyrics -> {
                isSynced = false
                val lines = semanticLyrics.unsyncedText
                    .filter { it.first.isNotBlank() }
                    .map { (lineText, speaker) ->
                        LyricsLine(
                            timestamp = -1L,
                            agent = speaker?.name,
                            text = lineText,
                            background = null
                        )
                    }
                if (lines.isNotEmpty()) Lyrics(lines) else {
                    Lyrics(listOf(LyricsLine(-1L, null, "No lyrics available", null)))
                }
            }
            null -> {
                isSynced = false
                Lyrics(listOf(LyricsLine(-1L, null, "No lyrics available", null)))
            }
        }
        lyrics.value = converted
        currentActiveIndex = -1
        renderLyrics()
    }

    private fun renderLyrics() {
        val scrollView = scrollViewRef ?: return
        val lyricsView = lyricsViewRef ?: return
        val currentLyrics = lyrics.value
        isLayoutFinished = false

        lyricsView.update(currentLyrics)
        lyricsView.doOnLayout {
            val initialIndex = if (isSynced) {
                getCurrentLyricsLineIndex(positionProvider?.invoke() ?: 0L)
            } else {
                0
            }
            val currentLineChild = lyricsView.getChildAt(initialIndex) as? LyricsLineView ?: return@doOnLayout
            val maxScrollOffset =
                (lyricsView.measuredHeight + lyricsView.contentPaddingTop - scrollView.measuredHeight)
                    .toFloat()
                    .coerceAtLeast(0f)
            val targetOffset =
                (currentLineChild.animations.getGlobalOffset() - lyricsView.contentPaddingTop)
                    .coerceIn(0f, maxScrollOffset)

            scrollView.isVerticalScrollBarEnabled = false
            scrollView.scrollTo(0, targetOffset.roundToInt())

            lyricsView.forEach { child ->
                (child as? LyricsLineView)?.let { lineView ->
                    lineView.animations.updateImmediately(initialIndex)
                    lineView.visibility = View.VISIBLE
                }
            }
            currentActiveIndex = initialIndex
            isLayoutFinished = true
        }

        startSyncLoopIfNeeded()
    }

    private fun startSyncLoopIfNeeded() {
        syncJob?.cancel()
        if (!isSynced) return
        syncJob = scope.launch {
            while (isActive) {
                if (isLayoutFinished) {
                    val pos = positionProvider?.invoke() ?: 0L
                    val idx = getCurrentLyricsLineIndex(pos)
                    if (idx != currentActiveIndex) {
                        currentActiveIndex = idx
                        updateCurrentIndex(idx)
                    }
                }
                delay(200L)
            }
        }
    }

    private fun updateCurrentIndex(index: Int) {
        val scrollView = scrollViewRef ?: return
        val lyricsView = lyricsViewRef ?: return
        if (!isUserScrolling) {
            val currentLineChild = lyricsView.getChildAt(index) as? LyricsLineView ?: return
            val currentOffset = scrollView.scrollY.toFloat()
            val maxScrollOffset =
                (lyricsView.measuredHeight + lyricsView.contentPaddingTop - scrollView.measuredHeight)
                    .toFloat()
                    .coerceAtLeast(0f)
            val targetOffset =
                (currentLineChild.animations.getGlobalOffset() - lyricsView.contentPaddingTop)
                    .coerceIn(0f, maxScrollOffset)
            val deltaOffset = targetOffset - currentOffset

            scrollView.isVerticalScrollBarEnabled = false
            scrollView.scrollTo(0, targetOffset.roundToInt())

            val scrollOffset = scrollView.scrollY.toFloat()
            lyricsView.forEach { child: View ->
                val lineView = child as? LyricsLineView ?: return@forEach
                val targetTransitionY = lineView.textOffset + deltaOffset
                if (lineView.animations.checkIsInScreen(scrollOffset, targetTransitionY)) {
                    lineView.textOffset = targetTransitionY
                    lineView.animations.update(index)
                    if (lineView.visibility != View.VISIBLE) {
                        lineView.visibility = View.VISIBLE
                    }
                } else {
                    if (lineView.visibility != View.GONE) {
                        lineView.visibility = View.GONE
                    }
                    lineView.animations.updateImmediately(index)
                }
            }
        } else {
            lyricsView.forEach { child: View ->
                val lineView = child as? LyricsLineView ?: return@forEach
                lineView.textOffset = 0f
                lineView.animations.update(index, true)
            }
        }
    }

    fun release() {
        syncJob?.cancel()
        scrollListenerJob?.cancel()
        scope.cancel()
    }

    private fun getCurrentLyricsLineIndex(position: Long): Int {
        val currentLyrics = lyrics.value
        if (currentLyrics.lyrics.isEmpty()) return 0
        val line = currentLyrics.lyrics.indexOfLast { it.timestamp <= position }
        return if (line != -1) line else 0
    }
}
