package uk.akane.accord.logic.player

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uk.akane.accord.ui.viewmodels.AccordViewModel
import uk.akane.libphonograph.reader.SimpleReader
import uk.akane.libphonograph.reader.SimpleReaderResult

object MediaUtils {
    /**
     * [getAllSongs] gets all of your songs from your local disk.
     *
     * @param context
     * @return
     */
    private fun getAllSongs(context: Context): SimpleReaderResult {
        return SimpleReader.readFromMediaStore(context)
    }

    fun updateLibraryWithInCoroutine(viewModel: AccordViewModel, context: Context, then: (() -> Unit)? = null) {
        CoroutineScope(Dispatchers.IO).launch {
            val pairObject = getAllSongs(context)
            withContext(Dispatchers.Main) {
                viewModel.mediaItemList.value = pairObject.songList
                viewModel.albumItemList.value = pairObject.albumList
                viewModel.artistItemList.value = pairObject.artistList
                viewModel.albumArtistItemList.value = pairObject.albumArtistList
                viewModel.genreItemList.value = pairObject.genreList
                viewModel.dateItemList.value = pairObject.dateList
                viewModel.folderStructure.value = pairObject.folderStructure
                viewModel.shallowFolderStructure.value = pairObject.shallowFolder
                viewModel.allFolderSet.value = pairObject.folders
                then?.invoke()
            }
        }
    }
}