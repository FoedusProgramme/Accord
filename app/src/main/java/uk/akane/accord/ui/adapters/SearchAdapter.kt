package uk.akane.accord.ui.adapters

import android.content.Context
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import coil3.load
import coil3.request.crossfade
import coil3.request.error
import coil3.request.fallback
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import uk.akane.accord.R
import uk.akane.accord.ui.MainActivity
import uk.akane.accord.ui.fragments.browse.GenreDetailFragment
import uk.akane.libphonograph.items.Genre

class SearchAdapter(
    context: Context,
    private val fragment: Fragment,
    callback: (() -> Unit)
) : RecyclerView.Adapter<SearchAdapter.ViewHolder>() {

    private var list: List<Genre> = emptyList()

    private val colorPalette = listOf(
        context.getColor(R.color.systemRed),
        context.getColor(R.color.systemOrange),
        context.getColor(R.color.systemYellow),
        context.getColor(R.color.systemGreen),
        context.getColor(R.color.systemMint),
        context.getColor(R.color.systemTeal),
        context.getColor(R.color.systemCyan),
        context.getColor(R.color.systemBlue),
        context.getColor(R.color.systemIndigo),
        context.getColor(R.color.systemPurple),
        context.getColor(R.color.systemPink),
        context.getColor(R.color.systemBrown),
    )

    private val colorFilters: List<ColorMatrixColorFilter> =
        colorPalette.shuffled().map { createMonochromeFilter(it) }

    init {
        fragment.viewLifecycleOwner.lifecycleScope.launch {
            fragment.viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                (fragment.requireActivity() as MainActivity).reader.genreListFlow.collectLatest { newList ->
                    if (newList.isNotEmpty()) {
                        callback.invoke()
                    }
                    submitList(newList)
                }
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder =
        ViewHolder(
            LayoutInflater.from(parent.context)
                .inflate(R.layout.adapter_search_genre, parent, false)
        )

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val actualPosition = position % colorFilters.size
        holder.imageView.colorFilter = colorFilters[actualPosition]

        val item = list[position]
        holder.genreTitle.text = item.title ?: ""
        holder.imageView.load(item.songList.firstOrNull()?.mediaMetadata?.artworkUri) {
            crossfade(true)
            error(R.drawable.default_cover)
            fallback(R.drawable.default_cover)
        }
        holder.itemView.setOnClickListener {
            (fragment.requireActivity() as MainActivity).fragmentSwitcherView.addFragmentToCurrentStack(
                GenreDetailFragment.newInstance(item.title ?: "")
            )
        }
    }

    override fun getItemCount(): Int = list.size

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val imageView: ImageView = view.findViewById(R.id.imageView)
        val genreTitle: TextView = view.findViewById(R.id.genre_title)
    }

    private fun submitList(newList: List<Genre>) {
        val diffResult = DiffUtil.calculateDiff(GenreDiffCallback(list, newList))
        list = newList
        diffResult.dispatchUpdatesTo(this)
    }

    class GenreDiffCallback(
        private val oldList: List<Genre>,
        private val newList: List<Genre>
    ) : DiffUtil.Callback() {
        override fun getOldListSize(): Int = oldList.size
        override fun getNewListSize(): Int = newList.size
        override fun areItemsTheSame(oldItemPosition: Int, newItemPosition: Int): Boolean =
            oldList[oldItemPosition].id == newList[newItemPosition].id

        override fun areContentsTheSame(oldItemPosition: Int, newItemPosition: Int): Boolean =
            oldList[oldItemPosition] == newList[newItemPosition]
    }

    private fun createMonochromeFilter(color: Int): ColorMatrixColorFilter {
        val r = (color shr 16 and 0xFF) / 255f
        val g = (color shr 8 and 0xFF) / 255f
        val b = (color and 0xFF) / 255f

        val matrix = ColorMatrix(
            floatArrayOf(
                0.299f * r, 0.587f * r, 0.114f * r, 0f, 0f,
                0.299f * g, 0.587f * g, 0.114f * g, 0f, 0f,
                0.299f * b, 0.587f * b, 0.114f * b, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )
        )
        return ColorMatrixColorFilter(matrix)
    }
}
