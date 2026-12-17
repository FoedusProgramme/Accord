package uk.akane.accord.ui.fragments

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.NestedScrollView
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uk.akane.accord.R
import uk.akane.accord.logic.player.AppleMusicFeatures
import uk.akane.accord.logic.player.SmartMixes
import uk.akane.accord.ui.MainActivity
import uk.akane.accord.ui.adapters.HomeAlbumAdapter
import uk.akane.accord.ui.adapters.HomeMediaAdapter
import uk.akane.accord.ui.adapters.HomeMixAdapter
import uk.akane.accord.ui.components.BannerView
import uk.akane.accord.ui.components.NavigationBar
import uk.akane.accord.ui.fragments.browse.AlbumDetailFragment
import uk.akane.libphonograph.items.addDate
import java.util.Calendar

class HomeFragment : Fragment() {
    private val mainActivity: MainActivity
        get() = requireActivity() as MainActivity

    private lateinit var navigationBar: NavigationBar
    private lateinit var scrollView: NestedScrollView
    private lateinit var greetingText: TextView
    private lateinit var bannerView: BannerView
    private lateinit var emptyLibraryCard: View
    private lateinit var refreshButton: MaterialButton

    private lateinit var madeForYouHeader: View
    private lateinit var madeForYouRv: RecyclerView
    private lateinit var recentlyPlayedHeader: View
    private lateinit var recentlyPlayedRv: RecyclerView
    private lateinit var recentlyAddedHeader: View
    private lateinit var recentlyAddedRv: RecyclerView
    private lateinit var heavyRotationHeader: View
    private lateinit var heavyRotationRv: RecyclerView

    private lateinit var mixAdapter: HomeMixAdapter
    private lateinit var recentlyPlayedAdapter: HomeMediaAdapter
    private lateinit var recentlyAddedAdapter: HomeMediaAdapter
    private lateinit var heavyRotationAdapter: HomeAlbumAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val rootView = inflater.inflate(R.layout.fragment_home, container, false)
        navigationBar = rootView.findViewById(R.id.navigation_bar)
        scrollView = rootView.findViewById(R.id.home_scroll)
        greetingText = rootView.findViewById(R.id.greeting_text)
        bannerView = rootView.findViewById(R.id.banner_view)
        emptyLibraryCard = rootView.findViewById(R.id.empty_library_card)
        refreshButton = rootView.findViewById(R.id.btn_refresh_library)

        madeForYouHeader = rootView.findViewById(R.id.made_for_you_header)
        madeForYouRv = rootView.findViewById(R.id.made_for_you_rv)
        recentlyPlayedHeader = rootView.findViewById(R.id.recently_played_header)
        recentlyPlayedRv = rootView.findViewById(R.id.recently_played_rv)
        recentlyAddedHeader = rootView.findViewById(R.id.recently_added_header)
        recentlyAddedRv = rootView.findViewById(R.id.recently_added_rv)
        heavyRotationHeader = rootView.findViewById(R.id.heavy_rotation_header)
        heavyRotationRv = rootView.findViewById(R.id.heavy_rotation_rv)

        ViewCompat.setOnApplyWindowInsetsListener(navigationBar) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(
                v.paddingLeft,
                systemBars.top,
                v.paddingRight,
                v.paddingBottom
            )
            insets
        }

        updateGreeting()

        mixAdapter = HomeMixAdapter { mix ->
            when {
                mix.id == SmartMixes.DJ_ID -> mainActivity.startDj()
                mix.id.startsWith(SmartMixes.MOOD_PREFIX) ->
                    mainActivity.playSmartMix(mix, SmartMixes.SessionType.MOOD, mix.id.removePrefix(SmartMixes.MOOD_PREFIX))
                mix.id.startsWith(SmartMixes.GENRE_PREFIX) ->
                    mainActivity.playSmartMix(mix, SmartMixes.SessionType.GENRE, mix.id.removePrefix(SmartMixes.GENRE_PREFIX))
                else -> mainActivity.playSongs(mix.songs, 0, shuffle = mix.id == "discovery_station")
            }
        }
        recentlyPlayedAdapter = HomeMediaAdapter { _, list, pos ->
            mainActivity.playSongs(list, pos)
        }
        recentlyAddedAdapter = HomeMediaAdapter { _, list, pos ->
            mainActivity.playSongs(list, pos)
        }
        heavyRotationAdapter = HomeAlbumAdapter { album ->
            mainActivity.fragmentSwitcherView.addFragmentToCurrentStack(
                AlbumDetailFragment.newInstance(
                    album.title ?: "(Unknown Album)",
                    album.albumArtist ?: "(Unknown Artist)"
                )
            )
        }

        setupHorizontalRv(madeForYouRv, mixAdapter)
        setupHorizontalRv(recentlyPlayedRv, recentlyPlayedAdapter)
        setupHorizontalRv(recentlyAddedRv, recentlyAddedAdapter)
        setupHorizontalRv(heavyRotationRv, heavyRotationAdapter)

        bannerView.setOnClickListener {
            val allSongs = mainActivity.reader.songListFlow.value
            if (allSongs.isNotEmpty()) {
                mainActivity.playStationFromSeed(allSongs.random())
            }
        }

        refreshButton.setOnClickListener {
            mainActivity.updateLibrary()
        }

        navigationBar.setOnMenuClickListener {
            mainActivity.showAudioSettingsDialog()
        }
        navigationBar.attach(scrollView)

        observeLibrary()

        return rootView
    }

    private fun setupHorizontalRv(rv: RecyclerView, adapter: RecyclerView.Adapter<*>) {
        rv.layoutManager = LinearLayoutManager(requireContext(), LinearLayoutManager.HORIZONTAL, false)
        rv.adapter = adapter
        rv.isNestedScrollingEnabled = false
    }

    private fun updateGreeting() {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val resId = when {
            hour < 12 -> R.string.home_greeting_morning
            hour < 18 -> R.string.home_greeting_afternoon
            else -> R.string.home_greeting_evening
        }
        greetingText.setText(resId)
    }

    private fun observeLibrary() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                combine(
                    mainActivity.reader.songListFlow,
                    mainActivity.reader.albumListFlow,
                    AppleMusicFeatures.recentlyPlayedVersionFlow
                ) { songs, albums, _ ->
                    Triple(songs, albums, AppleMusicFeatures.getRecentlyPlayedSongs(requireContext(), songs))
                }.collect { (songs, albums, recentPlayed) ->
                    val hasSongs = songs.isNotEmpty()
                    emptyLibraryCard.visibility = if (hasSongs) View.GONE else View.VISIBLE

                    val mixes = if (hasSongs) {
                        val appContext = requireContext().applicationContext
                        withContext(Dispatchers.Default) {
                            AppleMusicFeatures.buildMadeForYouMixes(appContext, songs)
                        }
                    } else emptyList()
                    mixAdapter.submitList(mixes)
                    madeForYouHeader.visibility = if (mixes.isNotEmpty()) View.VISIBLE else View.GONE
                    madeForYouRv.visibility = if (mixes.isNotEmpty()) View.VISIBLE else View.GONE

                    recentlyPlayedAdapter.submitList(recentPlayed)
                    val showRecentPlayed = recentPlayed.isNotEmpty()
                    recentlyPlayedHeader.visibility = if (showRecentPlayed) View.VISIBLE else View.GONE
                    recentlyPlayedRv.visibility = if (showRecentPlayed) View.VISIBLE else View.GONE

                    val recentAdded = songs.sortedByDescending { it.mediaMetadata.addDate ?: 0L }.take(15)
                    recentlyAddedAdapter.submitList(recentAdded)
                    val showRecentAdded = recentAdded.isNotEmpty()
                    recentlyAddedHeader.visibility = if (showRecentAdded) View.VISIBLE else View.GONE
                    recentlyAddedRv.visibility = if (showRecentAdded) View.VISIBLE else View.GONE

                    val topAlbums = albums.take(15)
                    heavyRotationAdapter.submitList(topAlbums)
                    val showAlbums = topAlbums.isNotEmpty()
                    heavyRotationHeader.visibility = if (showAlbums) View.VISIBLE else View.GONE
                    heavyRotationRv.visibility = if (showAlbums) View.VISIBLE else View.GONE
                }
            }
        }
    }

    override fun onHiddenChanged(hidden: Boolean) {
        super.onHiddenChanged(hidden)
        if (!::navigationBar.isInitialized) return
        if (!hidden && ::greetingText.isInitialized) updateGreeting()
        navigationBar.onVisibilityChangedFromFragment(hidden)
    }
}