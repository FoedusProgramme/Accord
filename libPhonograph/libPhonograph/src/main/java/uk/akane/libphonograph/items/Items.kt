package uk.akane.libphonograph.items

import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import java.io.File

const val EXTRA_ADD_DATE = "add_date"
const val EXTRA_ALBUM_ID = "album_id"
const val EXTRA_ALBUM_YEAR = "album_year"
const val EXTRA_ARTIST_ID = "artist_id"
const val EXTRA_AUTHOR = "author"
const val EXTRA_CD_TRACK_NUMBER = "cd_track_number"
const val EXTRA_MODIFIED_DATE = "modified_date"
const val EXTRA_PATH = "path"

inline val MediaMetadata.addDate: Long?
    get() = extras?.getLong(EXTRA_ADD_DATE, -1L)?.takeIf { it >= 0L }

inline val MediaMetadata.albumId: Long?
    get() = extras?.getLong(EXTRA_ALBUM_ID, -1L)?.takeIf { it >= 0L }

inline val MediaMetadata.albumYear: Int?
    get() = extras?.getInt(EXTRA_ALBUM_YEAR, -1)?.takeIf { it >= 0 }

inline val MediaMetadata.artistId: Long?
    get() = extras?.getLong(EXTRA_ARTIST_ID, -1L)?.takeIf { it >= 0L }

inline val MediaMetadata.author: String?
    get() = extras?.getString(EXTRA_AUTHOR)

inline val MediaMetadata.cdTrackNumber: Int?
    get() = extras?.getInt(EXTRA_CD_TRACK_NUMBER, -1)?.takeIf { it >= 0 }

inline val MediaMetadata.modifiedDate: Long?
    get() = extras?.getLong(EXTRA_MODIFIED_DATE, -1L)?.takeIf { it >= 0L }

inline val MediaMetadata.filePath: String?
    get() = extras?.getString(EXTRA_PATH)

interface Item {
    val id: Long?
    val title: String?
    val songList: List<MediaItem>
}

data class Album(
    override val id: Long?,
    override val title: String?,
    val albumArtist: String?,
    val albumYear: Int?,
    val cover: Uri?,
    override val songList: List<MediaItem>
) : Item

data class Artist(
    override val id: Long?,
    override val title: String?,
    override val songList: List<MediaItem>,
    val albumList: List<Album>
) : Item

data class Date(
    override val id: Long?,
    override val title: String?,
    override val songList: List<MediaItem>
) : Item

data class Genre(
    override val id: Long?,
    override val title: String?,
    override val songList: List<MediaItem>
) : Item

open class Playlist(
    override val id: Long?,
    override val title: String?,
    open val path: File?,
    override val songList: List<MediaItem>
) : Item {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is Playlist) return false
        return id == other.id && title == other.title && path == other.path && songList == other.songList
    }

    override fun hashCode(): Int {
        var result = id?.hashCode() ?: 0
        result = 31 * result + (title?.hashCode() ?: 0)
        result = 31 * result + (path?.hashCode() ?: 0)
        result = 31 * result + songList.hashCode()
        return result
    }
}

data class FileNode(
    val folderName: String,
    val folderList: MutableMap<String, FileNode> = mutableMapOf(),
    val songList: MutableList<MediaItem> = mutableListOf()
)
