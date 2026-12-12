package uk.akane.accord.logic.player

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.core.content.edit
import androidx.media3.common.MediaItem
import androidx.media3.session.MediaController
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import uk.akane.accord.R
import uk.akane.accord.ui.adapters.browse.PlaylistAdapter
import uk.akane.libphonograph.items.addDate
import uk.akane.libphonograph.items.albumId
import uk.akane.libphonograph.items.artistId

object AppleMusicFeatures {
    private const val PREFS_NAME = "accord_apple_music_prefs"
    private const val KEY_RECENTLY_PLAYED = "recently_played_ids"
    private const val KEY_AUTOPLAY = "autoplay_enabled"
    private const val KEY_SOUND_CHECK = "sound_check_enabled"
    private const val KEY_CROSSFADE_SEC = "crossfade_seconds"
    private const val KEY_PLAYBACK_SPEED = "playback_speed"
    private const val MAX_RECENTLY_PLAYED = 20

    private val handler = Handler(Looper.getMainLooper())
    private var sleepRunnable: Runnable? = null
    private var sleepEndTimeMs: Long = 0L

    private val _sleepTimerActiveFlow = MutableStateFlow(false)
    val sleepTimerActiveFlow: StateFlow<Boolean> = _sleepTimerActiveFlow.asStateFlow()

    private val _sleepAtEndOfTrackFlow = MutableStateFlow(false)
    val sleepAtEndOfTrackFlow: StateFlow<Boolean> = _sleepAtEndOfTrackFlow.asStateFlow()

    private val _recentlyPlayedVersionFlow = MutableStateFlow(0)
    val recentlyPlayedVersionFlow: StateFlow<Int> = _recentlyPlayedVersionFlow.asStateFlow()

    fun recordPlayedSong(context: Context, mediaItem: MediaItem?) {
        val mediaId = mediaItem?.mediaId?.takeIf { it.isNotBlank() } ?: return
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val current = getRecentlyPlayedIds(context).toMutableList()
        current.remove(mediaId)
        current.add(0, mediaId)
        val trimmed = current.take(MAX_RECENTLY_PLAYED)
        prefs.edit { putString(KEY_RECENTLY_PLAYED, trimmed.joinToString(",")) }
        _recentlyPlayedVersionFlow.value += 1
    }

    fun getRecentlyPlayedIds(context: Context): List<String> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_RECENTLY_PLAYED, "").orEmpty()
        if (raw.isBlank()) return emptyList()
        return raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }
    }

    fun getRecentlyPlayedSongs(context: Context, allSongs: List<MediaItem>): List<MediaItem> {
        val byId = allSongs.associateBy { it.mediaId }
        return getRecentlyPlayedIds(context).mapNotNull { byId[it] }
    }

    fun isAutoplayEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_AUTOPLAY, true)

    fun setAutoplayEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit { putBoolean(KEY_AUTOPLAY, enabled) }
    }

    fun isSoundCheckEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_SOUND_CHECK, false)

    fun setSoundCheckEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit { putBoolean(KEY_SOUND_CHECK, enabled) }
    }

    fun getCrossfadeSeconds(context: Context): Int =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_CROSSFADE_SEC, 0)

    fun setCrossfadeSeconds(context: Context, seconds: Int) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit { putInt(KEY_CROSSFADE_SEC, seconds.coerceIn(0, 12)) }
    }

    fun getPlaybackSpeed(context: Context): Float =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getFloat(KEY_PLAYBACK_SPEED, 1.0f)

    fun setPlaybackSpeed(context: Context, speed: Float) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit { putFloat(KEY_PLAYBACK_SPEED, speed.coerceIn(0.5f, 2.0f)) }
    }

    fun buildStationQueue(
        seed: MediaItem?,
        allSongs: List<MediaItem>,
        limit: Int = 25
    ): List<MediaItem> {
        if (allSongs.isEmpty()) return emptyList()
        if (seed == null) return allSongs.shuffled().take(limit)

        val seedGenre = seed.mediaMetadata.genre?.toString()?.lowercase()
        val seedArtistId = seed.mediaMetadata.artistId
        val seedAlbumId = seed.mediaMetadata.albumId

        val sameArtistOrGenre = allSongs.filter { item ->
            item.mediaId != seed.mediaId && (
                (seedGenre != null && item.mediaMetadata.genre?.toString()?.lowercase() == seedGenre) ||
                    (seedArtistId != null && item.mediaMetadata.artistId == seedArtistId) ||
                    (seedAlbumId != null && item.mediaMetadata.albumId == seedAlbumId)
                )
        }.shuffled()

        val others = allSongs.filter { item ->
            item.mediaId != seed.mediaId && sameArtistOrGenre.none { it.mediaId == item.mediaId }
        }.shuffled()

        return buildList {
            add(seed)
            addAll(sameArtistOrGenre)
            addAll(others)
        }.take(limit)
    }

    fun buildAutoplayCandidates(
        currentQueue: List<MediaItem>,
        seed: MediaItem?,
        allSongs: List<MediaItem>,
        count: Int = 8
    ): List<MediaItem> {
        if (allSongs.isEmpty()) return emptyList()
        val existingIds = currentQueue.map { it.mediaId }.toSet()
        val unqueued = allSongs.filter { it.mediaId !in existingIds }
        val pool = if (unqueued.isNotEmpty()) unqueued else allSongs
        val seedGenre = seed?.mediaMetadata?.genre?.toString()?.lowercase()
        val prioritized = if (seedGenre != null) {
            pool.sortedByDescending {
                it.mediaMetadata.genre?.toString()?.lowercase() == seedGenre
            }
        } else {
            pool.shuffled()
        }
        return prioritized.take(count).shuffled()
    }

    fun buildMadeForYouMixes(context: Context, allSongs: List<MediaItem>): List<MadeForYouMix> {
        val favKeys = PlaylistAdapter.loadFavoriteKeys(context).toSet()
        val favorites = allSongs.filter { PlaylistAdapter.buildSongKey(it) in favKeys }
        val recent = allSongs.sortedByDescending { it.mediaMetadata.addDate ?: 0L }.take(20)
        val discovery = allSongs.shuffled().take(25)
        val throwback = allSongs.filter { (it.mediaMetadata.releaseYear ?: 9999) < 2018 }
            .ifEmpty { allSongs }
            .shuffled()
            .take(20)

        return listOf(
            MadeForYouMix(
                id = SmartMixes.DJ_ID,
                title = "DJ",
                subtitle = "Your personal DJ · picks songs that sound alike, in real time",
                songs = emptyList(),
                gradientStart = 0xFF1DB954.toInt(),
                gradientEnd = 0xFF0B3D2E.toInt(),
                iconRes = R.drawable.ic_microphone
            ),
            MadeForYouMix(
                id = "favorites_mix",
                title = "Favorites Mix",
                subtitle = if (favorites.isNotEmpty()) "${favorites.size} loved tracks" else "Your top library picks",
                songs = favorites.ifEmpty { allSongs.shuffled().take(15) },
                gradientStart = 0xFFFA233B.toInt(),
                gradientEnd = 0xFFFF6B81.toInt()
            )
        ) + SmartMixes.buildMoodMixes(allSongs) + listOf(
            MadeForYouMix(
                id = "discovery_station",
                title = "Discovery Station",
                subtitle = "Fresh tracks from your library",
                songs = discovery,
                gradientStart = 0xFF007AFF.toInt(),
                gradientEnd = 0xFF5856D6.toInt()
            ),
            MadeForYouMix(
                id = "new_music_mix",
                title = "New Music Mix",
                subtitle = "Recently added to library",
                songs = recent,
                gradientStart = 0xFF34C759.toInt(),
                gradientEnd = 0xFF00C7BE.toInt()
            ),
            MadeForYouMix(
                id = "throwback_mix",
                title = "Replay Mix",
                subtitle = "Rediscover library classics",
                songs = throwback,
                gradientStart = 0xFFFF9500.toInt(),
                gradientEnd = 0xFFFF2D55.toInt()
            )
        )
    }

    fun startSleepTimer(minutes: Int, controllerProvider: () -> MediaController?) {
        cancelSleepTimer()
        val delayMs = minutes * 60_000L
        sleepEndTimeMs = System.currentTimeMillis() + delayMs
        _sleepTimerActiveFlow.value = true
        _sleepAtEndOfTrackFlow.value = false
        val r = Runnable {
            controllerProvider()?.pause()
            cancelSleepTimer()
        }
        sleepRunnable = r
        handler.postDelayed(r, delayMs)
    }

    fun startSleepAtEndOfTrack() {
        cancelSleepTimer()
        _sleepTimerActiveFlow.value = true
        _sleepAtEndOfTrackFlow.value = true
    }

    fun consumeEndOfTrackSleepIfActive(controller: MediaController?) {
        if (_sleepAtEndOfTrackFlow.value) {
            controller?.pause()
            cancelSleepTimer()
        }
    }

    fun cancelSleepTimer() {
        sleepRunnable?.let { handler.removeCallbacks(it) }
        sleepRunnable = null
        sleepEndTimeMs = 0L
        _sleepTimerActiveFlow.value = false
        _sleepAtEndOfTrackFlow.value = false
    }

    fun getSleepTimerRemainingMinutes(): Int {
        if (!_sleepTimerActiveFlow.value || _sleepAtEndOfTrackFlow.value) return 0
        val remMs = (sleepEndTimeMs - System.currentTimeMillis()).coerceAtLeast(0L)
        return ((remMs + 59_999L) / 60_000L).toInt()
    }

    data class MadeForYouMix(
        val id: String,
        val title: String,
        val subtitle: String,
        val songs: List<MediaItem>,
        val gradientStart: Int,
        val gradientEnd: Int,
        val iconRes: Int? = null
    )
}
