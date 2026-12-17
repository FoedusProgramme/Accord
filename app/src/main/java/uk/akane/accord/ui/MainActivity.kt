package uk.akane.accord.ui

import android.content.res.Resources
import android.os.Bundle
import android.view.RoundedCorner
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.MarginLayoutParams
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.BackEventCompat
import androidx.activity.viewModels
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentContainerView
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.card.MaterialCardView
import com.google.android.material.shape.CornerFamily
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.MediaItem
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import uk.akane.accord.logic.player.AppleMusicFeatures
import uk.akane.accord.logic.player.SmartMixes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uk.akane.accord.Accord
import uk.akane.accord.R
import uk.akane.accord.logic.enableEdgeToEdgeProperly
import uk.akane.accord.logic.isDarkMode
import uk.akane.accord.logic.isEssentialPermissionGranted
import uk.akane.accord.logic.utils.CalculationUtils.lerp
import uk.akane.accord.logic.utils.UiUtils
import uk.akane.accord.setupwizard.fragments.SetupWizardFragment
import uk.akane.accord.ui.components.player.FloatingPanelLayout
import uk.akane.accord.ui.fragments.BrowseFragment
import uk.akane.accord.ui.fragments.HomeFragment
import uk.akane.accord.ui.fragments.LibraryFragment
import uk.akane.accord.ui.fragments.SearchFragment
import uk.akane.accord.ui.viewmodels.MediaControllerViewModel
import uk.akane.cupertino.widget.navigation.FragmentSwitcherView
import uk.akane.cupertino.widget.utils.AnimationUtils

class MainActivity : AppCompatActivity() {
    companion object {
        const val DESIRED_BOTTOM_SHEET_OPEN_RATIO = 0.9f
        const val DESIRED_BOTTOM_SHEET_DISPLAY_RATIO = 0.85F

        const val PLAYBACK_AUTO_START_FOR_FGS = "AutoStartFgs"
        const val PLAYBACK_AUTO_PLAY_ID = "AutoStartId"
        const val PLAYBACK_AUTO_PLAY_POSITION = "AutoStartPos"
    }

    private lateinit var bottomNavigationView: BottomNavigationView
    private lateinit var floatingPanelLayout: FloatingPanelLayout
    private lateinit var shrinkContainerLayout: MaterialCardView
    private var screenCorners: UiUtils.ScreenCorners = UiUtils.ScreenCorners(0f, 0f, 0f, 0f)
    lateinit var fragmentSwitcherView: FragmentSwitcherView

    private var bottomInset: Int = 0
    private var bottomDefaultRadius: Int = 0

    private var bottomNavigationPanelColor: Int = 0

    private var isWindowColorSet: Boolean = false

    private var ready: Boolean = false
    private var isHandlingNowPlayingBack: Boolean = false
    private var nowPlayingBackStartFraction: Float = 0F

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        UiUtils.init(this)

        bottomDefaultRadius = resources.getDimensionPixelSize(R.dimen.bottom_panel_radius)
        bottomNavigationPanelColor = getColor(R.color.bottomNavigationPanelColor)

        installSplashScreen().setKeepOnScreenCondition { !ready }
        enableEdgeToEdgeProperly()

        lifecycle.addObserver(controllerViewModel)
        controllerViewModel.addControllerCallback(lifecycle) { controller, controllerLifecycle ->
            ready = true
        }

        setContentView(R.layout.activity_main)

        if (!isEssentialPermissionGranted()) {
            insertContainer(SetupWizardFragment {
                updateLibrary()
            })
        } else {
            updateLibrary()
        }

        bottomNavigationView = findViewById(R.id.bottom_nav)
        floatingPanelLayout = findViewById(R.id.floating)
        shrinkContainerLayout = findViewById(R.id.shrink_container)
        fragmentSwitcherView = findViewById(R.id.switcher)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackStarted(backEvent: BackEventCompat) {
                if (floatingPanelLayout.slideFraction > 0F) {
                    isHandlingNowPlayingBack = true
                    nowPlayingBackStartFraction = floatingPanelLayout.slideFraction
                    floatingPanelLayout.setSlideFraction(nowPlayingBackStartFraction)
                    return
                }
                if (backEvent.swipeEdge != BackEventCompat.EDGE_LEFT &&
                    backEvent.swipeEdge != BackEventCompat.EDGE_RIGHT
                ) return
                fragmentSwitcherView.startPredictiveBack()
                fragmentSwitcherView.updatePredictiveBack(backEvent.progress)
            }

            override fun handleOnBackProgressed(backEvent: BackEventCompat) {
                if (isHandlingNowPlayingBack) {
                    val progress = backEvent.progress.coerceIn(0F, 1F)
                    floatingPanelLayout.setSlideFraction(nowPlayingBackStartFraction * (1F - progress))
                    return
                }
                if (backEvent.swipeEdge != BackEventCompat.EDGE_LEFT &&
                    backEvent.swipeEdge != BackEventCompat.EDGE_RIGHT
                ) return
                fragmentSwitcherView.updatePredictiveBack(backEvent.progress)
            }

            override fun handleOnBackCancelled() {
                if (isHandlingNowPlayingBack) {
                    isHandlingNowPlayingBack = false
                    floatingPanelLayout.animateTo(nowPlayingBackStartFraction)
                    return
                }
                fragmentSwitcherView.cancelPredictiveBack()
            }

            override fun handleOnBackPressed() {
                if (isHandlingNowPlayingBack || floatingPanelLayout.slideFraction > 0F) {
                    isHandlingNowPlayingBack = false
                    floatingPanelLayout.collapse()
                    return
                }
                if (fragmentSwitcherView.commitPredictiveBack()) {
                    return
                }
                if (!fragmentSwitcherView.popBackTopFragmentIfExists()) {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                    isEnabled = true
                }
            }
        })

        fragmentSwitcherView.setup(
            this,
            listOf(
                HomeFragment(),
                BrowseFragment(),
                LibraryFragment(),
                SearchFragment()
            ),
            listOf(
                "Home",
                "Browse",
                "Library",
                "Search"
            )
        )

        bottomNavigationView.setOnItemSelectedListener { item ->
            fragmentSwitcherView.switchBaseFragment(
                when (item.itemId) {
                    R.id.home -> 0
                    R.id.browse -> 1
                    R.id.library -> 2
                    R.id.search -> 3
                    else -> throw IllegalArgumentException("Invalid itemId!")
                }
            )
            true
        }

        floatingPanelLayout.addOnSlideListener(object : FloatingPanelLayout.OnSlideListener {
            override fun onSlideStatusChanged(status: FloatingPanelLayout.SlideStatus) {
                when (status) {
                    FloatingPanelLayout.SlideStatus.EXPANDED -> {
                        if (!isDarkMode() &&
                            floatingPanelLayout.insetController.isAppearanceLightStatusBars) {
                            floatingPanelLayout.insetController
                                .isAppearanceLightStatusBars = false
                        }
                    }
                    FloatingPanelLayout.SlideStatus.COLLAPSED -> {
                        shrinkContainerLayout.apply {
                            scaleX = 1f
                            scaleY = 1f
                        }
                        if (!isDarkMode() && ! floatingPanelLayout.insetController.isAppearanceLightStatusBars) {
                            floatingPanelLayout.insetController
                                .isAppearanceLightStatusBars = true
                        }
                    }
                    FloatingPanelLayout.SlideStatus.SLIDING -> {
                        if (!isDarkMode() && ! floatingPanelLayout.insetController.isAppearanceLightStatusBars) {
                            floatingPanelLayout.insetController
                                .isAppearanceLightStatusBars = true
                        }
                    }
                }
            }

            override fun onSlide(value: Float) {
                if (!isWindowColorSet) {
                    findViewById<View>(R.id.main).setBackgroundColor(
                        getColor(R.color.windowColor)
                    )
                    isWindowColorSet = true
                }
                shrinkContainer(value, DESIRED_BOTTOM_SHEET_OPEN_RATIO)
                val cornerProgress = (screenCorners.getAvgRadius() - bottomDefaultRadius) * value + bottomDefaultRadius
                floatingPanelLayout.panelCornerRadius = cornerProgress
            }
        })

        ViewCompat.setOnApplyWindowInsetsListener(bottomNavigationView) { v, windowInsetsCompat ->
            val insets = windowInsetsCompat.getInsets(WindowInsetsCompat.Type.navigationBars())
            val windowInsets = windowInsetsCompat.toWindowInsets()!!
            screenCorners = UiUtils.ScreenCorners(
                (windowInsets.getRoundedCorner(RoundedCorner.POSITION_TOP_LEFT)?.radius ?: 0).toFloat(),
                (windowInsets.getRoundedCorner(RoundedCorner.POSITION_TOP_RIGHT)?.radius ?: 0).toFloat(),
                (windowInsets.getRoundedCorner(RoundedCorner.POSITION_BOTTOM_LEFT)?.radius ?: 0).toFloat(),
                (windowInsets.getRoundedCorner(RoundedCorner.POSITION_BOTTOM_RIGHT)?.radius ?: 0).toFloat()
            )

            shrinkContainerLayout.shapeAppearanceModel =
                shrinkContainerLayout.shapeAppearanceModel
                    .toBuilder()
                    .setTopLeftCorner(CornerFamily.ROUNDED, screenCorners.topLeft)
                    .setTopRightCorner(CornerFamily.ROUNDED, screenCorners.topRight)
                    .setBottomLeftCorner(CornerFamily.ROUNDED, screenCorners.bottomLeft)
                    .setBottomRightCorner(CornerFamily.ROUNDED, screenCorners.bottomRight)
                    .build()
            bottomInset = insets.bottom
            v.setPadding(
                v.paddingLeft,
                v.paddingTop,
                v.paddingRight,
                insets.bottom
            )
            windowInsetsCompat
        }

    }

    val bottomHeight: Int
        get() = bottomNavigationView.paddingBottom +
                resources.getDimensionPixelSize(R.dimen.bottom_nav_height_raw) +
                resources.getDimensionPixelSize(R.dimen.preview_player_height)

    private fun shrinkContainer(value: Float, ratio: Float) {
        shrinkContainerLayout.alpha = lerp(1f, 0.5f, value)
        shrinkContainerLayout.apply {
            scaleX = lerp(1f, ratio, value)
            scaleY = lerp(1f, ratio, value)
        }
    }

    private fun shrinkFloatingPanel(value: Float, ratio: Float) {
        floatingPanelLayout.alpha = lerp(1f, 0.5f, value)
        floatingPanelLayout.apply {
            scaleX = lerp(1f, ratio, value)
            scaleY = lerp(1f, ratio, value)
        }
    }

    private var containerId: Int = View.NO_ID

    private fun insertContainer(fragment: Fragment) {
        val container = FragmentContainerView(this).apply {
            id = View.generateViewId()
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            isClickable = true
            isFocusable = true
            isFocusableInTouchMode = true
        }

        containerId = container.id

        val rootView = findViewById<ViewGroup>(android.R.id.content)
        rootView.addView(container)

        container.post {
            supportFragmentManager.beginTransaction()
                .replace(container.id, fragment)
                .runOnCommit {
                    // Round corner handling
                    val containerCardView: MaterialCardView = container.findViewById(R.id.root_card_view)
                    containerCardView.shapeAppearanceModel =
                        containerCardView.shapeAppearanceModel
                            .toBuilder()
                            .setTopLeftCorner(CornerFamily.ROUNDED, screenCorners.topLeft)
                            .setTopRightCorner(CornerFamily.ROUNDED, screenCorners.topRight)
                            .setBottomLeftCorner(CornerFamily.ROUNDED, screenCorners.bottomLeft)
                            .setBottomRightCorner(
                                CornerFamily.ROUNDED,
                                screenCorners.bottomRight
                            )
                            .build()
                    val screenHeight =
                        Resources.getSystem().displayMetrics.heightPixels.toFloat()

                    containerCardView.updateLayoutParams<MarginLayoutParams> {
                        topMargin =
                            ((1F - DESIRED_BOTTOM_SHEET_DISPLAY_RATIO + 0.05F) / 2 * screenHeight).toInt()
                    }

                    containerCardView.translationY = screenHeight
                    containerCardView.setCardBackgroundColor(resources.getColor(R.color.setupWizardSurfaceColor, null))

                    containerCardView.post {

                        containerCardView.visibility = View.VISIBLE

                        AnimationUtils.createValAnimator<Float>(
                            containerCardView.translationY,
                            0F,
                            duration = AnimationUtils.LONG_DURATION
                        ) { animatedValue ->
                            containerCardView.translationY = animatedValue
                            shrinkContainer(1f - animatedValue / screenHeight, DESIRED_BOTTOM_SHEET_DISPLAY_RATIO)
                            shrinkFloatingPanel(1f - animatedValue / screenHeight, DESIRED_BOTTOM_SHEET_DISPLAY_RATIO)
                        }
                    }
                }
                .commit()
        }
    }

    fun showContainer(fragment: Fragment) {
        val rootView = findViewById<ViewGroup>(android.R.id.content)
        val existing = rootView.findViewById<FragmentContainerView>(containerId)
        if (existing != null) return
        insertContainer(fragment)
    }

    fun removeContainer() {
        val rootView = findViewById<ViewGroup>(android.R.id.content)

        val container = rootView.findViewById<FragmentContainerView>(containerId)
            ?: return

        val containerCardView: MaterialCardView = container.findViewById(R.id.root_card_view)
        val screenHeight = Resources.getSystem().displayMetrics.heightPixels.toFloat()

        AnimationUtils.createValAnimator<Float>(
            0F,
            screenHeight,
            duration = AnimationUtils.LONG_DURATION,
            doOnEnd = {
                supportFragmentManager.findFragmentById(container.id)?.let {
                    supportFragmentManager.beginTransaction().remove(it).commit()
                }
                rootView.removeView(container)
                containerId = View.NO_ID
            }
        ) { animatedValue ->
            containerCardView.translationY = animatedValue
            shrinkContainer(1f - animatedValue / screenHeight, DESIRED_BOTTOM_SHEET_DISPLAY_RATIO)
            shrinkFloatingPanel(1f - animatedValue / screenHeight, DESIRED_BOTTOM_SHEET_DISPLAY_RATIO)
        }
    }

    fun updateLibrary(then: (() -> Unit)? = null) {
        lifecycleScope.launch(Dispatchers.Default) {
            reader.refresh()
            withContext(Dispatchers.Main) {
                then?.let { it() }
            }
        }
    }



    fun playSongs(
        songs: List<MediaItem>,
        startIndex: Int = 0,
        shuffle: Boolean = false,
        clearSmartSession: Boolean = true
    ) {
        if (songs.isEmpty()) return
        val controller = getPlayer() ?: return
        if (clearSmartSession) {
            invalidateSmartSession()
        }
        val safeIndex = startIndex.coerceIn(0, songs.lastIndex)
        controller.shuffleModeEnabled = shuffle
        controller.setMediaItems(songs, safeIndex, 0L)
        controller.prepare()
        controller.play()
    }

    fun playSmartMix(
        mix: AppleMusicFeatures.MadeForYouMix,
        type: SmartMixes.SessionType,
        key: String
    ) {
        if (mix.songs.isEmpty()) return
        val session = SmartMixes.Session(type, key)
        mix.songs.forEach { session.queuedIds.add(it.mediaId) }
        SmartMixes.session = session
        playSongs(mix.songs, 0, shuffle = false, clearSmartSession = false)
    }

    fun invalidateSmartSession() {
        SmartMixes.session = null
    }

    fun startDj(seed: MediaItem? = null) {
        val allSongs = reader.songListFlow.value
        if (allSongs.isEmpty()) return
        val resolvedSeed = seed ?: getPlayer()?.currentMediaItem
        // Planning is O(n^2) over the library, keep it off the main thread.
        lifecycleScope.launch {
            val plan = withContext(Dispatchers.Default) {
                SmartMixes.buildDjPlan(resolvedSeed, allSongs, length = 15)
            }
            if (plan.queue.isEmpty()) return@launch
            val session = SmartMixes.Session(SmartMixes.SessionType.DJ, SmartMixes.DJ_ID).apply {
                plan.queue.forEach { queuedIds.add(it.mediaId) }
                announcements.putAll(plan.announcements)
            }
            SmartMixes.session = session
            val firstNote = plan.queue.firstOrNull()?.mediaId?.let { session.announcements.remove(it) }
            if (!firstNote.isNullOrBlank()) {
                Toast.makeText(this@MainActivity, firstNote, Toast.LENGTH_LONG).show()
            }
            playSongs(plan.queue, 0, shuffle = false, clearSmartSession = false)
        }
    }

    fun playStationFromSeed(seed: MediaItem?) {
        val allSongs = reader.songListFlow.value
        val station = AppleMusicFeatures.buildStationQueue(seed, allSongs)
        playSongs(station, 0, shuffle = false)
    }

    fun showSleepTimerDialog() {
        val options = arrayOf(
            "15 minutes",
            "30 minutes",
            "45 minutes",
            "1 hour",
            "End of current track",
            "Turn off timer"
        )
        val remaining = AppleMusicFeatures.getSleepTimerRemainingMinutes()
        val subtitle = when {
            AppleMusicFeatures.sleepAtEndOfTrackFlow.value -> "Active: stops after current track"
            remaining > 0 -> "Active: $remaining min remaining"
            else -> "Pause playback automatically"
        }
        MaterialAlertDialogBuilder(this)
            .setTitle("Sleep Timer")
            .setMessage(subtitle)
            .setItems(options) { _, which ->
                when (which) {
                    0 -> AppleMusicFeatures.startSleepTimer(15) { getPlayer() }
                    1 -> AppleMusicFeatures.startSleepTimer(30) { getPlayer() }
                    2 -> AppleMusicFeatures.startSleepTimer(45) { getPlayer() }
                    3 -> AppleMusicFeatures.startSleepTimer(60) { getPlayer() }
                    4 -> AppleMusicFeatures.startSleepAtEndOfTrack()
                    5 -> AppleMusicFeatures.cancelSleepTimer()
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    fun showAudioSettingsDialog() {
        val speeds = floatArrayOf(0.75f, 1.0f, 1.25f, 1.5f)
        val currentSpeed = AppleMusicFeatures.getPlaybackSpeed(this)
        val soundCheck = AppleMusicFeatures.isSoundCheckEnabled(this)
        val autoplay = AppleMusicFeatures.isAutoplayEnabled(this)
        val items = arrayOf(
            "Autoplay (Infinity): ${if (autoplay) "On" else "Off"}",
            "Sound Check (Normalize): ${if (soundCheck) "On" else "Off"}",
            "Playback Speed: ${currentSpeed}x",
            "Sleep Timer"
        )
        MaterialAlertDialogBuilder(this)
            .setTitle("Audio & Playback")
            .setItems(items) { _, which ->
                when (which) {
                    0 -> AppleMusicFeatures.setAutoplayEnabled(this, !autoplay)
                    1 -> {
                        val next = !soundCheck
                        AppleMusicFeatures.setSoundCheckEnabled(this, next)
                        getPlayer()?.volume = if (next) 0.85f else 1.0f
                    }
                    2 -> {
                        val idx = speeds.indexOfFirst { it == currentSpeed }.let { if (it < 0) 1 else it }
                        val nextSpeed = speeds[(idx + 1) % speeds.size]
                        AppleMusicFeatures.setPlaybackSpeed(this, nextSpeed)
                        getPlayer()?.setPlaybackSpeed(nextSpeed)
                    }
                    3 -> showSleepTimerDialog()
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    inline val accord: Accord
        get() = application as Accord

    inline val reader
        get() = accord.reader

    /**
     * getPlayer:
     *   Returns a media controller.
     */
    fun collapsePlayerPanel() {
        if (::floatingPanelLayout.isInitialized) {
            floatingPanelLayout.collapse()
        }
    }

    fun getPlayer() = controllerViewModel.get()

    val controllerViewModel: MediaControllerViewModel by viewModels()

}
