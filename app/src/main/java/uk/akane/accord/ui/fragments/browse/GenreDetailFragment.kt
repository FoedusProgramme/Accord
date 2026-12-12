package uk.akane.accord.ui.fragments.browse

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.media3.common.MediaItem
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import coil3.load
import coil3.request.crossfade
import coil3.request.error
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import uk.akane.accord.R
import uk.akane.accord.ui.MainActivity
import uk.akane.accord.ui.components.NavigationBar
import uk.akane.cupertino.widget.navigation.SwitcherPostponeFragment

class GenreDetailFragment : SwitcherPostponeFragment() {

    private val activity: MainActivity
        get() = requireActivity() as MainActivity

    private lateinit var navigationBar: NavigationBar
    private lateinit var recyclerView: RecyclerView
    private val adapter = GenreSongAdapter()
    private var currentTracks: List<MediaItem> = emptyList()

    init {
        postponeSwitcherAnimation()
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val rootView = inflater.inflate(R.layout.fragment_browse_song, container, false)
        val genreName = arguments?.getString(ARG_GENRE).orEmpty()

        navigationBar = rootView.findViewById(R.id.navigation_bar)
        navigationBar.setTitle(genreName.ifBlank { getString(R.string.category_genres) })

        ViewCompat.setOnApplyWindowInsetsListener(navigationBar) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(v.paddingLeft, systemBars.top, v.paddingRight, v.paddingBottom)
            insets
        }

        recyclerView = rootView.findViewById(R.id.rv)
        recyclerView.layoutManager = LinearLayoutManager(requireContext())
        recyclerView.adapter = adapter

        navigationBar.attach(recyclerView)
        navigationBar.setOnReturnClickListener {
            activity.fragmentSwitcherView.popBackTopFragmentIfExists()
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                activity.reader.genreListFlow.collectLatest { genres ->
                    val matched = genres.firstOrNull {
                        it.title.equals(genreName, ignoreCase = true)
                    }
                    currentTracks = matched?.songList ?: emptyList()
                    adapter.submitList(currentTracks)
                    notifyContentLoaded()
                }
            }
        }

        return rootView
    }

    override fun onHiddenChanged(hidden: Boolean) {
        super.onHiddenChanged(hidden)
        if (::navigationBar.isInitialized) {
            navigationBar.onVisibilityChangedFromFragment(hidden)
        }
    }

    private inner class GenreSongAdapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        private var items: List<MediaItem> = emptyList()

        fun submitList(newItems: List<MediaItem>) {
            items = newItems
            notifyDataSetChanged()
        }

        override fun getItemViewType(position: Int): Int =
            if (position == 0) VIEW_TYPE_CONTROL else VIEW_TYPE_SONG

        override fun getItemCount(): Int = if (items.isEmpty()) 0 else items.size + 1

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val inf = LayoutInflater.from(parent.context)
            return if (viewType == VIEW_TYPE_CONTROL) {
                ControlVH(inf.inflate(R.layout.layout_master_control, parent, false))
            } else {
                SongVH(inf.inflate(R.layout.layout_song_item, parent, false))
            }
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            if (holder is ControlVH) {
                holder.playBtn.setOnClickListener {
                    activity.playSongs(items, 0, shuffle = false)
                }
                holder.shuffleBtn.setOnClickListener {
                    activity.playSongs(items, 0, shuffle = true)
                }
            } else if (holder is SongVH) {
                val songIndex = position - 1
                val song = items[songIndex]
                holder.title.text = song.mediaMetadata.title ?: ""
                holder.subtitle.text = song.mediaMetadata.artist ?: ""
                holder.cover.load(song.mediaMetadata.artworkUri) {
                    crossfade(true)
                    error(R.drawable.default_cover)
                }
                holder.itemView.setOnClickListener {
                    activity.playSongs(items, songIndex, shuffle = false)
                }
            }
        }

        inner class ControlVH(view: View) : RecyclerView.ViewHolder(view) {
            val playBtn: View = view.findViewById(R.id.play_all)
            val shuffleBtn: View = view.findViewById(R.id.shuffle_all)
        }

        inner class SongVH(view: View) : RecyclerView.ViewHolder(view) {
            val cover: ImageView = view.findViewById(R.id.cover)
            val title: TextView = view.findViewById(R.id.title)
            val subtitle: TextView = view.findViewById(R.id.subtitle)
        }
    }

    companion object {
        private const val ARG_GENRE = "genre_name"
        private const val VIEW_TYPE_CONTROL = 0
        private const val VIEW_TYPE_SONG = 1

        fun newInstance(genreName: String): GenreDetailFragment {
            return GenreDetailFragment().apply {
                arguments = Bundle().apply {
                    putString(ARG_GENRE, genreName)
                }
            }
        }
    }
}
