package uk.akane.libphonograph.reader

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import uk.akane.libphonograph.Constants
import uk.akane.libphonograph.dynamicitem.Favorite
import uk.akane.libphonograph.dynamicitem.RecentlyAdded
import uk.akane.libphonograph.items.Album
import uk.akane.libphonograph.items.Artist
import uk.akane.libphonograph.items.Date
import uk.akane.libphonograph.items.EXTRA_ADD_DATE
import uk.akane.libphonograph.items.EXTRA_ALBUM_ID
import uk.akane.libphonograph.items.EXTRA_ALBUM_YEAR
import uk.akane.libphonograph.items.EXTRA_ARTIST_ID
import uk.akane.libphonograph.items.EXTRA_AUTHOR
import uk.akane.libphonograph.items.EXTRA_CD_TRACK_NUMBER
import uk.akane.libphonograph.items.EXTRA_MODIFIED_DATE
import uk.akane.libphonograph.items.EXTRA_PATH
import uk.akane.libphonograph.items.FileNode
import uk.akane.libphonograph.items.Genre
import uk.akane.libphonograph.items.Playlist
import uk.akane.libphonograph.items.addDate
import uk.akane.libphonograph.items.albumId
import uk.akane.libphonograph.manipulator.PlaylistSerializer
import java.io.File
import java.util.Locale

data class SimpleReaderResult(
    val songList: List<MediaItem> = emptyList(),
    val albumList: List<Album> = emptyList(),
    val artistList: List<Artist> = emptyList(),
    val albumArtistList: List<Artist> = emptyList(),
    val genreList: List<Genre> = emptyList(),
    val dateList: List<Date> = emptyList(),
    val playlistList: List<Playlist> = emptyList(),
    val folderStructure: FileNode = FileNode(""),
    val shallowFolder: FileNode = FileNode(""),
    val folders: Set<String> = emptySet()
)

object SimpleReader {
    private val RECORDING_DIR_NAMES = setOf(
        "soundrecorder",
        "sound_recorder",
        "sound_rec",
        "recordings",
        "recording",
        "recorder",
        "phonerecord",
        "phonesummaryrecord",
        "callrecord",
        "callrecords",
        "callrecording",
        "callrecordings",
        "call_rec",
        "voicerecorder",
        "voice_recorder",
        "voicenotes",
        "voice_notes"
    )

    private fun isRecordingPath(parentPath: String): Boolean {
        if (parentPath.isEmpty()) return false
        val segments = parentPath.split(File.separatorChar)
            .filter { it.isNotEmpty() }
            .map { it.lowercase(Locale.ROOT) }
        // Anything organized under a Music folder is user music; rely on MediaStore's
        // IS_RECORDING flag (API 31+) there instead of guessing from folder names.
        if ("music" in segments) return false
        return segments.any { it in RECORDING_DIR_NAMES }
    }

    private fun isBlackListed(parentPath: String, blackListSet: Set<String>): Boolean {
        if (parentPath.isEmpty()) return false
        return blackListSet.any { raw ->
            val blocked = raw.trimEnd(File.separatorChar)
            blocked.isNotEmpty() &&
                (parentPath == blocked || parentPath.startsWith(blocked + File.separatorChar))
        }
    }

    private fun hasAudioPermission(context: Context): Boolean {
        val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        return ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
    }

    fun readFromMediaStore(
        context: Context,
        blackListSet: Set<String> = emptySet(),
        minSongLengthSeconds: Long = 0L,
        shouldUseEnhancedCoverReading: Boolean? = null,
        albumCoverScheme: String = "gramophoneAlbumCover"
    ): SimpleReaderResult {
        if (!hasAudioPermission(context)) {
            return SimpleReaderResult()
        }

        val resolver = context.contentResolver
        val songs = mutableListOf<MediaItem>()
        val songById = mutableMapOf<Long, MediaItem>()
        val songByPath = mutableMapOf<String, MediaItem>()

        val projection = mutableListOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ARTIST_ID,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.YEAR,
            MediaStore.Audio.Media.TRACK,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.DATE_MODIFIED
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            projection.add(MediaStore.Audio.Media.ALBUM_ARTIST)
            projection.add(MediaStore.Audio.Media.AUTHOR)
            projection.add(MediaStore.Audio.Media.CD_TRACK_NUMBER)
            projection.add(MediaStore.Audio.Media.GENRE)
            projection.add(MediaStore.Audio.Media.GENRE_ID)
        }

        val selection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND (${MediaStore.Audio.Media.IS_RECORDING} IS NULL OR ${MediaStore.Audio.Media.IS_RECORDING} = 0)"
        } else {
            "${MediaStore.Audio.Media.IS_MUSIC} != 0"
        }
        val albumMap = linkedMapOf<Long, MutableList<MediaItem>>()
        val albumInfoMap = mutableMapOf<Long, Triple<String?, String?, Int?>>()
        val artistMap = linkedMapOf<Long, MutableList<MediaItem>>()
        val artistNameMap = mutableMapOf<Long, String?>()
        val albumArtistMap = linkedMapOf<String, MutableList<MediaItem>>()
        val genreMap = linkedMapOf<String, MutableList<MediaItem>>()
        val dateMap = linkedMapOf<Int, MutableList<MediaItem>>()
        val foldersSet = linkedSetOf<String>()
        val rootFolderNode = FileNode("")
        val shallowFolderNode = FileNode("")

        runCatching {
            resolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection.toTypedArray(),
                selection,
                null,
                "${MediaStore.Audio.Media.TITLE} ASC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val artistIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST_ID)
                val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val dataCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
                val yearCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.YEAR)
                val trackCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TRACK)
                val addDateCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
                val modDateCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_MODIFIED)

                val albumArtistCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM_ARTIST)
                } else -1
                val authorCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.AUTHOR)
                } else -1
                val cdTrackCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.CD_TRACK_NUMBER)
                } else -1
                val genreCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.GENRE)
                } else -1

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val path = cursor.getString(dataCol) ?: continue
                    val durationMs = cursor.getLong(durationCol)
                    if (minSongLengthSeconds > 0 && durationMs < minSongLengthSeconds * 1000L) {
                        continue
                    }
                    val file = File(path)
                    val parentPath = file.parent ?: ""
                    if (isRecordingPath(parentPath) || isBlackListed(parentPath, blackListSet)) {
                        continue
                    }

                    val title = cursor.getString(titleCol) ?: file.nameWithoutExtension
                    val artist = cursor.getString(artistCol)
                    val artistId = cursor.getLong(artistIdCol)
                    val album = cursor.getString(albumCol)
                    val albumId = cursor.getLong(albumIdCol)
                    val year = cursor.getInt(yearCol).takeIf { it > 0 }
                    val rawTrack = cursor.getInt(trackCol)
                    val discNumber = if (rawTrack >= 1000) rawTrack / 1000 else null
                    val trackNumber = if (rawTrack > 0) rawTrack % 1000 else null
                    val addDate = cursor.getLong(addDateCol)
                    val modDate = cursor.getLong(modDateCol)
                    val albumArtist = if (albumArtistCol >= 0) cursor.getString(albumArtistCol) else null
                    val author = if (authorCol >= 0) cursor.getString(authorCol) else null
                    val cdTrackStr = if (cdTrackCol >= 0) cursor.getString(cdTrackCol) else null
                    val cdTrackInt = cdTrackStr?.substringBefore("/")?.toIntOrNull()
                    val genreName = if (genreCol >= 0) cursor.getString(genreCol) else null

                    val songUri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
                    val artworkUri: Uri = if (shouldUseEnhancedCoverReading == true && parentPath.isNotEmpty()) {
                        Uri.Builder()
                            .scheme(albumCoverScheme)
                            .authority(albumId.toString())
                            .path(parentPath)
                            .build()
                    } else {
                        ContentUris.withAppendedId(Constants.baseAlbumCoverUri, albumId)
                    }

                    val extras = Bundle().apply {
                        putLong(EXTRA_ADD_DATE, addDate)
                        putLong(EXTRA_MODIFIED_DATE, modDate)
                        putLong(EXTRA_ALBUM_ID, albumId)
                        putLong(EXTRA_ARTIST_ID, artistId)
                        if (year != null) putInt(EXTRA_ALBUM_YEAR, year)
                        if (author != null) putString(EXTRA_AUTHOR, author)
                        if (cdTrackInt != null) putInt(EXTRA_CD_TRACK_NUMBER, cdTrackInt)
                        if (path.isNotEmpty()) putString(EXTRA_PATH, path)
                    }

                    val metadata = MediaMetadata.Builder()
                        .setTitle(title)
                        .setArtist(artist)
                        .setAlbumTitle(album)
                        .setAlbumArtist(albumArtist ?: artist)
                        .setDurationMs(durationMs)
                        .setTrackNumber(trackNumber)
                        .setDiscNumber(discNumber)
                        .setReleaseYear(year)
                        .setGenre(genreName)
                        .setArtworkUri(artworkUri)
                        .setIsBrowsable(false)
                        .setIsPlayable(true)
                        .setExtras(extras)
                        .build()

                    val mediaItem = MediaItem.Builder()
                        .setMediaId(id.toString())
                        .setUri(songUri)
                        .setMediaMetadata(metadata)
                        .build()

                    songs.add(mediaItem)
                    songById[id] = mediaItem
                    songByPath[path] = mediaItem

                    albumMap.getOrPut(albumId) { mutableListOf() }.add(mediaItem)
                    if (!albumInfoMap.containsKey(albumId)) {
                        albumInfoMap[albumId] = Triple(album, albumArtist ?: artist, year)
                    }

                    artistMap.getOrPut(artistId) { mutableListOf() }.add(mediaItem)
                    artistNameMap.putIfAbsent(artistId, artist)

                    val resolvedAlbumArtist = (albumArtist ?: artist ?: "").ifBlank { "Unknown Artist" }
                    albumArtistMap.getOrPut(resolvedAlbumArtist) { mutableListOf() }.add(mediaItem)

                    if (!genreName.isNullOrBlank()) {
                        genreMap.getOrPut(genreName) { mutableListOf() }.add(mediaItem)
                    }
                    if (year != null) {
                        dateMap.getOrPut(year) { mutableListOf() }.add(mediaItem)
                    }
                    if (parentPath.isNotEmpty()) {
                        foldersSet.add(parentPath)
                        val folderName = File(parentPath).name
                        shallowFolderNode.folderList.getOrPut(folderName) { FileNode(folderName) }
                            .songList.add(mediaItem)

                        var current = rootFolderNode
                        for (part in parentPath.split(File.separatorChar).filter { it.isNotEmpty() }) {
                            current = current.folderList.getOrPut(part) { FileNode(part) }
                        }
                        current.songList.add(mediaItem)
                    }
                }
            }
        }

        val albums = albumMap.map { (albumId, trackList) ->
            val info = albumInfoMap[albumId]
            val cover = trackList.firstOrNull()?.mediaMetadata?.artworkUri
                ?: ContentUris.withAppendedId(Constants.baseAlbumCoverUri, albumId)
            Album(
                id = albumId,
                title = info?.first,
                albumArtist = info?.second,
                albumYear = info?.third,
                cover = cover,
                songList = trackList
            )
        }

        val albumById = albums.associateBy { it.id }

        val artists = artistMap.map { (artistId, trackList) ->
            val artistAlbums = trackList.mapNotNull { it.mediaMetadata.albumId }.distinct()
                .mapNotNull { albumById[it] }
            Artist(
                id = artistId,
                title = artistNameMap[artistId],
                songList = trackList,
                albumList = artistAlbums
            )
        }

        val albumArtists = albumArtistMap.entries.mapIndexed { idx, (name, trackList) ->
            val artistAlbums = trackList.mapNotNull { it.mediaMetadata.albumId }.distinct()
                .mapNotNull { albumById[it] }
            Artist(
                id = idx.toLong(),
                title = name,
                songList = trackList,
                albumList = artistAlbums
            )
        }

        val genres = genreMap.entries.mapIndexed { idx, (name, trackList) ->
            Genre(id = idx.toLong(), title = name, songList = trackList)
        }

        val dates = dateMap.entries.sortedByDescending { it.key }.map { (year, trackList) ->
            Date(id = year.toLong(), title = year.toString(), songList = trackList)
        }

        val playlists = mutableListOf<Playlist>()
        playlists.add(Favorite(emptyList()))
        val recentSongs = songs.sortedByDescending { it.mediaMetadata.addDate ?: 0L }.take(25)
        playlists.add(RecentlyAdded(recentSongs))

        // Read app-private playlists
        val privateDir = PlaylistSerializer.getPrivatePlaylistsDir(context)
        privateDir.listFiles { f -> f.isFile && f.extension.equals("m3u", ignoreCase = true) }
            ?.sortedBy { it.nameWithoutExtension.lowercase() }
            ?.forEach { file ->
                val entries = PlaylistSerializer.readPrivatePlaylistEntries(file)
                val resolvedSongs = entries.mapNotNull { entry ->
                    if (entry.startsWith(PlaylistSerializer.ACCORD_ID_PREFIX)) {
                        val id = entry.removePrefix(PlaylistSerializer.ACCORD_ID_PREFIX).toLongOrNull()
                        id?.let { songById[it] }
                    } else {
                        songByPath[entry]
                    }
                }
                playlists.add(
                    Playlist(
                        id = null,
                        title = file.nameWithoutExtension,
                        path = file,
                        songList = resolvedSongs
                    )
                )
            }

        return SimpleReaderResult(
            songList = songs,
            albumList = albums,
            artistList = artists,
            albumArtistList = albumArtists,
            genreList = genres,
            dateList = dates,
            playlistList = playlists,
            folderStructure = rootFolderNode,
            shallowFolder = shallowFolderNode,
            folders = foldersSet
        )
    }
}
