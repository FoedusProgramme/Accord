package uk.akane.libphonograph.manipulator

import android.content.Context
import java.io.File

object PlaylistSerializer {
    const val ACCORD_ID_PREFIX = "#ACCORD_ID:"

    fun getPrivatePlaylistsDir(context: Context): File {
        return File(context.filesDir, "playlists").apply {
            if (!exists()) mkdirs()
        }
    }

    fun isAppPrivatePlaylist(context: Context, file: File): Boolean {
        val dir = getPrivatePlaylistsDir(context).canonicalPath
        return runCatching {
            file.canonicalPath.startsWith(dir)
        }.getOrDefault(false)
    }

    fun readPrivatePlaylistEntries(file: File): List<String> {
        if (!file.exists()) return emptyList()
        return runCatching {
            file.readLines()
                .map { it.trim() }
                .filter { it.isNotEmpty() && (!it.startsWith("#") || it.startsWith(ACCORD_ID_PREFIX)) }
        }.getOrDefault(emptyList())
    }

    fun writePrivatePlaylistEntries(file: File, entries: List<String>) {
        file.parentFile?.let { if (!it.exists()) it.mkdirs() }
        val lines = buildList {
            add("#EXTM3U")
            addAll(entries.distinct())
        }
        file.writeText(lines.joinToString("\n") + "\n")
    }
}
