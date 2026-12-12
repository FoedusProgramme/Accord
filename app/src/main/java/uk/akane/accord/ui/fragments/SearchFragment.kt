package uk.akane.accord.ui.fragments

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.content.Context
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.core.animation.doOnEnd
import androidx.core.content.edit
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.doOnLayout
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.MediaItem
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import coil3.load
import coil3.request.crossfade
import coil3.request.error
import coil3.request.fallback
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import org.json.JSONArray
import uk.akane.accord.R
import uk.akane.accord.logic.dp
import uk.akane.accord.ui.MainActivity
import uk.akane.accord.ui.adapters.SearchAdapter
import uk.akane.accord.ui.components.NavigationBar
import uk.akane.accord.ui.fragments.browse.AlbumDetailFragment
import uk.akane.accord.ui.fragments.browse.ArtistDetailFragment
import uk.akane.accord.ui.fragments.browse.GenreDetailFragment
import uk.akane.accord.ui.fragments.browse.PlaylistDetailFragment
import uk.akane.cupertino.widget.fadOutAnimation
import uk.akane.cupertino.widget.utils.AnimationUtils
import uk.akane.libphonograph.items.Album
import uk.akane.libphonograph.items.Artist
import uk.akane.libphonograph.items.Genre
import uk.akane.libphonograph.items.Playlist

class SearchFragment : Fragment() {
    private lateinit var navigationBar: NavigationBar
    private lateinit var recyclerView: RecyclerView
    private lateinit var indicatorTitleTextView: TextView
    private lateinit var indicatorSubtitleTextView: TextView
    private lateinit var detailedSearchContainer: View
    private lateinit var searchBarNav: View
    private lateinit var searchBarDetail: View
    private lateinit var searchCancelBtn: View
    private lateinit var tabContainer: View
    private lateinit var tabIndicator: View
    private lateinit var tabAppleTextView: TextView
    private lateinit var tabLibraryTextView: TextView
    private lateinit var searchInputNav: EditText
    private lateinit var searchInputDetail: EditText
    private lateinit var recentHeaderRow: View
    private lateinit var recentHeaderDivider: View
    private lateinit var recentlySearchedClear: View
    private lateinit var searchResultsRv: RecyclerView
    private lateinit var emptySearchText: TextView

    private var indicatorTitleVisible = true
    private var indicatorSubtitleVisible = true
    private var isSearchExpanded = false
    private var isAppleTabSelected = true
    private var enterAnimator: AnimatorSet? = null
    private var exitAnimator: AnimatorSet? = null

    private val mainActivity: MainActivity
        get() = requireActivity() as MainActivity

    private lateinit var searchResultsAdapter: DetailedSearchAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val rootView = inflater.inflate(R.layout.fragment_search, container, false)
        navigationBar = rootView.findViewById(R.id.navigation_bar)
        recyclerView = rootView.findViewById(R.id.rv)
        indicatorTitleTextView = rootView.findViewById(R.id.no_track_title)
        indicatorSubtitleTextView = rootView.findViewById(R.id.no_track_subtitle)
        detailedSearchContainer = rootView.findViewById(R.id.detailed_search_container)
        searchBarNav = rootView.findViewById(R.id.search_bar_nav)
        searchBarDetail = rootView.findViewById(R.id.search_bar_detail)
        searchCancelBtn = rootView.findViewById(R.id.search_cancel_btn)
        tabContainer = rootView.findViewById(R.id.tab_container)
        tabIndicator = rootView.findViewById(R.id.tab_apple_music_container)
        tabAppleTextView = rootView.findViewById(R.id.tab_apple_music)
        tabLibraryTextView = rootView.findViewById(R.id.tab_library)
        searchInputNav = searchBarNav.findViewById(R.id.search_input)
        searchInputDetail = searchBarDetail.findViewById(R.id.search_input)
        recentHeaderRow = rootView.findViewById(R.id.recent_header_row)
        recentHeaderDivider = rootView.findViewById(R.id.recent_header_divider)
        recentlySearchedClear = rootView.findViewById(R.id.recently_searched_clear)
        searchResultsRv = rootView.findViewById(R.id.search_results_rv)
        emptySearchText = rootView.findViewById(R.id.empty_search_text)

        ViewCompat.setOnApplyWindowInsetsListener(navigationBar) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(
                v.paddingLeft,
                systemBars.top,
                v.paddingRight,
                v.paddingBottom
            )
            detailedSearchContainer.setPadding(
                detailedSearchContainer.paddingLeft,
                systemBars.top,
                detailedSearchContainer.paddingRight,
                detailedSearchContainer.paddingBottom
            )
            recyclerView.setPadding(
                recyclerView.paddingLeft,
                recyclerView.paddingTop,
                recyclerView.paddingRight,
                systemBars.bottom + resources.getDimensionPixelSize(R.dimen.bottom_nav_height)
            )
            insets
        }

        recyclerView.layoutManager = GridLayoutManager(context, 2)
        recyclerView.adapter = SearchAdapter(requireContext(), this) {
            indicatorSubtitleTextView.fadOutAnimation(interpolator = AnimationUtils.easingStandardInterpolator)
            indicatorTitleTextView.fadOutAnimation(interpolator = AnimationUtils.easingStandardInterpolator)
        }
        navigationBar.attach(recyclerView)

        searchResultsAdapter = DetailedSearchAdapter { entry ->
            handleSearchEntryClick(entry)
        }
        searchResultsRv.layoutManager = LinearLayoutManager(requireContext())
        searchResultsRv.adapter = searchResultsAdapter

        tabAppleTextView.setOnClickListener { selectTab(true) }
        tabLibraryTextView.setOnClickListener { selectTab(false) }
        tabContainer.doOnLayout { updateTabIndicator(false) }
        updateTabSelection()

        detailedSearchContainer.visibility = View.GONE
        resetTabRevealState()

        searchBarNav.setOnClickListener { enterSearchMode() }
        searchInputNav.setOnClickListener { enterSearchMode() }
        searchInputNav.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus) enterSearchMode()
        }
        searchCancelBtn.setOnClickListener {
            searchInputDetail.setText("")
            searchInputNav.setText("")
            exitSearchMode()
        }
        recentlySearchedClear.setOnClickListener {
            clearRecentSearches()
            refreshDetailedSearchResults()
        }

        searchInputDetail.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                refreshDetailedSearchResults()
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })

        searchInputDetail.setOnEditorActionListener { v, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE) {
                val query = v.text?.toString()?.trim().orEmpty()
                if (query.isNotEmpty()) {
                    saveRecentSearch(query)
                }
                hideKeyboard(v)
                true
            } else {
                false
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            mainActivity.reader.songListFlow.collectLatest {
                if (isSearchExpanded) {
                    refreshDetailedSearchResults()
                }
            }
        }

        requireActivity().onBackPressedDispatcher.addCallback(
            viewLifecycleOwner,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    if (isSearchExpanded) {
                        exitSearchMode()
                        return
                    }
                    isEnabled = false
                    requireActivity().onBackPressedDispatcher.onBackPressed()
                    isEnabled = true
                }
            }
        )

        return rootView
    }

    override fun onHiddenChanged(hidden: Boolean) {
        super.onHiddenChanged(hidden)
        if (::navigationBar.isInitialized) {
            navigationBar.onVisibilityChangedFromFragment(hidden)
        }
    }

    private fun refreshDetailedSearchResults() {
        val query = searchInputDetail.text?.toString()?.trim().orEmpty()
        if (query.isEmpty()) {
            val recents = loadRecentSearches().map { SearchEntry.RecentQuery(it) }
            recentHeaderRow.visibility = if (recents.isNotEmpty()) View.VISIBLE else View.GONE
            recentHeaderDivider.visibility = if (recents.isNotEmpty()) View.VISIBLE else View.GONE
            searchResultsAdapter.submitList(recents)
            emptySearchText.visibility = if (recents.isEmpty()) View.VISIBLE else View.GONE
            return
        }

        recentHeaderRow.visibility = View.GONE
        recentHeaderDivider.visibility = View.GONE

        val lower = query.lowercase()
        val songs = mainActivity.reader.songListFlow.value
        val albums = mainActivity.reader.albumListFlow.value
        val artists = mainActivity.reader.artistListFlow.value
        val genres = mainActivity.reader.genreListFlow.value
        val playlists = mainActivity.reader.playlistListFlow.value

        val results = mutableListOf<SearchEntry>()

        val matchedSongs = songs.filter { item ->
            val title = item.mediaMetadata.title?.toString()?.lowercase().orEmpty()
            val artist = item.mediaMetadata.artist?.toString()?.lowercase().orEmpty()
            val album = item.mediaMetadata.albumTitle?.toString()?.lowercase().orEmpty()
            title.contains(lower) || artist.contains(lower) || album.contains(lower)
        }
        val matchedAlbums = albums.filter { album ->
            val title = album.title?.lowercase().orEmpty()
            val artist = album.albumArtist?.lowercase().orEmpty()
            title.contains(lower) || artist.contains(lower)
        }
        val matchedArtists = artists.filter { artist ->
            artist.title?.lowercase()?.contains(lower) == true
        }
        val matchedPlaylists = playlists.filter { playlist ->
            playlist.title?.lowercase()?.contains(lower) == true
        }

        matchedSongs.take(15).forEach { results.add(SearchEntry.SongResult(it)) }
        matchedAlbums.take(8).forEach { results.add(SearchEntry.AlbumResult(it)) }
        matchedArtists.take(8).forEach { results.add(SearchEntry.ArtistResult(it)) }
        matchedPlaylists.take(5).forEach { results.add(SearchEntry.PlaylistResult(it)) }

        if (isAppleTabSelected) {
            val matchedGenres = genres.filter { genre ->
                genre.title?.lowercase()?.contains(lower) == true
            }
            matchedGenres.take(6).forEach { results.add(SearchEntry.GenreResult(it)) }
        }

        searchResultsAdapter.submitList(results)
        emptySearchText.visibility = if (results.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun handleSearchEntryClick(entry: SearchEntry) {
        val currentQuery = searchInputDetail.text?.toString()?.trim().orEmpty()
        if (currentQuery.isNotEmpty()) {
            saveRecentSearch(currentQuery)
        }
        hideKeyboard(searchInputDetail)
        when (entry) {
            is SearchEntry.RecentQuery -> {
                searchInputDetail.setText(entry.query)
                searchInputDetail.setSelection(entry.query.length)
                refreshDetailedSearchResults()
            }
            is SearchEntry.SongResult -> {
                val allSongs = mainActivity.reader.songListFlow.value
                val idx = allSongs.indexOfFirst { it.mediaId == entry.song.mediaId }.coerceAtLeast(0)
                if (allSongs.isNotEmpty()) {
                    mainActivity.playSongs(allSongs, idx, shuffle = false)
                } else {
                    mainActivity.playSongs(listOf(entry.song), 0, shuffle = false)
                }
            }
            is SearchEntry.AlbumResult -> {
                exitSearchMode()
                mainActivity.fragmentSwitcherView.addFragmentToCurrentStack(
                    AlbumDetailFragment.newInstance(
                        entry.album.title ?: "(Unknown Album)",
                        entry.album.albumArtist ?: "(Unknown Artist)"
                    )
                )
            }
            is SearchEntry.ArtistResult -> {
                exitSearchMode()
                mainActivity.fragmentSwitcherView.addFragmentToCurrentStack(
                    ArtistDetailFragment.newInstance(entry.artist.title ?: "(Unknown Artist)")
                )
            }
            is SearchEntry.GenreResult -> {
                exitSearchMode()
                mainActivity.fragmentSwitcherView.addFragmentToCurrentStack(
                    GenreDetailFragment.newInstance(entry.genre.title ?: "Genre")
                )
            }
            is SearchEntry.PlaylistResult -> {
                exitSearchMode()
                mainActivity.fragmentSwitcherView.addFragmentToCurrentStack(
                    PlaylistDetailFragment.newInstance(
                        entry.playlist.id,
                        entry.playlist.title ?: "Playlist",
                        entry.playlist.songList.size
                    )
                )
            }
        }
    }

    private fun loadRecentSearches(): List<String> {
        val prefs = requireContext().getSharedPreferences(PREFS_SEARCH, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_RECENT_SEARCHES, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { i -> arr.optString(i) }.filter { it.isNotBlank() }
        }.getOrDefault(emptyList())
    }

    private fun saveRecentSearch(query: String) {
        val current = loadRecentSearches().toMutableList()
        current.removeAll { it.equals(query, ignoreCase = true) }
        current.add(0, query)
        val arr = JSONArray()
        current.take(10).forEach { arr.put(it) }
        requireContext().getSharedPreferences(PREFS_SEARCH, Context.MODE_PRIVATE)
            .edit { putString(KEY_RECENT_SEARCHES, arr.toString()) }
    }

    private fun clearRecentSearches() {
        requireContext().getSharedPreferences(PREFS_SEARCH, Context.MODE_PRIVATE)
            .edit { remove(KEY_RECENT_SEARCHES) }
    }

    private fun enterSearchMode() {
        if (isSearchExpanded) return
        isSearchExpanded = true
        cancelSearchAnimations()

        indicatorTitleVisible = indicatorTitleTextView.visibility == View.VISIBLE && indicatorTitleTextView.alpha > 0f
        indicatorSubtitleVisible = indicatorSubtitleTextView.visibility == View.VISIBLE && indicatorSubtitleTextView.alpha > 0f

        detailedSearchContainer.visibility = View.VISIBLE
        detailedSearchContainer.alpha = 0f
        detailedSearchContainer.translationY = 24.dp.px
        searchBarDetail.alpha = 1f
        resetTabRevealState()
        refreshDetailedSearchResults()

        if (!detailedSearchContainer.isLaidOut) {
            detailedSearchContainer.doOnLayout { startEnterAnimation() }
        } else {
            startEnterAnimation()
        }
    }

    private fun startEnterAnimation() {
        val duration = (AnimationUtils.MID_DURATION * 1.15f).toLong()
        val fadeDuration = duration
        val pageOffsetY = -24.dp.px
        val detailOffsetY = 24.dp.px
        val mainViews = getMainPageViews()
        searchInputDetail.setText(searchInputNav.text)
        searchInputDetail.setSelection(searchInputDetail.text.length)

        mainViews.forEach { view ->
            view.visibility = View.VISIBLE
            view.alpha = 1f
            view.translationY = 0f
        }
        detailedSearchContainer.alpha = 0f
        detailedSearchContainer.translationY = detailOffsetY

        val moveOut = mainViews.map { view ->
            ObjectAnimator.ofFloat(view, View.TRANSLATION_Y, pageOffsetY).apply {
                this.duration = duration
                interpolator = AnimationUtils.easingStandardInterpolator
            }
        }
        val fadeOut = mainViews.map { view ->
            ObjectAnimator.ofFloat(view, View.ALPHA, 0f).apply {
                this.duration = fadeDuration
                interpolator = AnimationUtils.easingStandardInterpolator
            }
        }
        val moveInDetail = ObjectAnimator.ofFloat(detailedSearchContainer, View.TRANSLATION_Y, 0f).apply {
            this.duration = duration
            interpolator = AnimationUtils.easingStandardInterpolator
        }
        val fadeInDetail = ObjectAnimator.ofFloat(detailedSearchContainer, View.ALPHA, 1f).apply {
            this.duration = fadeDuration
            interpolator = AnimationUtils.easingStandardInterpolator
        }

        val enterSet = AnimatorSet().apply {
            playTogether(*(moveOut + fadeOut + listOf(moveInDetail, fadeInDetail)).toTypedArray())
            doOnEnd {
                mainViews.forEach { it.visibility = View.INVISIBLE }
                focusDetailedSearch()
            }
        }

        enterAnimator = enterSet
        enterSet.start()
    }

    private fun focusDetailedSearch() {
        searchInputNav.clearFocus()
        searchInputDetail.requestFocus()
        showKeyboard(searchInputDetail)
    }

    private fun exitSearchMode() {
        if (!isSearchExpanded) return
        isSearchExpanded = false
        cancelSearchAnimations()

        hideKeyboard(searchInputDetail)
        searchInputDetail.clearFocus()
        searchInputNav.setText(searchInputDetail.text)
        searchInputNav.setSelection(searchInputNav.text.length)

        if (!detailedSearchContainer.isLaidOut) {
            detailedSearchContainer.doOnLayout { startExitAnimation() }
        } else {
            startExitAnimation()
        }
    }

    private fun startExitAnimation() {
        val duration = (AnimationUtils.MID_DURATION * 1.15f).toLong()
        val fadeDuration = duration
        val pageOffsetY = -24.dp.px
        val detailOffsetY = 24.dp.px
        val mainViews = getMainPageViews()

        mainViews.forEach { view ->
            view.visibility = View.VISIBLE
            view.alpha = 0f
            view.translationY = pageOffsetY
        }
        detailedSearchContainer.alpha = 1f
        detailedSearchContainer.translationY = 0f

        val moveIn = mainViews.map { view ->
            ObjectAnimator.ofFloat(view, View.TRANSLATION_Y, 0f).apply {
                this.duration = duration
                interpolator = AnimationUtils.easingStandardInterpolator
            }
        }
        val fadeIn = mainViews.map { view ->
            ObjectAnimator.ofFloat(view, View.ALPHA, 1f).apply {
                this.duration = fadeDuration
                interpolator = AnimationUtils.easingStandardInterpolator
            }
        }
        val moveOutDetail = ObjectAnimator.ofFloat(detailedSearchContainer, View.TRANSLATION_Y, detailOffsetY).apply {
            this.duration = duration
            interpolator = AnimationUtils.easingStandardInterpolator
        }
        val fadeOutDetail = ObjectAnimator.ofFloat(detailedSearchContainer, View.ALPHA, 0f).apply {
            this.duration = fadeDuration
            interpolator = AnimationUtils.easingStandardInterpolator
        }

        val exitSet = AnimatorSet().apply {
            playTogether(*(moveIn + fadeIn + listOf(moveOutDetail, fadeOutDetail)).toTypedArray())
            doOnEnd {
                detailedSearchContainer.visibility = View.GONE
                resetTabRevealState()
            }
        }

        exitAnimator = exitSet
        exitSet.start()
    }

    private fun cancelSearchAnimations() {
        enterAnimator?.cancel()
        exitAnimator?.cancel()
        enterAnimator = null
        exitAnimator = null
    }

    private fun resetTabRevealState() {
        tabContainer.alpha = 1f
        tabContainer.translationY = 0f
        tabContainer.scaleX = 1f
        tabContainer.scaleY = 1f
    }

    private fun getMainPageViews(): List<View> {
        val views = mutableListOf<View>(navigationBar, recyclerView)
        if (indicatorTitleVisible) {
            indicatorTitleTextView.visibility = View.VISIBLE
            views.add(indicatorTitleTextView)
        } else {
            indicatorTitleTextView.visibility = View.GONE
        }
        if (indicatorSubtitleVisible) {
            indicatorSubtitleTextView.visibility = View.VISIBLE
            views.add(indicatorSubtitleTextView)
        } else {
            indicatorSubtitleTextView.visibility = View.GONE
        }
        return views
    }

    private fun selectTab(isAppleTab: Boolean) {
        if (isAppleTabSelected == isAppleTab) return
        isAppleTabSelected = isAppleTab
        updateTabSelection()
        updateTabIndicator(true)
        refreshDetailedSearchResults()
    }

    private fun updateTabSelection() {
        val selectedColor = requireContext().getColor(R.color.onSurfaceColor)
        val inactiveColor = requireContext().getColor(R.color.onSurfaceColorInactive)
        tabAppleTextView.setTextColor(if (isAppleTabSelected) selectedColor else inactiveColor)
        tabLibraryTextView.setTextColor(if (isAppleTabSelected) inactiveColor else selectedColor)
    }

    private fun updateTabIndicator(animate: Boolean) {
        val container = tabIndicator.parent as View
        val containerWidth = container.width
        if (containerWidth == 0) return
        val marginParams = tabIndicator.layoutParams as ViewGroup.MarginLayoutParams
        val horizontalMargin = marginParams.leftMargin + marginParams.rightMargin
        val segmentWidth = (containerWidth - horizontalMargin) / 2f
        val targetWidth = segmentWidth.toInt()
        if (marginParams.width != targetWidth) {
            marginParams.width = targetWidth
            tabIndicator.layoutParams = marginParams
        }
        val targetTranslation = if (isAppleTabSelected) {
            0f
        } else {
            (containerWidth - targetWidth - horizontalMargin).toFloat()
        }
        if (animate) {
            tabIndicator.animate()
                .translationX(targetTranslation)
                .setDuration(AnimationUtils.MID_DURATION)
                .setInterpolator(AnimationUtils.easingStandardInterpolator)
                .start()
        } else {
            tabIndicator.translationX = targetTranslation
        }
    }

    private fun showKeyboard(target: View) {
        val imm = requireContext().getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.showSoftInput(target, InputMethodManager.SHOW_IMPLICIT)
    }

    private fun hideKeyboard(target: View) {
        val imm = requireContext().getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(target.windowToken, 0)
    }

    sealed class SearchEntry {
        data class RecentQuery(val query: String) : SearchEntry()
        data class SongResult(val song: MediaItem) : SearchEntry()
        data class AlbumResult(val album: Album) : SearchEntry()
        data class ArtistResult(val artist: Artist) : SearchEntry()
        data class GenreResult(val genre: Genre) : SearchEntry()
        data class PlaylistResult(val playlist: Playlist) : SearchEntry()
    }

    private class DetailedSearchAdapter(
        private val onClick: (SearchEntry) -> Unit
    ) : RecyclerView.Adapter<DetailedSearchAdapter.ViewHolder>() {

        private val items = mutableListOf<SearchEntry>()

        fun submitList(newItems: List<SearchEntry>) {
            items.clear()
            items.addAll(newItems)
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.layout_song_item, parent, false)
            return ViewHolder(view)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val entry = items[position]
            holder.menuBtn.visibility = View.GONE
            holder.divider.visibility = if (position == items.lastIndex) View.GONE else View.VISIBLE

            when (entry) {
                is SearchEntry.RecentQuery -> {
                    holder.cover.setImageResource(R.drawable.ic_magnifying_glass)
                    holder.title.text = entry.query
                    holder.subtitle.text = "Recent Search"
                }
                is SearchEntry.SongResult -> {
                    val meta = entry.song.mediaMetadata
                    holder.cover.load(meta.artworkUri) {
                        crossfade(true)
                        size(120, 120)
                        error(R.drawable.default_cover)
                        fallback(R.drawable.default_cover)
                    }
                    holder.title.text = meta.title ?: "Unknown Track"
                    val artist = meta.artist?.toString().orEmpty()
                    holder.subtitle.text = if (artist.isNotBlank()) "Song · $artist" else "Song"
                }
                is SearchEntry.AlbumResult -> {
                    holder.cover.load(entry.album.cover) {
                        crossfade(true)
                        size(120, 120)
                        error(R.drawable.default_cover)
                        fallback(R.drawable.default_cover)
                    }
                    holder.title.text = entry.album.title ?: "Unknown Album"
                    val artist = entry.album.albumArtist.orEmpty()
                    holder.subtitle.text = if (artist.isNotBlank()) "Album · $artist" else "Album"
                }
                is SearchEntry.ArtistResult -> {
                    val art = entry.artist.albumList.firstOrNull()?.cover
                        ?: entry.artist.songList.firstOrNull()?.mediaMetadata?.artworkUri
                    holder.cover.load(art) {
                        crossfade(true)
                        size(120, 120)
                        error(R.drawable.default_cover)
                        fallback(R.drawable.default_cover)
                    }
                    holder.title.text = entry.artist.title ?: "Unknown Artist"
                    holder.subtitle.text = "Artist · ${entry.artist.songList.size} songs"
                }
                is SearchEntry.GenreResult -> {
                    val art = entry.genre.songList.firstOrNull()?.mediaMetadata?.artworkUri
                    holder.cover.load(art) {
                        crossfade(true)
                        size(120, 120)
                        error(R.drawable.default_cover)
                        fallback(R.drawable.default_cover)
                    }
                    holder.title.text = entry.genre.title ?: "Genre"
                    holder.subtitle.text = "Genre · ${entry.genre.songList.size} songs"
                }
                is SearchEntry.PlaylistResult -> {
                    val art = entry.playlist.songList.firstOrNull()?.mediaMetadata?.artworkUri
                    holder.cover.load(art) {
                        crossfade(true)
                        size(120, 120)
                        error(R.drawable.default_cover)
                        fallback(R.drawable.default_cover)
                    }
                    holder.title.text = entry.playlist.title ?: "Playlist"
                    holder.subtitle.text = "Playlist · ${entry.playlist.songList.size} songs"
                }
            }

            holder.itemView.setOnClickListener { onClick(entry) }
        }

        override fun getItemCount(): Int = items.size

        class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
            val cover: ImageView = view.findViewById(R.id.cover)
            val title: TextView = view.findViewById(R.id.title)
            val subtitle: TextView = view.findViewById(R.id.subtitle)
            val menuBtn: View = view.findViewById(R.id.menu_btn)
            val divider: View = view.findViewById(R.id.divider)
        }
    }

    companion object {
        private const val PREFS_SEARCH = "accord_search_history"
        private const val KEY_RECENT_SEARCHES = "recent_queries"
    }
}
