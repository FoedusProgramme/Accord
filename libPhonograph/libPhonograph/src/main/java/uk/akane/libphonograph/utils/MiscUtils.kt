package uk.akane.libphonograph.utils

import java.io.File

object MiscUtils {
    private val coverNames = listOf(
        "cover.jpg", "cover.jpeg", "cover.png", "cover.webp",
        "folder.jpg", "folder.jpeg", "folder.png", "folder.webp",
        "album.jpg", "album.jpeg", "album.png", "album.webp",
        "front.jpg", "front.jpeg", "front.png", "front.webp"
    )

    fun findBestCover(folder: File): File? {
        if (!folder.exists() || !folder.isDirectory) return null
        val files = folder.listFiles() ?: return null
        val byName = files.associateBy { it.name.lowercase() }
        for (name in coverNames) {
            byName[name]?.let { if (it.isFile) return it }
        }
        return files.firstOrNull {
            it.isFile && it.extension.lowercase() in setOf("jpg", "jpeg", "png", "webp")
        }
    }
}
