package uk.akane.libphonograph.manipulator

import android.content.Context
import java.io.File

object ItemManipulator {
    fun createPlaylist(context: Context, name: String): File {
        val cleanName = name.trim().replace(Regex("[\\\\/:*?\"<>|]"), "_").ifEmpty { "Playlist" }
        val dir = PlaylistSerializer.getPrivatePlaylistsDir(context)
        var target = File(dir, "$cleanName.m3u")
        var suffix = 1
        while (target.exists()) {
            target = File(dir, "${cleanName}_$suffix.m3u")
            suffix++
        }
        PlaylistSerializer.writePrivatePlaylistEntries(target, emptyList())
        return target
    }

    fun addToPlaylist(context: Context, outFile: File, files: List<File>) {
        val existing = PlaylistSerializer.readPrivatePlaylistEntries(outFile).toMutableList()
        files.forEach { file ->
            val path = file.absolutePath
            if (!existing.contains(path)) {
                existing.add(path)
            }
        }
        PlaylistSerializer.writePrivatePlaylistEntries(outFile, existing)
    }

    fun deletePlaylist(context: Context, outFile: File): Boolean {
        return if (PlaylistSerializer.isAppPrivatePlaylist(context, outFile) && outFile.exists()) {
            outFile.delete()
        } else {
            false
        }
    }
}
