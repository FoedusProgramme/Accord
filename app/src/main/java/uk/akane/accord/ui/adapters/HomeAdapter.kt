package uk.akane.accord.ui.adapters

import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.media3.common.MediaItem
import androidx.recyclerview.widget.RecyclerView
import coil3.load
import coil3.request.crossfade
import coil3.request.error
import uk.akane.accord.R
import uk.akane.accord.logic.player.AppleMusicFeatures
import uk.akane.libphonograph.items.Album

class HomeMixAdapter(
    private val onMixClick: (AppleMusicFeatures.MadeForYouMix) -> Unit
) : RecyclerView.Adapter<HomeMixAdapter.ViewHolder>() {

    private var items: List<AppleMusicFeatures.MadeForYouMix> = emptyList()

    fun submitList(newItems: List<AppleMusicFeatures.MadeForYouMix>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.layout_home_mix_card, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        holder.title.text = item.title
        holder.subtitle.text = item.subtitle
        holder.icon.setImageResource(item.iconRes ?: R.drawable.ic_music_note)
        holder.gradientBg.background = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(item.gradientStart, item.gradientEnd)
        )
        holder.itemView.setOnClickListener { onMixClick(item) }
    }

    override fun getItemCount(): Int = items.size

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val gradientBg: View = view.findViewById(R.id.gradient_bg)
        val icon: ImageView = view.findViewById(R.id.mix_icon)
        val title: TextView = view.findViewById(R.id.mix_title)
        val subtitle: TextView = view.findViewById(R.id.mix_subtitle)
    }
}

class HomeMediaAdapter(
    private val onSongClick: (MediaItem, List<MediaItem>, Int) -> Unit
) : RecyclerView.Adapter<HomeMediaAdapter.ViewHolder>() {

    private var items: List<MediaItem> = emptyList()

    fun submitList(newItems: List<MediaItem>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.layout_home_album_card, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        holder.title.text = item.mediaMetadata.title ?: ""
        holder.subtitle.text = item.mediaMetadata.artist ?: ""
        holder.cover.load(item.mediaMetadata.artworkUri) {
            crossfade(true)
            error(R.drawable.default_cover)
        }
        holder.itemView.setOnClickListener {
            val pos = holder.bindingAdapterPosition
            if (pos == RecyclerView.NO_POSITION || pos !in items.indices) return@setOnClickListener
            onSongClick(item, items, pos)
        }
    }

    override fun getItemCount(): Int = items.size

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val cover: ImageView = view.findViewById(R.id.cover)
        val title: TextView = view.findViewById(R.id.title)
        val subtitle: TextView = view.findViewById(R.id.subtitle)
    }
}

class HomeAlbumAdapter(
    private val onAlbumClick: (Album) -> Unit
) : RecyclerView.Adapter<HomeAlbumAdapter.ViewHolder>() {

    private var items: List<Album> = emptyList()

    fun submitList(newItems: List<Album>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.layout_home_album_card, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val album = items[position]
        holder.title.text = album.title ?: ""
        holder.subtitle.text = album.albumArtist ?: ""
        holder.cover.load(album.cover) {
            crossfade(true)
            error(R.drawable.default_cover)
        }
        holder.itemView.setOnClickListener { onAlbumClick(album) }
    }

    override fun getItemCount(): Int = items.size

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val cover: ImageView = view.findViewById(R.id.cover)
        val title: TextView = view.findViewById(R.id.title)
        val subtitle: TextView = view.findViewById(R.id.subtitle)
    }
}