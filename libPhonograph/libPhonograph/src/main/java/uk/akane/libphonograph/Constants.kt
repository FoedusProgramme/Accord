package uk.akane.libphonograph

import android.net.Uri
import androidx.core.net.toUri

object Constants {
    val baseAlbumCoverUri: Uri = "content://media/external/audio/albumart".toUri()
}
