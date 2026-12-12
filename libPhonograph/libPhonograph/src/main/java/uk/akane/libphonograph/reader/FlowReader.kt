package uk.akane.libphonograph.reader

import android.content.Context
import androidx.media3.common.MediaItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import uk.akane.libphonograph.items.Album
import uk.akane.libphonograph.items.Artist
import uk.akane.libphonograph.items.Date
import uk.akane.libphonograph.items.FileNode
import uk.akane.libphonograph.items.Genre
import uk.akane.libphonograph.items.Playlist

class FlowReader(
    private val context: Context,
    private val minYearFlow: StateFlow<Int>,
    private val blackListSetFlow: StateFlow<Set<String>>,
    private val shouldUseEnhancedCoverReadingFlow: StateFlow<Boolean?>,
    private val minSongLengthSecondsFlow: StateFlow<Long>,
    private val shouldIncludeExtraFormatFlow: StateFlow<Boolean>,
    private val albumCoverScheme: String = "gramophoneAlbumCover"
) {
    private val _songListFlow = MutableStateFlow<List<MediaItem>>(emptyList())
    val songListFlow: StateFlow<List<MediaItem>> = _songListFlow.asStateFlow()

    private val _albumListFlow = MutableStateFlow<List<Album>>(emptyList())
    val albumListFlow: StateFlow<List<Album>> = _albumListFlow.asStateFlow()

    private val _artistListFlow = MutableStateFlow<List<Artist>>(emptyList())
    val artistListFlow: StateFlow<List<Artist>> = _artistListFlow.asStateFlow()

    private val _albumArtistListFlow = MutableStateFlow<List<Artist>>(emptyList())
    val albumArtistListFlow: StateFlow<List<Artist>> = _albumArtistListFlow.asStateFlow()

    private val _genreListFlow = MutableStateFlow<List<Genre>>(emptyList())
    val genreListFlow: StateFlow<List<Genre>> = _genreListFlow.asStateFlow()

    private val _dateListFlow = MutableStateFlow<List<Date>>(emptyList())
    val dateListFlow: StateFlow<List<Date>> = _dateListFlow.asStateFlow()

    private val _playlistListFlow = MutableStateFlow<List<Playlist>>(emptyList())
    val playlistListFlow: StateFlow<List<Playlist>> = _playlistListFlow.asStateFlow()

    private val _folderStructureFlow = MutableStateFlow(FileNode(""))
    val folderStructureFlow: StateFlow<FileNode> = _folderStructureFlow.asStateFlow()

    private val _shallowFolderFlow = MutableStateFlow(FileNode(""))
    val shallowFolderFlow: StateFlow<FileNode> = _shallowFolderFlow.asStateFlow()

    private val _foldersFlow = MutableStateFlow<Set<String>>(emptySet())
    val foldersFlow: StateFlow<Set<String>> = _foldersFlow.asStateFlow()

    fun refresh() {
        val result = SimpleReader.readFromMediaStore(
            context = context,
            blackListSet = blackListSetFlow.value,
            minSongLengthSeconds = minSongLengthSecondsFlow.value,
            shouldUseEnhancedCoverReading = shouldUseEnhancedCoverReadingFlow.value,
            albumCoverScheme = albumCoverScheme
        )
        _songListFlow.value = result.songList
        _albumListFlow.value = result.albumList
        _artistListFlow.value = result.artistList
        _albumArtistListFlow.value = result.albumArtistList
        _genreListFlow.value = result.genreList
        _dateListFlow.value = result.dateList
        _playlistListFlow.value = result.playlistList
        _folderStructureFlow.value = result.folderStructure
        _shallowFolderFlow.value = result.shallowFolder
        _foldersFlow.value = result.folders
    }
}
