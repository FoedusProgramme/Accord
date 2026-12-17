package uk.akane.accord.ui.components.player

import android.content.Context
import android.animation.ValueAnimator
import android.content.BroadcastReceiver
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.ResolveInfo
import android.media.AudioManager
import android.media.MediaRouter2
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.AttributeSet
import android.util.Log
import android.view.View
import android.view.WindowInsets
import android.widget.Button
import android.widget.ImageView
import android.widget.Toast
import androidx.appcompat.content.res.AppCompatResources
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.doOnLayout
import androidx.core.view.marginBottom
import androidx.core.view.marginLeft
import androidx.core.view.marginRight
import androidx.core.view.marginTop
import androidx.core.view.updateLayoutParams
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import coil3.asDrawable
import coil3.imageLoader
import coil3.request.Disposable
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.error
import coil3.request.fallback
import coil3.size.Scale
import coil3.toBitmap
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.common.util.concurrent.Futures
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uk.akane.accord.R
import uk.akane.accord.logic.dp
import uk.akane.accord.logic.player.AppleMusicFeatures
import uk.akane.accord.logic.player.AudioFormatDetector
import uk.akane.accord.logic.player.SmartMixes
import uk.akane.accord.logic.services.PlaybackService
import uk.akane.accord.logic.inverseLerp
import uk.akane.accord.logic.playOrPause
import uk.akane.accord.logic.setTextAnimation
import uk.akane.accord.logic.utils.CalculationUtils.convertDurationToTimeStamp
import uk.akane.accord.logic.utils.CalculationUtils.lerp
import uk.akane.accord.ui.adapters.QueueItemTouchHelperCallback
import uk.akane.accord.ui.adapters.QueuePreviewAdapter
import uk.akane.accord.ui.MainActivity
import uk.akane.accord.ui.adapters.QueueItem
import uk.akane.accord.ui.adapters.browse.PlaylistAdapter
import uk.akane.accord.ui.components.FadingVerticalEdgeLayout
import uk.akane.accord.ui.components.lyrics.LyricsViewModel
import uk.akane.cupertino.widget.OverlayTextView
import uk.akane.cupertino.widget.button.AnimatedVectorButton
import uk.akane.cupertino.widget.button.OverlayBackgroundButton
import uk.akane.cupertino.widget.button.OverlayButton
import uk.akane.cupertino.widget.button.OverlayPillButton
import uk.akane.cupertino.widget.button.StarTransformButton
import uk.akane.cupertino.widget.button.StateAnimatedVectorButton
import uk.akane.cupertino.widget.divider.OverlayDivider
import uk.akane.cupertino.widget.image.OverlayHintView
import uk.akane.cupertino.widget.image.SimpleImageView
import uk.akane.cupertino.widget.slider.OverlaySlider
import uk.akane.cupertino.widget.special.BlendView
import uk.akane.cupertino.widget.utils.AnimationUtils
import uk.akane.cupertino.widget.utils.AnimationUtils.LONG_DURATION
import uk.akane.cupertino.widget.utils.AnimationUtils.MID_DURATION

class FullPlayer @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
    defStyleRes: Int = 0
) : ConstraintLayout(context, attrs, defStyleAttr, defStyleRes),
    FloatingPanelLayout.OnSlideListener, Player.Listener {

    private val activity
        get() = context as MainActivity
    private val instance: MediaController?
        get() = activity.getPlayer()

    private var initialMargin = IntArray(4)

    private var blendView: BlendView
    private var overlayDivider: OverlayDivider
    private var fadingEdgeLayout: FadingVerticalEdgeLayout
    private var lyricsBtn: Button
    private var volumeOverlaySlider: OverlaySlider
    private var progressOverlaySlider: OverlaySlider
    private var speakerHintView: OverlayHintView
    private var speakerFullHintView: OverlayHintView
    private var currentTimestampTextView: OverlayTextView
    private var leftTimestampTextView: OverlayTextView
    private var audioQualityBadgeView: View
    private var audioQualityIconView: ImageView
    private var audioQualityTextView: OverlayTextView
    private var coverSimpleImageView: SimpleImageView
    private var titleTextView: OverlayTextView
    private var subtitleTextView: OverlayTextView
    private var listOverlayButton: OverlayButton
    private var airplayOverlayButton: OverlayButton
    private var captionOverlayButton: OverlayButton
    private var starTransformButton: StarTransformButton
    private var controllerButton: StateAnimatedVectorButton
    private var previousButton: AnimatedVectorButton
    private var nextButton: AnimatedVectorButton
    private var ellipsisButton: OverlayBackgroundButton

    private var fullPlayerToolbar: FullPlayerToolbar
    private var queueContainer: View
    private var queueShuffleButton: OverlayPillButton
    private var queueRepeatButton: OverlayPillButton
    private var queueAutoplayButton: OverlayPillButton
    private var queueTextView: OverlayTextView
    private var queueRecyclerView: RecyclerView
    private var queueItemTouchHelper: ItemTouchHelper? = null

    private var lyricsViewModel: LyricsViewModel? = null
    private var audioFormatJob: Job? = null
    private var smartExtendJob: Job? = null
    private var currentFileBadge: AudioFormatDetector.AudioBadge? = null
    private var currentAudioBadge: AudioFormatDetector.AudioBadge? = null
    private var currentAudioFormats: AudioFormatDetector.AudioFormats? = null
    private val floatingPanelLayout: FloatingPanelLayout
        get() = parent as FloatingPanelLayout

    private var firstTime = false
    private var positionUpdateRunning = false
    private var isUserScrubbing = false
    private var isUserVolumeScrubbing = false
    private var coverBaseScale = 1F
    private var coverBaseTranslationX = 0F
    private var coverBaseTranslationY = 0F
    private var coverPauseScale = 1F
    private var coverPauseAnimator: ValueAnimator? = null
    private var maxDeviceVolume = 0
    private var volumeUpdateAnimator: ValueAnimator? = null
    private val audioManager by lazy {
        ContextCompat.getSystemService(context, AudioManager::class.java)
    }
    private var isVolumeReceiverRegistered = false
    private val volumeChangeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                "android.media.VOLUME_CHANGED_ACTION",
                "android.media.MASTER_VOLUME_CHANGED_ACTION",
                "android.media.MASTER_MUTE_CHANGED_ACTION",
                "android.media.STREAM_MUTE_CHANGED_ACTION" -> updateVolumeSlider()
            }
        }
    }
    private val positionUpdateRunnable = object : Runnable {
        override fun run() {
            updateProgressDisplay()
            if (positionUpdateRunning) {
                postDelayed(this, POSITION_UPDATE_INTERVAL_MS)
            }
        }
    }

    init {
        inflate(context, R.layout.layout_full_player, this)

        blendView = findViewById(R.id.blend_view)
        overlayDivider = findViewById(R.id.divider)
        fadingEdgeLayout = findViewById(R.id.fading)
        lyricsBtn = findViewById(R.id.lyrics)
        volumeOverlaySlider = findViewById(R.id.volume_slider)
        progressOverlaySlider = findViewById(R.id.progressBar)
        speakerHintView = findViewById(R.id.speaker_hint)
        speakerFullHintView = findViewById(R.id.speaker_full_hint)
        currentTimestampTextView = findViewById(R.id.current_timestamp)
        leftTimestampTextView = findViewById(R.id.left_timeStamp)
        audioQualityBadgeView = findViewById(R.id.audio_quality_badge)
        audioQualityIconView = findViewById(R.id.audio_quality_icon)
        audioQualityTextView = findViewById(R.id.audio_quality_text)
        coverSimpleImageView = findViewById(R.id.cover)
        titleTextView = findViewById(R.id.title)
        subtitleTextView = findViewById(R.id.subtitle)
        listOverlayButton = findViewById(R.id.list)
        airplayOverlayButton = findViewById(R.id.airplay)
        captionOverlayButton = findViewById(R.id.caption)
        starTransformButton = findViewById(R.id.star)
        ellipsisButton = findViewById(R.id.ellipsis)
        controllerButton = findViewById(R.id.main_control_btn)
        previousButton = findViewById(R.id.backward_btn)
        nextButton = findViewById(R.id.forward_btn)
        fullPlayerToolbar = findViewById(R.id.full_player_tool_bar)
        queueContainer = findViewById(R.id.queue_container)
        queueShuffleButton = findViewById(R.id.btnShuffle)
        queueRepeatButton = findViewById(R.id.btnRepeat)
        queueAutoplayButton = findViewById(R.id.btnAutoplay)
        queueTextView = findViewById(R.id.queue)
        queueRecyclerView = findViewById(R.id.queue_list)
        queueRecyclerView.layoutManager = LinearLayoutManager(context)
        val queueAdapter = QueuePreviewAdapter(
            mutableListOf(),
            blendView,
            { from, to ->
                instance?.moveMediaItem(from, to)
            },
            { index ->
                instance?.seekTo(index, C.TIME_UNSET)
                instance?.play()
            },
            object : QueuePreviewAdapter.DragStartListener {
                override fun onStartDrag(viewHolder: RecyclerView.ViewHolder) {
                    queueItemTouchHelper?.startDrag(viewHolder)
                }
            }
        )
        queueRecyclerView.adapter = queueAdapter
        queueItemTouchHelper = ItemTouchHelper(QueueItemTouchHelperCallback(queueAdapter)).apply {
            attachToRecyclerView(queueRecyclerView)
        }
        queueContainer.doOnLayout {
            queueEnterOffset = resolveQueueEnterOffset()
        }

        ellipsisButton.setOnCheckedChangeListener { v, checked ->
            callUpPlayerPopupMenu(v)
        }

        ellipsisButton.setOnLongClickListener {
            // TODO tell floating panel to intercept gesture
            callUpPlayerPopupMenu(it)
            true
        }

        fullPlayerToolbar.setOnEllipsisCheckedChangeListener(
            OverlayBackgroundButton.OnCheckedChangeListener { button, _ ->
                callUpPlayerPopupMenu(button)
            }
        )
        starTransformButton.setOnClickListener {
            toggleFavoriteForCurrentSong()
        }
        fullPlayerToolbar.setOnStarClickListener {
            toggleFavoriteForCurrentSong()
        }

        clipToOutline = true

        fadingEdgeLayout.visibility = GONE
        queueContainer.visibility = INVISIBLE
        lyricsViewModel = LyricsViewModel(context).apply {
            attach(
                view = fadingEdgeLayout,
                positionProvider = { instance?.currentPosition ?: 0L },
                onSeek = { timestamp ->
                    instance?.seekTo(timestamp)
                }
            )
            setSemanticLyrics(PlaybackService.instanceForWidgetAndLyricsOnly?.lyrics)
        }

        lyricsBtn.setOnClickListener {
            fadingEdgeLayout.visibility = VISIBLE
            lyricsViewModel?.attach(
                view = fadingEdgeLayout,
                positionProvider = { instance?.currentPosition ?: 0L },
                onSeek = { timestamp -> instance?.seekTo(timestamp) }
            )
            lyricsBtn.visibility = GONE
        }

        volumeOverlaySlider.addEmphasizeListener(object : OverlaySlider.EmphasizeListener {
            override fun onEmphasizeProgressLeft(translationX: Float) {
                speakerHintView.translationX = -translationX
            }

            override fun onEmphasizeProgressRight(translationX: Float) {
                speakerFullHintView.translationX = translationX
            }

            override fun onEmphasizeAll(fraction: Float) {
                speakerHintView.transformValue = fraction
                speakerFullHintView.transformValue = fraction
            }

            override fun onEmphasizeStartLeft() {
                speakerHintView.playAnim()
            }

            override fun onEmphasizeStartRight() {
                speakerFullHintView.playAnim()
            }
        })
        volumeOverlaySlider.addValueChangeListener(object : OverlaySlider.ValueChangeListener {
            override fun onStartTracking(slider: OverlaySlider) {
                isUserVolumeScrubbing = true
                volumeUpdateAnimator?.cancel()
            }

            override fun onValueChanged(slider: OverlaySlider, value: Float, fromUser: Boolean) {
                if (!fromUser) return
                setDeviceVolume(value.toInt())
            }

            override fun onStopTracking(slider: OverlaySlider) {
                setDeviceVolume(slider.value.toInt())
                isUserVolumeScrubbing = false
            }
        })

        progressOverlaySlider.addEmphasizeListener(object : OverlaySlider.EmphasizeListener {
            override fun onEmphasizeVertical(translationX: Float, translationY: Float) {
                currentTimestampTextView.translationY = translationY
                currentTimestampTextView.translationX = -translationX
                leftTimestampTextView.translationY = translationY
                leftTimestampTextView.translationX = translationX
                audioQualityBadgeView.translationY = translationY
            }
        })

        audioQualityBadgeView.setOnClickListener {
            showAudioQualityDialog()
        }

        progressOverlaySlider.addValueChangeListener(object : OverlaySlider.ValueChangeListener {
            override fun onStartTracking(slider: OverlaySlider) {
                isUserScrubbing = true
                stopPositionUpdates()
            }

            override fun onValueChanged(slider: OverlaySlider, value: Float, fromUser: Boolean) {
                if (!fromUser) return
                val duration = resolveDurationMs() ?: return
                updateProgressTexts(value.toLong(), duration)
            }

            override fun onStopTracking(slider: OverlaySlider) {
                val duration = resolveDurationMs()
                if (duration != null) {
                    val position = slider.value.toLong().coerceIn(0L, duration)
                    instance?.seekTo(position)
                    updateProgressTexts(position, duration)
                }
                isUserScrubbing = false
                if (instance?.isPlaying == true) {
                    startPositionUpdates()
                } else {
                    updateProgressDisplay()
                }
            }
        })

        coverSimpleImageView.doOnLayout {
            Log.d(TAG, "csi: ${coverSimpleImageView.left}, ${coverSimpleImageView.top}")
            if (coverSimpleImageView.width > 0 && coverSimpleImageView.height > 0) {
                floatingPanelLayout.setupTransitionImageView(
                    coverSimpleImageView.width,
                    coverSimpleImageView.height,
                    coverSimpleImageView.left,
                    coverSimpleImageView.top,
                    AppCompatResources.getDrawable(context, R.drawable.default_cover)!!.toBitmap()
                )
            }

            updateTransitionTargetForContentType(contentType)
            if (lastDisposable == null && instance?.currentMediaItem != null) {
                loadCoverForImageView()
            }
        }

        listOverlayButton.setOnClickListener {
            val nextType = if (listOverlayButton.isChecked) ContentType.PLAYLIST else ContentType.NORMAL
            Log.d(TAG, "ContentType: $nextType")
            contentType = nextType
        }

        captionOverlayButton.setOnClickListener {
            val nextType = if (captionOverlayButton.isChecked) ContentType.LYRICS else ContentType.NORMAL
            Log.d(TAG, "ContentType: $nextType")
            contentType = nextType
        }

        queueRepeatButton.setOnClickListener {
            val controller = instance ?: return@setOnClickListener
            val nextRepeatMode = when (controller.repeatMode) {
                Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                Player.REPEAT_MODE_ONE -> Player.REPEAT_MODE_OFF
                else -> Player.REPEAT_MODE_OFF
            }
            controller.repeatMode = nextRepeatMode
            updateRepeatButton(nextRepeatMode)
        }

        queueShuffleButton.setOnClickListener {
            val controller = instance ?: return@setOnClickListener
            val nextShuffle = !controller.shuffleModeEnabled
            controller.shuffleModeEnabled = nextShuffle
            queueShuffleButton.isChecked = nextShuffle
        }

        queueAutoplayButton.isChecked = AppleMusicFeatures.isAutoplayEnabled(context)
        queueAutoplayButton.setOnClickListener {
            val nextAutoplay = !AppleMusicFeatures.isAutoplayEnabled(context)
            AppleMusicFeatures.setAutoplayEnabled(context, nextAutoplay)
            queueAutoplayButton.isChecked = nextAutoplay
        }

        airplayOverlayButton.setOnClickListener {
            airplayOverlayButton.isChecked = false
            startSystemMediaControl()
        }

        activity.controllerViewModel.customCommandListeners.addCallback(activity.lifecycle) { _, command, _ ->
            when (command.customAction) {
                PlaybackService.SERVICE_GET_LYRICS -> {
                    lyricsViewModel?.setSemanticLyrics(PlaybackService.instanceForWidgetAndLyricsOnly?.lyrics)
                    Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
                PlaybackService.SERVICE_GET_AUDIO_FORMAT -> {
                    queryLiveAudioFormat()
                    Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
                else -> {
                    Futures.immediateFuture(SessionResult(SessionResult.RESULT_ERROR_NOT_SUPPORTED))
                }
            }
        }

        activity.controllerViewModel.addControllerCallback(activity.lifecycle) { _, _ ->
            firstTime = true
            instance?.addListener(this@FullPlayer)
            onRepeatModeChanged(instance?.repeatMode ?: Player.REPEAT_MODE_OFF)
            onShuffleModeEnabledChanged(instance?.shuffleModeEnabled == true)
            onPlaybackStateChanged(instance?.playbackState ?: Player.STATE_IDLE)
            instance?.currentTimeline?.let {
                onTimelineChanged(it, Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED)
            }
            onMediaItemTransition(
                instance?.currentMediaItem,
                Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED
            )
            onMediaMetadataChanged(instance?.mediaMetadata ?: MediaMetadata.EMPTY)
            updateVolumeSlider()
            firstTime = false
        }

        controllerButton.setOnClickListener {
            instance?.playOrPause()
        }

        previousButton.setOnClickListener {
            instance?.seekToPrevious()
        }
        nextButton.setOnClickListener {
            instance?.seekToNext()
        }

        doOnLayout {
            floatingPanelLayout.addOnSlideListener(this)

            finalTranslationX = 32.dp.px - coverSimpleImageView.left
            finalTranslationY = (20 - 18).dp.px
            finalScale = if (coverSimpleImageView.height > 0) {
                74.dp.px / coverSimpleImageView.height
            } else {
                1F
            }
        }

        updateVolumeSlider()
    }

    private fun startSystemMediaControl() {
        if (Build.VERSION.SDK_INT >= 34) {
            val mediaRouter2 = MediaRouter2.getInstance(context)
            val opened = runCatching { mediaRouter2.showSystemOutputSwitcher() }.getOrDefault(false)
            if (opened) return
        }
        val intent = Intent().apply {
            action = "com.android.systemui.action.LAUNCH_MEDIA_OUTPUT_DIALOG"
            setPackage("com.android.systemui")
            putExtra("package_name", context.packageName)
        }
        if (startNativeMediaDialog(intent)) return

        val fallbackOpened = runCatching {
            context.startActivity(Intent(Settings.Panel.ACTION_VOLUME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        }.getOrDefault(false)
        if (!fallbackOpened) {
            Toast.makeText(context, R.string.media_control_text_error, Toast.LENGTH_SHORT).show()
        }
    }

    private fun startNativeMediaDialog(intent: Intent): Boolean {
        val resolveInfoList: List<ResolveInfo> =
            context.packageManager.queryIntentActivities(intent, 0)
        for (resolveInfo in resolveInfoList) {
            val activityInfo = resolveInfo.activityInfo
            val applicationInfo: ApplicationInfo? = activityInfo?.applicationInfo
            if (applicationInfo != null && (applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0) {
                context.startActivity(intent)
                return true
            }
        }
        return false
    }

    private var finalTranslationX = 0F
    private var finalTranslationY = 0F
    private var initialCoverRadius =
        resources.getDimensionPixelSize(R.dimen.full_cover_radius).toFloat()
    private var endCoverRadius = 22.dp.px
    private var initialElevation = 24.dp.px
    private var finalScale = 0F
    private val queueCoverRadius = 5.dp.px
    private var queueEnterOffset = 0f
    private val queueStartFraction = 1F / 1.2F

    private fun updateTransitionTargetForContentType(value: ContentType) {
        val isOverlay = value == ContentType.PLAYLIST || value == ContentType.LYRICS
        val targetView = if (isOverlay) {
            fullPlayerToolbar.getCoverView()
        } else {
            coverSimpleImageView
        }
        val lockCornerRadius = isOverlay
        val targetRadius = if (lockCornerRadius) queueCoverRadius else 0F
        val targetElevation = if (isOverlay) null else initialElevation

        val update = {
            floatingPanelLayout.updateTransitionTarget(
                targetView,
                targetRadius,
                lockCornerRadius,
                targetElevation
            )
        }
        if (targetView.isLaidOut) {
            update()
        } else {
            targetView.doOnLayout { update() }
        }
    }

    private fun updateRepeatButton(repeatMode: Int) {
        val iconRes = if (repeatMode == Player.REPEAT_MODE_ONE) {
            R.drawable.ic_nowplaying_repeat_one
        } else {
            R.drawable.ic_nowplaying_repeat
        }
        queueRepeatButton.setIconResource(iconRes)
        queueRepeatButton.isChecked = repeatMode != Player.REPEAT_MODE_OFF
    }

    private fun toggleFavoriteForCurrentSong() {
        val mediaItem = instance?.currentMediaItem ?: return
        val key = buildSongKey(mediaItem)
        val keys = PlaylistAdapter.loadFavoriteKeys(context)
        val isFavorite = keys.contains(key)
        if (isFavorite) {
            keys.removeAll { it == key }
        } else {
            keys.add(0, key)
        }
        PlaylistAdapter.saveFavoriteKeys(context, keys)
        updateFavoriteButtons(!isFavorite)
        activity.updateLibrary()
    }

    private fun syncFavoriteButtonsForCurrentItem() {
        val mediaItem = instance?.currentMediaItem ?: return updateFavoriteButtons(false)
        val key = buildSongKey(mediaItem)
        val keys = PlaylistAdapter.loadFavoriteKeys(context)
        updateFavoriteButtons(keys.contains(key))
    }

    private fun updateFavoriteButtons(checked: Boolean) {
        if (starTransformButton.isChecked != checked) {
            starTransformButton.toggle()
        }
        fullPlayerToolbar.setStarChecked(checked)
    }

    private fun buildSongKey(item: MediaItem): String {
        val mediaId = item.mediaId
        if (mediaId.isNotBlank()) return mediaId
        return item.localConfiguration?.uri?.toString() ?: item.hashCode().toString()
    }

    private fun resolveDurationMs(): Long? {
        val duration = instance?.contentDuration
        if (duration != null && duration != C.TIME_UNSET) {
            return duration
        }
        return instance?.currentMediaItem?.mediaMetadata?.durationMs?.takeIf { it > 0L }
    }

    private fun resolveMaxDeviceVolume(): Int {
        if (maxDeviceVolume <= 0) {
            maxDeviceVolume = audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 0
        }
        return maxDeviceVolume
    }

    private fun resolveDeviceVolume(): Int {
        val controller = instance
        return if (controller != null && controller.isCommandAvailable(Player.COMMAND_GET_DEVICE_VOLUME)) {
            controller.deviceVolume
        } else {
            audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0
        }
    }

    private fun updateVolumeSlider(volume: Int? = null) {
        if (isUserVolumeScrubbing) return
        val maxVolume = resolveMaxDeviceVolume()
        if (maxVolume <= 0) return

        volumeOverlaySlider.valueFrom = 0f
        volumeOverlaySlider.valueTo = maxVolume.toFloat()
        val currentVolume = (volume ?: resolveDeviceVolume()).coerceIn(0, maxVolume).toFloat()
        animateVolumeSliderTo(currentVolume)
    }

    private fun setDeviceVolume(volume: Int) {
        val maxVolume = resolveMaxDeviceVolume()
        if (maxVolume <= 0) return
        val boundedVolume = volume.coerceIn(0, maxVolume)
        val controller = instance
        if (controller != null && controller.isCommandAvailable(Player.COMMAND_SET_DEVICE_VOLUME_WITH_FLAGS )) {
            controller.setDeviceVolume(boundedVolume, 0)
        } else {
            audioManager?.setStreamVolume(AudioManager.STREAM_MUSIC, boundedVolume, 0)
        }
    }

    private fun animateVolumeSliderTo(targetValue: Float) {
        val startValue = volumeOverlaySlider.value
        if (startValue == targetValue) return
        volumeUpdateAnimator?.cancel()
        volumeUpdateAnimator = ValueAnimator.ofFloat(startValue, targetValue).apply {
            duration = LONG_DURATION
            interpolator = AnimationUtils.easingStandardInterpolator
            addUpdateListener {
                volumeOverlaySlider.value = it.animatedValue as Float
                volumeOverlaySlider.invalidate()
            }
            start()
        }
    }

    private fun updateProgressTexts(positionMs: Long, durationMs: Long) {
        val safeDuration = durationMs.coerceAtLeast(1L)
        val boundedPosition = positionMs.coerceIn(0L, safeDuration)
        val remaining = (safeDuration - boundedPosition).coerceAtLeast(0L)

        currentTimestampTextView.text = convertDurationToTimeStamp(boundedPosition)
        leftTimestampTextView.text =
            context.getString(R.string.time_remaining, convertDurationToTimeStamp(remaining))
    }

    private fun updateProgressDisplay() {
        val mediaDuration = resolveDurationMs()
        val currentPosition = instance?.currentPosition ?: 0L
        if (mediaDuration == null || instance?.mediaItemCount == 0) {
            val placeholder = context.getString(R.string.default_duration)
            currentTimestampTextView.text = placeholder
            leftTimestampTextView.text = placeholder
            progressOverlaySlider.valueTo = 1f
            progressOverlaySlider.value = 0f
            progressOverlaySlider.invalidate()
            return
        }

        if (isUserScrubbing) return

        val safeDuration = mediaDuration.coerceAtLeast(1L)
        val boundedPosition = currentPosition.coerceIn(0L, safeDuration)

        updateProgressTexts(boundedPosition, safeDuration)
        progressOverlaySlider.valueTo = safeDuration.toFloat()
        progressOverlaySlider.value = boundedPosition.toFloat()
        progressOverlaySlider.invalidate()
    }

    private fun startPositionUpdates() {
        if (positionUpdateRunning) return
        positionUpdateRunning = true
        removeCallbacks(positionUpdateRunnable)
        post(positionUpdateRunnable)
    }

    private fun stopPositionUpdates() {
        positionUpdateRunning = false
        removeCallbacks(positionUpdateRunnable)
    }

    private fun animateCoverChange(fraction: Float) {
        coverBaseTranslationX = lerp(0f, finalTranslationX, fraction)
        coverBaseTranslationY = lerp(0f, finalTranslationY, fraction)
        coverSimpleImageView.translationX = coverBaseTranslationX
        coverSimpleImageView.translationY = coverBaseTranslationY
        coverSimpleImageView.pivotX = 0F
        coverSimpleImageView.pivotY = 0F
        coverBaseScale = lerp(1f, finalScale, fraction)
        applyCoverScale()
        coverSimpleImageView.elevation = lerp(initialElevation, 5f.dp.px, fraction)
        coverSimpleImageView.updateCornerRadius(
            lerp(
                initialCoverRadius,
                endCoverRadius,
                fraction
            ).toInt()
        )

        coverSimpleImageView.visibility = if (fraction == 1F) INVISIBLE else VISIBLE

        val coverTranslationY =
            coverBaseTranslationY - coverSimpleImageView.height * (1f - coverBaseScale)
        titleTextView.translationY = coverTranslationY
        starTransformButton.translationY = coverTranslationY
        ellipsisButton.translationY = coverTranslationY
        subtitleTextView.translationY = coverTranslationY

        val quickFraction = (fraction * 1.2f).coerceIn(0F, 1F)
        titleTextView.alpha = lerp(1F, 0F, quickFraction)
        subtitleTextView.alpha = lerp(1F, 0F, quickFraction)
        starTransformButton.alpha = lerp(1F, 0F, quickFraction)
        ellipsisButton.alpha = lerp(1F, 0F, quickFraction)

        fullPlayerToolbar.animateFade(fraction)
        when (contentType) {
            ContentType.PLAYLIST -> animateQueuePanel(fraction)
            ContentType.LYRICS -> animateLyricsPanel(fraction)
            ContentType.NORMAL -> {
                if (queueContainer.visibility == VISIBLE) animateQueuePanel(fraction)
                if (fadingEdgeLayout.visibility == VISIBLE) animateLyricsPanel(fraction)
            }
        }
    }

    private fun animateLyricsPanel(fraction: Float) {
        val lyricsFraction = inverseLerp(queueStartFraction, 1F, fraction, clamp = true)
        if (lyricsFraction <= 0F) {
            fadingEdgeLayout.visibility = GONE
            fadingEdgeLayout.alpha = 0F
            return
        }
        fadingEdgeLayout.visibility = VISIBLE
        fadingEdgeLayout.alpha = lyricsFraction
    }

    private fun resolveQueueEnterOffset(): Float {
        // Animate from just above the seekbar, not from title area
        val progressBarTop = progressOverlaySlider.top.toFloat()
        val queueContainerBottom = queueContainer.bottom.toFloat()

        // Offset to move queue container so its top aligns with progressBar top
        return progressBarTop - queueContainerBottom
    }

    private fun animateQueuePanel(fraction: Float) {
        val queueFraction = inverseLerp(queueStartFraction, 1F, fraction, clamp = true)
        if (queueFraction <= 0F) {
            queueEnterOffset = resolveQueueEnterOffset()
            queueContainer.translationY = queueEnterOffset
            queueContainer.visibility = INVISIBLE
            setQueueChildrenAlpha(0F)
            return
        }

        queueContainer.visibility = VISIBLE
        // Simply animate from start offset to 0 (final position)
        queueContainer.translationY = lerp(queueEnterOffset, 0F, queueFraction)
        setQueueChildrenAlpha(queueFraction)
    }

    private fun setQueueChildrenAlpha(alpha: Float) {
        queueShuffleButton.alpha = alpha
        queueRepeatButton.alpha = alpha
        queueAutoplayButton.alpha = alpha
        queueTextView.alpha = alpha
        queueRecyclerView.alpha = alpha
    }

    private fun callUpPlayerPopupMenu(v: View) {
        val anchorView = if (contentType == ContentType.PLAYLIST) {
            fullPlayerToolbar.getEllipsisView()
        } else {
            v
        }
        val showBelow = contentType == ContentType.PLAYLIST
        PlayerPopupMenu.show(
            host = floatingPanelLayout,
            anchorView = anchorView,
            showBelow = showBelow,
            activity = activity,
            onFavoriteToggle = { toggleFavoriteForCurrentSong() }
        ) {
            ellipsisButton.isChecked = false
            fullPlayerToolbar.setEllipsisChecked(false)
        }
    }

    override fun dispatchApplyWindowInsets(platformInsets: WindowInsets): WindowInsets {
        if (initialMargin[3] != 0) return super.dispatchApplyWindowInsets(platformInsets)
        val insets = WindowInsetsCompat.toWindowInsetsCompat(platformInsets)
        val floatingInsets = insets.getInsets(
            WindowInsetsCompat.Type.systemBars()
                    or WindowInsetsCompat.Type.displayCutout()
        )
        if (floatingInsets.bottom != 0) {
            initialMargin = intArrayOf(
                marginLeft,
                marginTop + floatingInsets.top,
                marginRight,
                marginBottom + floatingInsets.bottom
            )
            Log.d(TAG, "initTop: ${initialMargin[1]}")
            overlayDivider.updateLayoutParams<MarginLayoutParams> {
                topMargin = initialMargin[1] + overlayDivider.marginTop
            }
        }
        Log.d(
            TAG,
            "marginBottom: ${marginBottom}, InsetsBottom: ${floatingInsets.bottom}, marginTop: ${floatingInsets.top}"
        )
        return super.dispatchApplyWindowInsets(platformInsets)
    }

    override fun onSlideStatusChanged(status: FloatingPanelLayout.SlideStatus) {
        when (status) {
            FloatingPanelLayout.SlideStatus.EXPANDED -> {
                coverSimpleImageView.alpha = 1F
            }

            else -> {
                coverSimpleImageView.alpha = 0F
            }
        }
    }

    var previousState = false
    fun freeze() {
        previousState = blendView.isRunning
        blendView.stopRotationAnimation()
    }

    fun unfreeze() {
        // TODO: Make it on demand
        if (previousState) {
            blendView.startRotationAnimation()
        } else {
            blendView.stopRotationAnimation()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        Log.d(TAG, "onMeasured")
    }

    override fun onSlide(value: Float) {
        if (contentType == ContentType.PLAYLIST || contentType == ContentType.LYRICS) {
            fullPlayerToolbar.getCoverView().alpha = if (value >= 1F) 1F else 0F
        }
    }

    private var transformationFraction = 0F

    private var contentType = ContentType.NORMAL
        set(value) {
            val previous = field
            field = value
            when (value) {
                ContentType.LYRICS -> {
                    listOverlayButton.isChecked = false
                    queueContainer.visibility = INVISIBLE
                    fadingEdgeLayout.visibility = VISIBLE
                    fadingEdgeLayout.bringToFront()
                    lyricsViewModel?.setSemanticLyrics(
                        PlaybackService.instanceForWidgetAndLyricsOnly?.lyrics
                    )
                    if (previous == ContentType.PLAYLIST) {
                        transformationFraction = 1F
                        animateCoverChange(1F)
                        updateTransitionTargetForContentType(ContentType.LYRICS)
                    } else {
                        fadingEdgeLayout.alpha = 0F
                        AnimationUtils.createValAnimator(
                            transformationFraction, 1F,
                            duration = MID_DURATION,
                            doOnEnd = { updateTransitionTargetForContentType(ContentType.LYRICS) }
                        ) {
                            transformationFraction = it
                            animateCoverChange(it)
                        }
                    }
                }

                ContentType.NORMAL -> {
                    listOverlayButton.isChecked = false
                    captionOverlayButton.isChecked = false
                    AnimationUtils.createValAnimator(
                        transformationFraction, 0F,
                        duration = MID_DURATION,
                        doOnEnd = {
                            queueContainer.visibility = INVISIBLE
                            fadingEdgeLayout.visibility = GONE
                            updateTransitionTargetForContentType(ContentType.NORMAL)
                        }
                    ) {
                        transformationFraction = it
                        animateCoverChange(it)
                    }
                }

                ContentType.PLAYLIST -> {
                    captionOverlayButton.isChecked = false
                    fadingEdgeLayout.visibility = GONE
                    queueContainer.visibility = VISIBLE
                    queueContainer.bringToFront()
                    if (previous == ContentType.LYRICS) {
                        transformationFraction = 1F
                        animateCoverChange(1F)
                        updateTransitionTargetForContentType(ContentType.PLAYLIST)
                    } else {
                        queueContainer.translationY = queueEnterOffset
                        setQueueChildrenAlpha(0F)
                        AnimationUtils.createValAnimator(
                            transformationFraction, 1F,
                            duration = MID_DURATION,
                            doOnEnd = { updateTransitionTargetForContentType(ContentType.PLAYLIST) }
                        ) {
                            transformationFraction = it
                            animateCoverChange(it)
                        }
                    }
                }
            }
            updateTransitionTargetForContentType(value)
        }

    private var lastDisposable: Disposable? = null

    override fun onMediaItemTransition(
        mediaItem: MediaItem?,
        reason: Int
    ) {
        fullPlayerToolbar.onMediaItemTransition(mediaItem, reason)
        if (instance?.mediaItemCount != 0) {
            lastDisposable?.dispose()
            lastDisposable = null
            loadCoverForImageView()

            titleTextView.setTextAnimation(
                mediaItem?.mediaMetadata?.title ?: "",
                skipAnimation = firstTime
            )
            subtitleTextView.setTextAnimation(
                mediaItem?.mediaMetadata?.artist ?: context.getString(R.string.default_artist),
                skipAnimation = firstTime
            )
            updateProgressDisplay()
            syncFavoriteButtonsForCurrentItem()
            refreshAudioQualityForCurrentItem(mediaItem)
            lyricsViewModel?.setSemanticLyrics(PlaybackService.instanceForWidgetAndLyricsOnly?.lyrics)
            if (mediaItem != null) {
                AppleMusicFeatures.recordPlayedSong(context, mediaItem)
                handleSmartSessionTransition(mediaItem)
            }
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                AppleMusicFeatures.consumeEndOfTrackSleepIfActive(instance)
            }
            val savedSpeed = AppleMusicFeatures.getPlaybackSpeed(context)
            if (instance?.playbackParameters?.speed != savedSpeed) {
                instance?.setPlaybackSpeed(savedSpeed)
            }
            val targetVol = if (AppleMusicFeatures.isSoundCheckEnabled(context)) 0.85f else 1.0f
            if (instance?.volume != targetVol) {
                instance?.volume = targetVol
            }
        } else {
            lastDisposable?.dispose()
            lastDisposable = null
            updateProgressDisplay()
            updateFavoriteButtons(false)
            clearAudioQualityBadge()
        }
    }

    private fun clearAudioQualityBadge() {
        audioFormatJob?.cancel()
        audioFormatJob = null
        currentFileBadge = null
        currentAudioBadge = null
        currentAudioFormats = null
        audioQualityBadgeView.visibility = GONE
    }

    private fun refreshAudioQualityForCurrentItem(mediaItem: MediaItem?) {
        audioFormatJob?.cancel()
        currentAudioFormats = null
        if (mediaItem == null) {
            clearAudioQualityBadge()
            return
        }
        val expectedId = mediaItem.mediaId
        audioFormatJob = activity.lifecycleScope.launch {
            val fileBadge = withContext(Dispatchers.IO) {
                AudioFormatDetector.inspectMediaItem(context, mediaItem)
            }
            if (instance?.currentMediaItem?.mediaId != expectedId) return@launch
            currentFileBadge = fileBadge
            applyAudioBadge(fileBadge)
            queryLiveAudioFormat()
        }
    }

    private fun queryLiveAudioFormat() {
        val controller = instance ?: return
        val expectedId = controller.currentMediaItem?.mediaId ?: return
        val future = runCatching {
            controller.sendCustomCommand(
                SessionCommand(PlaybackService.SERVICE_GET_AUDIO_FORMAT, Bundle.EMPTY),
                Bundle.EMPTY
            )
        }.getOrNull() ?: return
        future.addListener({
            val result = runCatching { future.get() }.getOrNull() ?: return@addListener
            if (result.resultCode != SessionResult.RESULT_SUCCESS) return@addListener
            if (instance?.currentMediaItem?.mediaId != expectedId) return@addListener
            val formats = AudioFormatDetector.parseAudioFormatsBundle(result.extras)
            currentAudioFormats = formats
            val info = AudioFormatDetector.detectAudioFormat(formats)
            val mergedBadge = AudioFormatDetector.badgeFromFormatInfo(info, currentFileBadge)
            if (mergedBadge != null) {
                applyAudioBadge(mergedBadge)
            }
        }, ContextCompat.getMainExecutor(context))
    }

    private fun applyAudioBadge(badge: AudioFormatDetector.AudioBadge?) {
        currentAudioBadge = badge
        if (badge == null || badge.label.isBlank()) {
            audioQualityBadgeView.visibility = GONE
            return
        }
        audioQualityTextView.text = badge.label
        when (badge.icon) {
            AudioFormatDetector.BadgeIcon.LOSSLESS -> {
                audioQualityIconView.setImageResource(R.drawable.ic_badge_lossless)
                audioQualityIconView.visibility = VISIBLE
            }
            AudioFormatDetector.BadgeIcon.DOLBY -> {
                audioQualityIconView.setImageResource(R.drawable.ic_badge_dolby)
                audioQualityIconView.visibility = VISIBLE
            }
            AudioFormatDetector.BadgeIcon.SURROUND -> {
                audioQualityIconView.setImageResource(R.drawable.ic_badge_surround)
                audioQualityIconView.visibility = VISIBLE
            }
            AudioFormatDetector.BadgeIcon.NONE -> {
                audioQualityIconView.visibility = GONE
            }
        }
        audioQualityBadgeView.contentDescription = badge.label
        audioQualityBadgeView.visibility = VISIBLE
    }

    private fun showAudioQualityDialog() {
        val badge = currentAudioBadge ?: return
        val signalPath = currentAudioFormats?.prettyToString(context)
        val message = buildString {
            append(badge.buildDetailSummary())
            if (!signalPath.isNullOrBlank()) {
                append("\n\n")
                append(signalPath.trim())
            }
        }
        MaterialAlertDialogBuilder(activity)
            .setTitle(badge.label)
            .setMessage(message)
            .setPositiveButton(android.R.string.ok, null)
            .show()
    }

    private fun handleSmartSessionTransition(mediaItem: MediaItem) {
        val session = SmartMixes.session ?: return
        val controller = instance ?: return

        // If the queue was replaced outside of playSongs(), the session is stale; drop it so a
        // normal album/playlist doesn't get smart-mix tracks appended at the end.
        if (controller.mediaItemCount == 0) return
        if (session.queuedIds.isNotEmpty()) {
            val currentIds = (0 until controller.mediaItemCount).map { controller.getMediaItemAt(it).mediaId }
            if (currentIds.none { it in session.queuedIds }) {
                SmartMixes.session = null
                return
            }
        }

        val note = session.announcements.remove(mediaItem.mediaId)
        if (!note.isNullOrBlank()) {
            Toast.makeText(context, note, Toast.LENGTH_LONG).show()
        }

        val remaining = (controller.mediaItemCount - 1) - controller.currentMediaItemIndex
        if (remaining <= 2 && smartExtendJob?.isActive != true) {
            val allSongs = activity.reader.songListFlow.value
            if (allSongs.isNotEmpty()) {
                val currentQueue = (0 until controller.mediaItemCount).map { controller.getMediaItemAt(it) }
                smartExtendJob = activity.lifecycleScope.launch {
                    val more = withContext(Dispatchers.Default) {
                        SmartMixes.extendSession(session, currentQueue, allSongs, count = 6)
                    }
                    if (SmartMixes.session !== session) return@launch
                    if (more.isEmpty()) return@launch
                    val c = instance ?: return@launch
                    val existingIds = (0 until c.mediaItemCount).map { c.getMediaItemAt(it).mediaId }.toSet()
                    val fresh = more.filter { it.mediaId !in existingIds }
                    if (fresh.isNotEmpty()) {
                        fresh.forEach { session.queuedIds.add(it.mediaId) }
                        c.addMediaItems(fresh)
                    }
                }
            }
        }
    }

    private fun loadCoverForImageView() {
        if (lastDisposable != null) {
            lastDisposable?.dispose()
            lastDisposable = null
            Log.e(TAG, "raced while loading cover in onMediaItemTransition?")
        }
        val mediaItem = instance?.currentMediaItem
        Log.d(TAG, "load cover for ${mediaItem?.mediaMetadata?.title} considered")
        if (coverSimpleImageView.width != 0 && coverSimpleImageView.height != 0) {
            Log.d(
                TAG,
                "load cover for ${mediaItem?.mediaMetadata?.title} at ${coverSimpleImageView.width} ${coverSimpleImageView.height}"
            )
            lastDisposable = context.imageLoader.enqueue(
                ImageRequest.Builder(context).apply {
                    data(mediaItem?.mediaMetadata?.artworkUri)
                    size(coverSimpleImageView.width, coverSimpleImageView.height)
                    scale(Scale.FILL)
                    error(R.drawable.default_cover)
                    fallback(R.drawable.default_cover)
                    target(onSuccess = {
                        val drawable = it.asDrawable(context.resources)
                        blendView.setImageBitmap(it.toBitmap())
                        coverSimpleImageView.setImageDrawable(drawable)
                        fullPlayerToolbar.setImageViewCover(drawable)
                        floatingPanelLayout.transitionImageView?.setImageDrawable(drawable)
                        floatingPanelLayout.setPreviewCover(drawable)
                    }, onError = {
                        val drawable = it?.asDrawable(context.resources)
                            ?: AppCompatResources.getDrawable(context, R.drawable.default_cover)
                        blendView.setImageBitmap(it?.toBitmap())
                        coverSimpleImageView.setImageDrawable(drawable)
                        fullPlayerToolbar.setImageViewCover(drawable)
                        floatingPanelLayout.transitionImageView?.setImageDrawable(drawable)
                        floatingPanelLayout.setPreviewCover(drawable)
                    }) // do not react to onStart() which sets placeholder
                    allowHardware(coverSimpleImageView.isHardwareAccelerated)
                }.build()
            )
        }
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        onPlaybackStateChanged(instance?.playbackState ?: Player.STATE_IDLE)
    }

    override fun onRepeatModeChanged(repeatMode: Int) {
        updateRepeatButton(repeatMode)
    }

    override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
        queueShuffleButton.isChecked = shuffleModeEnabled
    }

    override fun onPlaybackStateChanged(playbackState: @Player.State Int) {
        Log.d("FullPlayer", "onPlaybackStateChanged: $playbackState")
        val isPlaying = instance?.isPlaying == true
        updateCoverPauseScale(
            isPlaying = isPlaying,
            animate = !firstTime
        )
        if (isPlaying) {
            controllerButton.playAnimation(toPausedState = false, animate = !firstTime)
        } else if (playbackState != Player.STATE_BUFFERING) {
            controllerButton.playAnimation(toPausedState = true, animate = !firstTime)
        }
        if (isPlaying) {
            startPositionUpdates()
        } else {
            stopPositionUpdates()
            updateProgressDisplay()
            if (playbackState == Player.STATE_ENDED &&
                AppleMusicFeatures.isAutoplayEnabled(context) &&
                instance?.repeatMode == Player.REPEAT_MODE_OFF
            ) {
                val controller = instance
                val allSongs = activity.reader.songListFlow.value
                if (controller != null && allSongs.isNotEmpty()) {
                    val currentQueue = (0 until controller.mediaItemCount).map { controller.getMediaItemAt(it) }
                    val candidates = AppleMusicFeatures.buildAutoplayCandidates(
                        currentQueue = currentQueue,
                        seed = controller.currentMediaItem,
                        allSongs = allSongs
                    )
                    if (candidates.isNotEmpty()) {
                        val startIdx = controller.mediaItemCount
                        controller.addMediaItems(candidates)
                        controller.seekTo(startIdx, 0L)
                        controller.prepare()
                        controller.play()
                    }
                }
            }
        }
        /*
        if (instance?.isPlaying == true) {
            if (bottomSheetFullControllerButton.getTag(R.id.play_next) as Int? != 1) {
                bottomSheetFullControllerButton.icon =
                    AppCompatResources.getDrawable(
                        wrappedContext ?: context,
                        R.drawable.play_anim
                    )
                bottomSheetFullControllerButton.background =
                    AppCompatResources.getDrawable(context, R.drawable.bg_play_anim)
                bottomSheetFullControllerButton.icon.startAnimation()
                bottomSheetFullControllerButton.background.startAnimation()
                bottomSheetFullControllerButton.setTag(R.id.play_next, 1)
            }
            if (!isUserTracking) {
                progressDrawable.animate = true
            }
            if (!runnableRunning) {
                runnableRunning = true
                handler.postDelayed(positionRunnable, SLIDER_UPDATE_INTERVAL)
            }
            bottomSheetFullCover.startRotation()
        } else if (playbackState != Player.STATE_BUFFERING) {
            if (bottomSheetFullControllerButton.getTag(R.id.play_next) as Int? != 2) {
                bottomSheetFullControllerButton.icon =
                    AppCompatResources.getDrawable(
                        wrappedContext ?: context,
                        R.drawable.pause_anim
                    )
                bottomSheetFullControllerButton.background =
                    AppCompatResources.getDrawable(context, R.drawable.bg_pause_anim)
                bottomSheetFullControllerButton.icon.startAnimation()
                bottomSheetFullControllerButton.background.startAnimation()
                bottomSheetFullControllerButton.setTag(R.id.play_next, 2)
                bottomSheetFullCover.stopRotation()
            }
            if (!isUserTracking) {
                progressDrawable.animate = false
            }
        }

        */
    }

    private fun updateCoverPauseScale(isPlaying: Boolean, animate: Boolean) {
        val targetScale = if (isPlaying) 1F else PAUSED_COVER_SCALE
        if (coverPauseScale == targetScale) return
        coverPauseAnimator?.cancel()
        coverPauseAnimator = null
        if (!animate) {
            coverPauseScale = targetScale
            applyCoverScale()
            syncTransitionCoverScale()
            return
        }
        coverPauseAnimator = AnimationUtils.createValAnimator(
            coverPauseScale,
            targetScale,
            duration = LONG_DURATION,
            interpolator = AnimationUtils.easingStandardInterpolator
        ) {
            coverPauseScale = it
            applyCoverScale()
            syncTransitionCoverScale()
        }
    }

    private fun applyCoverScale() {
        val queueBlend = transformationFraction.coerceIn(0F, 1F)
        val effectivePauseScale = lerp(coverPauseScale, 1F, queueBlend)
        val scale = coverBaseScale * effectivePauseScale
        coverSimpleImageView.pivotX = 0F
        coverSimpleImageView.pivotY = 0F
        coverSimpleImageView.scaleX = scale
        coverSimpleImageView.scaleY = scale
        val pauseOffsetX =
            coverSimpleImageView.width * coverBaseScale * (1f - effectivePauseScale) / 2f
        val pauseOffsetY =
            coverSimpleImageView.height * coverBaseScale * (1f - effectivePauseScale) / 2f
        coverSimpleImageView.translationX = coverBaseTranslationX + pauseOffsetX
        coverSimpleImageView.translationY = coverBaseTranslationY + pauseOffsetY
    }

    private fun syncTransitionCoverScale() {
        if (!coverSimpleImageView.isLaidOut) return
        updateTransitionTargetForContentType(contentType)
    }

    override fun onDeviceVolumeChanged(volume: Int, muted: Boolean) {
        updateVolumeSlider(volume)
    }
    override fun onTimelineChanged(timeline: Timeline, reason: @Player.TimelineChangeReason Int) {
        if (reason == Player.TIMELINE_CHANGE_REASON_SOURCE_UPDATE) {
            updateProgressDisplay()
        }
        val window = Timeline.Window()
        val items = mutableListOf<QueueItem>()
        for (i in 0 until timeline.windowCount) {
            val w = timeline.getWindow(i, window)
            items.add(QueueItem(w.uid, w.mediaItem))
        }
        (queueRecyclerView.adapter as? QueuePreviewAdapter)?.updateItems(items)
    }

    override fun onDetachedFromWindow() {
        stopPositionUpdates()
        if (isVolumeReceiverRegistered) {
            runCatching { context.unregisterReceiver(volumeChangeReceiver) }
            isVolumeReceiverRegistered = false
        }
        super.onDetachedFromWindow()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (!isVolumeReceiverRegistered) {
            val filter = IntentFilter().apply {
                addAction("android.media.VOLUME_CHANGED_ACTION")
                addAction("android.media.MASTER_VOLUME_CHANGED_ACTION")
                addAction("android.media.MASTER_MUTE_CHANGED_ACTION")
                addAction("android.media.STREAM_MUTE_CHANGED_ACTION")
            }
            if (Build.VERSION.SDK_INT >= 33) {
                context.registerReceiver(volumeChangeReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                context.registerReceiver(volumeChangeReceiver, filter)
            }
            isVolumeReceiverRegistered = true
        }
    }

    /*
    override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
        val isHeart = (mediaMetadata.userRating as? HeartRating)?.isHeart == true
        if (bottomSheetFavoriteButton.isChecked != isHeart) {
            bottomSheetFavoriteButton.removeOnCheckedChangeListener(this)
            bottomSheetFavoriteButton.isChecked =
                (mediaMetadata.userRating as? HeartRating)?.isHeart == true
            bottomSheetFavoriteButton.addOnCheckedChangeListener(this)
        }
    }

    override fun onTimelineChanged(timeline: Timeline, reason: @Player.TimelineChangeReason Int) {
        if (reason == Player.TIMELINE_CHANGE_REASON_SOURCE_UPDATE) {
            updateDuration()
        }
    }

    private fun updateDuration() {
        val duration = instance?.contentDuration?.let { if (it == C.TIME_UNSET) null else it }
            ?: instance?.currentMediaItem?.mediaMetadata?.durationMs
        if (duration != null && duration.toInt() != bottomSheetFullSeekBar.max) {
            bottomSheetFullDuration.setTextAnimation(
                CalculationUtils.convertDurationToTimeStamp(duration)
            )
            val position =
                CalculationUtils.convertDurationToTimeStamp(instance?.currentPosition ?: 0)
            if (!isUserTracking) {
                bottomSheetFullSeekBar.max = duration.toInt()
                bottomSheetFullSeekBar.progress = instance?.currentPosition?.toInt() ?: 0
                bottomSheetFullSlider.valueTo = duration.toFloat().coerceAtLeast(1f)
                bottomSheetFullSlider.value =
                    min(instance?.currentPosition?.toFloat() ?: 0f, bottomSheetFullSlider.valueTo)
                bottomSheetFullPosition.text = position
            }
            bottomSheetFullLyricView.updateLyricPositionFromPlaybackPos()
        }
    }
     */

    enum class ContentType {
        LYRICS, NORMAL, PLAYLIST
    }

    companion object {
        const val TAG = "FullPlayer"
        private const val POSITION_UPDATE_INTERVAL_MS = 500L
        private const val PAUSED_COVER_SCALE = 0.84F
    }
}
