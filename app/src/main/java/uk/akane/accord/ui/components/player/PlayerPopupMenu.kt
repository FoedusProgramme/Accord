package uk.akane.accord.ui.components.player

import android.content.Intent
import android.content.res.Resources
import android.graphics.RectF
import android.view.View
import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uk.akane.accord.R
import uk.akane.accord.logic.dp
import uk.akane.accord.logic.getFile
import uk.akane.accord.logic.player.AudioFormatDetector
import uk.akane.accord.logic.services.PlaybackService
import uk.akane.accord.logic.utils.CalculationUtils.convertDurationToTimeStamp
import uk.akane.accord.ui.MainActivity
import uk.akane.accord.ui.adapters.browse.PlaylistAdapter
import uk.akane.accord.ui.fragments.browse.AlbumDetailFragment
import uk.akane.accord.ui.fragments.browse.AddPlaylistFragment
import uk.akane.cupertino.widget.popup.PopupHelper
import uk.akane.cupertino.widget.popup.PopupMenuHost
import uk.akane.cupertino.widget.popup.showPopupMenuFromAnchor
import uk.akane.cupertino.widget.popup.showPopupMenuFromAnchorRect
import uk.akane.libphonograph.items.albumYear
import uk.akane.libphonograph.manipulator.ItemManipulator
import uk.akane.libphonograph.manipulator.PlaylistSerializer
import java.io.File

object PlayerPopupMenu {
    private val popupAnchorOffset = 12.dp.px.toInt()
    private val popupBelowGap = 8.dp.px.toInt()

    fun build(
        resources: Resources,
        activity: MainActivity? = null,
        onFavoriteToggle: (() -> Unit)? = null
    ): PopupHelper.PopupEntries {
        val currentItem = activity?.getPlayer()?.currentMediaItem
        val isFav = currentItem != null &&
            PlaylistAdapter.loadFavoriteKeys(activity).contains(PlaylistAdapter.buildSongKey(currentItem))
        val favLabel = if (isFav) {
            resources.getString(R.string.popup_undo_favorite)
        } else {
            resources.getString(R.string.favourite)
        }

        return PopupHelper.PopupMenuBuilder()
            .addMenuEntry(resources, R.drawable.ic_info, R.string.popup_view_credits) {
                if (activity != null && currentItem != null) {
                    activity.lifecycleScope.launch {
                        val badge = withContext(Dispatchers.IO) {
                            AudioFormatDetector.inspectMediaItem(activity, currentItem)
                        }
                        val meta = currentItem.mediaMetadata
                        val durationStr = meta.durationMs?.takeIf { it > 0 }?.let { convertDurationToTimeStamp(it) } ?: "—"
                        val fileExt = currentItem.getFile()?.extension?.uppercase()?.ifBlank { "Audio" } ?: "Audio"
                        val details = buildString {
                            append("Title: ${meta.title ?: "Unknown"}\n")
                            append("Artist: ${meta.artist ?: "Unknown"}\n")
                            append("Album: ${meta.albumTitle ?: "Unknown"}\n")
                            if (!meta.genre.isNullOrBlank()) append("Genre: ${meta.genre}\n")
                            val year = meta.albumYear ?: meta.releaseYear
                            if (year != null && year > 0) append("Year: $year\n")
                            if (meta.trackNumber != null) append("Track #: ${meta.trackNumber}\n")
                            append("Duration: $durationStr\n")
                            if (badge != null) {
                                append(badge.buildDetailSummary())
                            } else {
                                append("Format: $fileExt")
                            }
                        }
                        MaterialAlertDialogBuilder(activity)
                            .setTitle(R.string.popup_view_credits)
                            .setMessage(details)
                            .setPositiveButton(android.R.string.ok, null)
                            .show()
                    }
                }
            }
            .addSpacer()
            .addDestructiveMenuEntry(
                resources,
                R.drawable.ic_trash,
                R.string.popup_delete_from_library
            ) {
                if (activity != null && currentItem != null) {
                    val player = activity.getPlayer()
                    if (player != null && player.mediaItemCount > 0) {
                        val idx = player.currentMediaItemIndex
                        MaterialAlertDialogBuilder(activity)
                            .setTitle(R.string.popup_delete_from_library)
                            .setMessage("Remove \"${currentItem.mediaMetadata.title ?: "this track"}\" from the current queue?")
                            .setPositiveButton("Remove") { _, _ ->
                                if (idx in 0 until player.mediaItemCount) {
                                    player.removeMediaItem(idx)
                                }
                            }
                            .setNegativeButton(R.string.cancel, null)
                            .show()
                    }
                }
            }
            .addMenuEntry(resources, R.drawable.ic_playlist, R.string.popup_add_to_a_playlist) {
                if (activity != null && currentItem != null) {
                    val file = currentItem.getFile()
                    val mediaStoreId = currentItem.mediaId
                        .takeIf { it.startsWith("MediaStore:") }
                        ?.removePrefix("MediaStore:")
                        ?.toLongOrNull()
                    val privateDir = PlaylistSerializer.getPrivatePlaylistsDir(activity)
                    val playlistFiles = privateDir.listFiles { f -> f.isFile && f.extension.equals("m3u", true) }
                        ?.sortedBy { it.nameWithoutExtension.lowercase() }
                        .orEmpty()
                    if (playlistFiles.isEmpty() || (file == null && mediaStoreId == null)) {
                        activity.showContainer(AddPlaylistFragment())
                    } else {
                        val names = playlistFiles.map { it.nameWithoutExtension }.toTypedArray()
                        MaterialAlertDialogBuilder(activity)
                            .setTitle(R.string.popup_add_to_a_playlist)
                            .setItems(names) { _, which ->
                                val targetPlaylist = playlistFiles[which]
                                if (mediaStoreId != null) {
                                    val existing = PlaylistSerializer.readPrivatePlaylistEntries(targetPlaylist)
                                    val entry = "${PlaylistSerializer.ACCORD_ID_PREFIX}$mediaStoreId"
                                    if (!existing.contains(entry)) {
                                        PlaylistSerializer.writePrivatePlaylistEntries(targetPlaylist, existing + entry)
                                    }
                                } else if (file != null) {
                                    ItemManipulator.addToPlaylist(activity, targetPlaylist, listOf(file))
                                }
                                activity.updateLibrary()
                                Toast.makeText(
                                    activity,
                                    "Added to ${names[which]}",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                            .setNeutralButton(R.string.new_playlist) { _, _ ->
                                activity.showContainer(AddPlaylistFragment())
                            }
                            .setNegativeButton(R.string.cancel, null)
                            .show()
                    }
                }
            }
            .addSpacer()
            .addMenuEntry(resources, R.drawable.ic_plus, R.string.popup_share_song) {
                if (activity != null && currentItem != null) {
                    val title = currentItem.mediaMetadata.title ?: "Unknown Track"
                    val artist = currentItem.mediaMetadata.artist ?: "Unknown Artist"
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, "Listening to \"$title\" by $artist on Accord")
                    }
                    activity.startActivity(Intent.createChooser(shareIntent, resources.getString(R.string.popup_share_song)))
                }
            }
            .addMenuEntry(resources, R.drawable.ic_quote, R.string.popup_share_lyrics) {
                if (activity != null) {
                    val lyricsText = PlaybackService.instanceForWidgetAndLyricsOnly?.lyrics?.let { sem ->
                        when (sem) {
                            is uk.akane.accord.logic.player.SemanticLyrics.SyncedLyrics ->
                                sem.text.joinToString("\n") { it.text }
                            is uk.akane.accord.logic.player.SemanticLyrics.UnsyncedLyrics ->
                                sem.unsyncedText.joinToString("\n") { it.first }
                        }
                    }
                    if (lyricsText.isNullOrBlank()) {
                        Toast.makeText(activity, "No lyrics available for this track", Toast.LENGTH_SHORT).show()
                    } else {
                        val title = currentItem?.mediaMetadata?.title ?: "Song"
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, "$title — Lyrics:\n\n$lyricsText")
                        }
                        activity.startActivity(Intent.createChooser(shareIntent, resources.getString(R.string.popup_share_lyrics)))
                    }
                }
            }
            .addMenuEntry(resources, R.drawable.ic_album, R.string.popup_go_to_album) {
                if (activity != null && currentItem != null) {
                    val albumTitle = currentItem.mediaMetadata.albumTitle?.toString()
                        ?.trim()?.ifEmpty { null } ?: "(Unknown Album)"
                    val albumArtist = (currentItem.mediaMetadata.artist?.toString()
                        ?: currentItem.mediaMetadata.albumArtist?.toString())
                        ?.trim()?.ifEmpty { null } ?: "(Unknown Artist)"
                    activity.collapsePlayerPanel()
                    activity.fragmentSwitcherView.addFragmentToCurrentStack(
                        AlbumDetailFragment.newInstance(albumTitle, albumArtist)
                    )
                }
            }
            .addMenuEntry(resources, R.drawable.ic_airplay_radio, R.string.popup_create_station) {
                if (activity != null) {
                    activity.playStationFromSeed(currentItem)
                    Toast.makeText(activity, "Station started", Toast.LENGTH_SHORT).show()
                }
            }
            .addMenuEntry(
                androidx.core.content.res.ResourcesCompat.getDrawable(resources, R.drawable.ic_microphone, null),
                "Start DJ from this song"
            ) {
                activity?.startDj(currentItem)
            }
            .addMenuEntry(
                androidx.core.content.res.ResourcesCompat.getDrawable(resources, R.drawable.ic_settings, null),
                "Audio & Sleep Timer"
            ) {
                activity?.showAudioSettingsDialog()
            }
            .addSpacer()
            .addMenuEntry(
                androidx.core.content.res.ResourcesCompat.getDrawable(resources, uk.akane.cupertino.R.drawable.ic_star_filled, null),
                favLabel
            ) {
                onFavoriteToggle?.invoke()
            }
            .build()
    }

    fun show(
        host: PopupMenuHost,
        anchorView: View,
        showBelow: Boolean = false,
        backgroundView: View? = null,
        activity: MainActivity? = null,
        onFavoriteToggle: (() -> Unit)? = null,
        onDismiss: (() -> Unit)? = null
    ) {
        val entries = build(anchorView.resources, activity, onFavoriteToggle)
        val anchorOffsetY = if (showBelow) popupAnchorOffset else 0
        val belowGap = if (showBelow) popupBelowGap else 0
        host.showPopupMenuFromAnchor(
            entries = entries,
            anchorView = anchorView,
            showBelow = showBelow,
            alignToRight = true,
            anchorOffsetY = anchorOffsetY,
            belowGapPx = belowGap,
            backgroundView = backgroundView,
            onDismiss = onDismiss
        )
    }

    fun show(
        host: PopupMenuHost,
        anchorView: View,
        anchorRect: RectF,
        showBelow: Boolean = false,
        backgroundView: View? = null,
        activity: MainActivity? = null,
        onFavoriteToggle: (() -> Unit)? = null,
        onDismiss: (() -> Unit)? = null
    ) {
        val entries = build(anchorView.resources, activity, onFavoriteToggle)
        val anchorOffsetY = if (showBelow) popupAnchorOffset else 0
        val belowGap = if (showBelow) popupBelowGap else 0
        host.showPopupMenuFromAnchorRect(
            entries = entries,
            anchorView = anchorView,
            anchorRect = anchorRect,
            showBelow = showBelow,
            alignToRight = true,
            anchorOffsetY = anchorOffsetY,
            belowGapPx = belowGap,
            backgroundView = backgroundView,
            onDismiss = onDismiss
        )
    }
}
