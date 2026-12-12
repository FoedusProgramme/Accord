package uk.akane.libphonograph.dynamicitem

import androidx.media3.common.MediaItem
import uk.akane.libphonograph.items.Playlist

class Favorite(
    songList: List<MediaItem>
) : Playlist(null, "Favorite", null, songList)

class RecentlyAdded(
    songList: List<MediaItem>
) : Playlist(null, "Recently Added", null, songList)
