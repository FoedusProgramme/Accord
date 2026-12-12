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
import uk.akane.libphonograph.items.Genre

class GenresFragment : SwitcherPostponeFragment() {

    private val activity: MainActivity
        get() = requireActivity() as MainActivity

    private lateinit var navigationBar: NavigationBar
    private lateinit var recyclerView: RecyclerView
    private val adapter = GenreListAdapter()

    init {
        postponeSwitcherAnimation()
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val rootView = inflater.inflate(R.layout.fragment_browse_song, container, false)
        navigationBar = rootView.findViewById(R.id.navigation_bar)
        navigationBar.setTitle(getString(R.string.category_genres))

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
                    adapter.submitList(genres.sortedBy { it.title?.lowercase() ?: "" })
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

    private inner class GenreListAdapter : RecyclerView.Adapter<GenreListAdapter.ViewHolder>() {
        private var items: List<Genre> = emptyList()

        fun submitList(newItems: List<Genre>) {
            items = newItems
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.layout_playlist_item, parent, false)
            return ViewHolder(view)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val genre = items[position]
            holder.favoriteMarker.visibility = View.GONE
            holder.title.text = genre.title ?: getString(R.string.category_genres)
            val coverUri = genre.songList.firstOrNull()?.mediaMetadata?.artworkUri
            holder.cover.load(coverUri) {
                crossfade(true)
                error(R.drawable.default_cover)
            }
            holder.divider.visibility = if (position == items.lastIndex) View.GONE else View.VISIBLE
            holder.itemView.setOnClickListener {
                activity.fragmentSwitcherView.addFragmentToCurrentStack(
                    GenreDetailFragment.newInstance(genre.title ?: "")
                )
            }
        }

        override fun getItemCount(): Int = items.size

        inner class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
            val favoriteMarker: View = view.findViewById(R.id.favorite_marker)
            val cover: ImageView = view.findViewById(R.id.cover)
            val title: TextView = view.findViewById(R.id.title)
            val divider: View = view.findViewById(R.id.divider)
        }
    }
}
