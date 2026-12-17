package uk.akane.accord.logic.player

import androidx.media3.common.MediaItem
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * On-device "smart" playlist engine (Spotify-style Daily/Mood Mixes + DJ).
 *
 * There is no audio fingerprinting available offline, so "sound similarity" is estimated from
 * the metadata that local files actually carry:
 *  - normalized genre tokens (with per-artist genre inference for untagged tracks)
 *  - a mood vector derived from genre + title keywords (comfort, angst, heartbreak, ...)
 *  - era (release year), track length, artist / album identity
 */
object SmartMixes {

    // ---------------------------------------------------------------- moods

    data class Mood(
        val id: String,
        val title: String,
        val djLabel: String,
        val gradientStart: Int,
        val gradientEnd: Int,
        val genreWeights: Map<String, Float>,
        val titleKeywords: List<String>,
        val minScore: Float = 1f
    ) {
        // Word-boundary patterns so short keywords ("ex", "over", "lie") don't match
        // unrelated words such as "next", "overflow" or "believe".
        private val titleKeywordPatterns: List<Regex> by lazy {
            titleKeywords.map { kw ->
                Regex("(?<![a-z0-9])${Regex.escape(kw)}(?![a-z0-9])")
            }
        }

        fun matchesTitle(lowercaseTitle: String): Boolean =
            titleKeywordPatterns.any { it.containsMatchIn(lowercaseTitle) }
    }

    val MOODS: List<Mood> = listOf(
        Mood(
            id = "comfort", title = "Comfort Mix", djLabel = "something cozy and warm",
            gradientStart = 0xFFFFB86B.toInt(), gradientEnd = 0xFFE07A5F.toInt(),
            genreWeights = mapOf(
                "jazz" to 1.4f, "rnb" to 1.0f, "soul" to 1.2f, "acoustic" to 1.4f, "folk" to 1.3f,
                "singersongwriter" to 1.3f, "indiepop" to 1.0f, "bedroom" to 1.0f, "lofi" to 1.3f,
                "bossanova" to 1.3f, "filmscores" to 1.0f, "soundtrack" to 0.8f, "country" to 0.7f,
                "ballad" to 1.0f, "pop" to 0.35f, "indie" to 0.5f
            ),
            titleKeywords = listOf(
                "home", "warm", "sugar", "cinnamon", "promise", "heart", "hug", "sunday", "coffee",
                "together", "always", "forever", "you raise me up", "delilah", "my love", "safe"
            )
        ),
        Mood(
            id = "angst", title = "Angst Mix", djLabel = "loud, emotional and a little angsty",
            gradientStart = 0xFF3A0CA3.toInt(), gradientEnd = 0xFF111111.toInt(),
            genreWeights = mapOf(
                "emo" to 1.6f, "punk" to 1.4f, "poppunk" to 1.5f, "metal" to 1.4f, "numetal" to 1.5f,
                "grunge" to 1.4f, "hardrock" to 1.1f, "alternativerock" to 1.1f, "posthardcore" to 1.5f,
                "rock" to 0.7f, "alternative" to 0.55f
            ),
            titleKeywords = listOf(
                "not okay", "creep", "hate", "kill", "traitor", "hell", "scream", "black parade",
                "what i've done", "bring me to life", "alone", "numb", "helena", "misery", "angel",
                "i don't love you", "pain", "monster", "bleed", "broken"
            )
        ),
        Mood(
            id = "heartbreak", title = "Heartbreak Mix", djLabel = "songs for a heavy heart",
            gradientStart = 0xFFB5179E.toInt(), gradientEnd = 0xFF480CA8.toInt(),
            genreWeights = mapOf("ballad" to 0.6f, "rnb" to 0.35f, "pop" to 0.2f, "alternative" to 0.2f),
            titleKeywords = listOf(
                "sorry", "goodbye", "someone like you", "traitor", "hurts", "cry", "tears", "miss you",
                "without", "stitches", "all too well", "lie", "nothing", "glimpse of us", "backburner",
                "the winner takes it all", "kalimutan", "past won't leave", "not the only one",
                "never tell", "where's my love", "how to save a life", "september ends", "fake plastic",
                "no surprises", "lose", "lost", "over", "break", "alone", "kill bill"
            ),
            minScore = 0.8f
        ),
        Mood(
            id = "hiphop", title = "Hip-Hop Mix", djLabel = "some hip-hop heat",
            gradientStart = 0xFFF72585.toInt(), gradientEnd = 0xFFFF9E00.toInt(),
            genreWeights = mapOf(
                "hiphop" to 2f, "rap" to 2f, "trap" to 2f, "drill" to 2f, "grime" to 1.8f,
                "rnb" to 0.5f
            ),
            titleKeywords = listOf("freestyle", "cypher", "bars", "remix")
        ),
        Mood(
            id = "feelgood", title = "Feel-Good Mix", djLabel = "a burst of good vibes",
            gradientStart = 0xFFFFD60A.toInt(), gradientEnd = 0xFFFF7B00.toInt(),
            genreWeights = mapOf(
                "dance" to 1.4f, "disco" to 1.5f, "funk" to 1.4f, "edm" to 1.2f, "house" to 1.1f,
                "kpop" to 1.0f, "jpop" to 0.9f, "pop" to 0.45f, "internationalpop" to 0.5f
            ),
            titleKeywords = listOf(
                "don't stop", "young", "happy", "sunshine", "dance", "party", "summer", "club",
                "good", "fun", "pony", "bling", "ratatata", "shake", "crush", "free"
            )
        ),
        Mood(
            id = "chill", title = "Chill Mix", djLabel = "something mellow to slow things down",
            gradientStart = 0xFF4CC9F0.toInt(), gradientEnd = 0xFF4361EE.toInt(),
            genreWeights = mapOf(
                "lofi" to 1.6f, "ambient" to 1.5f, "chill" to 1.6f, "dreampop" to 1.5f, "shoegaze" to 1.3f,
                "rnb" to 0.8f, "jazz" to 0.8f, "indie" to 0.6f, "alternative" to 0.4f, "neosoul" to 1.2f
            ),
            titleKeywords = listOf("slow", "night", "moon", "dream", "space", "ocean", "rain", "saturn", "aura")
        )
    )

    private val MOODS_BY_ID = MOODS.associateBy { it.id }

    // ---------------------------------------------------------------- features

    class Features(
        val item: MediaItem,
        val genres: Set<String>,
        val moods: FloatArray,
        val artistKey: String,
        val albumKey: String,
        val year: Int?,
        val durationMs: Long
    ) {
        val dominantMood: Mood?
            get() {
                var best = -1
                var bestScore = 0.6f
                moods.forEachIndexed { i, s -> if (s > bestScore) { best = i; bestScore = s } }
                return if (best >= 0) MOODS[best] else null
            }
    }

    private fun normalizeGenre(raw: String?): Set<String> {
        if (raw.isNullOrBlank()) return emptySet()
        var s = raw.lowercase(Locale.ROOT)
            .replace("r&b", "rnb").replace("r & b", "rnb").replace("rhythm and blues", "rnb")
            .replace("hip-hop", "hiphop").replace("hip hop", "hiphop")
            .replace("singer-songwriter", "singersongwriter").replace("singer/songwriter", "singersongwriter")
            .replace("lo-fi", "lofi").replace("k-pop", "kpop").replace("j-pop", "jpop")
            .replace("поп", "pop").replace("рок", "rock")
        val tokens = mutableSetOf<String>()
        s.split(',', '/', '&', ';', '|', '+').map { it.trim() }.filter { it.isNotEmpty() }.forEach { part ->
            val compact = part.replace(" ", "").replace("-", "")
            tokens += compact
            // Also add individual words so "alternative rock" also counts as "rock"/"alternative"
            part.split(' ', '-').map { it.trim() }.filter { it.length > 2 }.forEach { tokens += it }
        }
        if ("rap" in tokens) tokens += "hiphop"
        if ("hiphop" in tokens) tokens += "rap"
        return tokens
    }

    private fun artistKeyOf(item: MediaItem): String {
        val raw = (item.mediaMetadata.artist ?: item.mediaMetadata.albumArtist)?.toString().orEmpty()
        return raw.lowercase(Locale.ROOT)
            .split(" feat", " ft.", ",", "&", "/", ";", " x ")
            .firstOrNull()?.trim().orEmpty()
            .ifEmpty { "unknown" }
    }

    private fun isMusic(item: MediaItem): Boolean {
        // Missing duration is treated as music (unknown), but an explicit 0 or very short
        // duration is a voice note / jingle and is skipped.
        val d = item.mediaMetadata.durationMs ?: return true
        return d >= 45_000L
    }

    @Volatile
    private var cachedSongs: List<MediaItem>? = null

    @Volatile
    private var cachedFeatures: List<Features>? = null

    /**
     * Feature extraction is relatively expensive (normalization, per-artist aggregation), so cache
     * it for the current library list. Called from main and background threads.
     */
    @Synchronized
    fun featuresFor(allSongs: List<MediaItem>): List<Features> {
        val songs = cachedSongs
        val features = cachedFeatures
        if (songs != null && features != null && (songs === allSongs || songs == allSongs)) {
            return features
        }
        val computed = extractFeatures(allSongs)
        cachedSongs = allSongs
        cachedFeatures = computed
        return computed
    }

    fun extractFeatures(allSongs: List<MediaItem>): List<Features> {
        val songs = allSongs.filter { isMusic(it) }
        // Infer genres for untagged tracks from the artist's other tracks.
        val artistGenreCounts = HashMap<String, HashMap<String, Int>>()
        val tagged = songs.associateWith { normalizeGenre(it.mediaMetadata.genre?.toString()) }
        tagged.forEach { (item, g) ->
            if (g.isEmpty()) return@forEach
            val m = artistGenreCounts.getOrPut(artistKeyOf(item)) { HashMap() }
            g.forEach { m[it] = (m[it] ?: 0) + 1 }
        }
        return songs.map { item ->
            val artist = artistKeyOf(item)
            val genres = tagged[item].orEmpty().ifEmpty {
                artistGenreCounts[artist]?.entries
                    ?.sortedByDescending { it.value }?.take(3)?.map { it.key }?.toSet()
                    .orEmpty()
            }
            val title = item.mediaMetadata.title?.toString()?.lowercase(Locale.ROOT).orEmpty()
            val moods = FloatArray(MOODS.size) { i ->
                val mood = MOODS[i]
                var score = 0f
                genres.forEach { g -> score += mood.genreWeights[g] ?: 0f }
                if (mood.matchesTitle(title)) score += 0.9f
                score
            }
            Features(
                item = item,
                genres = genres,
                moods = moods,
                artistKey = artist,
                albumKey = item.mediaMetadata.albumTitle?.toString()?.lowercase(Locale.ROOT).orEmpty(),
                year = (item.mediaMetadata.releaseYear ?: item.mediaMetadata.recordingYear)?.takeIf { it > 1900 },
                durationMs = item.mediaMetadata.durationMs ?: 0L
            )
        }
    }

    // ---------------------------------------------------------------- similarity

    private fun jaccard(a: Set<String>, b: Set<String>): Float {
        if (a.isEmpty() || b.isEmpty()) return 0f
        val inter = a.count { it in b }
        return inter.toFloat() / (a.size + b.size - inter)
    }

    private fun cosine(a: FloatArray, b: FloatArray): Float {
        var dot = 0f; var na = 0f; var nb = 0f
        for (i in a.indices) { dot += a[i] * b[i]; na += a[i] * a[i]; nb += b[i] * b[i] }
        if (na == 0f || nb == 0f) return 0f
        return dot / (sqrt(na) * sqrt(nb))
    }

    fun similarity(a: Features, b: Features): Float {
        val genre = jaccard(a.genres, b.genres)
        val mood = cosine(a.moods, b.moods)
        val era = if (a.year != null && b.year != null) {
            1f - min(abs(a.year - b.year), 20) / 20f
        } else 0.5f
        val length = if (a.durationMs > 0 && b.durationMs > 0) {
            1f - min(abs(a.durationMs - b.durationMs), 180_000L) / 180_000f
        } else 0.5f
        val artist = if (a.artistKey == b.artistKey) 1f else 0f
        val album = if (a.albumKey.isNotEmpty() && a.albumKey == b.albumKey) 1f else 0f
        return 0.34f * genre + 0.30f * mood + 0.12f * era + 0.06f * length + 0.12f * artist + 0.06f * album
    }

    // ---------------------------------------------------------------- mixes

    private fun dailyRandom(salt: String): Random {
        val c = Calendar.getInstance()
        return Random(c.get(Calendar.YEAR) * 1000 + c.get(Calendar.DAY_OF_YEAR) + salt.hashCode())
    }

    private fun artistSummary(items: List<MediaItem>): String {
        val names = items.mapNotNull { it.mediaMetadata.artist?.toString()?.trim() }
            .filter { it.isNotEmpty() && it != "<unknown>" }
            .groupingBy { it }.eachCount()
            .entries.sortedByDescending { it.value }
            .map { it.key }.distinct().take(3)
        return when {
            names.isEmpty() -> "Made for you"
            names.size < 3 -> names.joinToString(", ")
            else -> "${names[0]}, ${names[1]}, ${names[2]} and more"
        }
    }

    fun moodCandidates(features: List<Features>, mood: Mood): List<Features> {
        val idx = MOODS.indexOf(mood)
        return features.filter { it.moods[idx] >= mood.minScore }
            .sortedByDescending { it.moods[idx] }
    }

    /** Variety-aware pick: no more than [maxPerArtist] songs by the same artist. */
    private fun diversify(ranked: List<Features>, limit: Int, maxPerArtist: Int = 3): List<Features> {
        val perArtist = HashMap<String, Int>()
        val out = ArrayList<Features>()
        for (f in ranked) {
            val n = perArtist[f.artistKey] ?: 0
            if (n >= maxPerArtist) continue
            perArtist[f.artistKey] = n + 1
            out += f
            if (out.size >= limit) break
        }
        return out
    }

    /** Spaces songs so the same artist doesn't play back-to-back. */
    private fun spreadArtists(list: List<Features>): List<Features> {
        val pool = list.toMutableList()
        val out = ArrayList<Features>(list.size)
        while (pool.isNotEmpty()) {
            val lastArtist = out.lastOrNull()?.artistKey
            val i = pool.indexOfFirst { it.artistKey != lastArtist }.takeIf { it >= 0 } ?: 0
            out += pool.removeAt(i)
        }
        return out
    }

    fun buildMoodMixes(allSongs: List<MediaItem>, limit: Int = 30): List<AppleMusicFeatures.MadeForYouMix> {
        val features = featuresFor(allSongs)
        if (features.isEmpty()) return emptyList()
        val mixes = ArrayList<AppleMusicFeatures.MadeForYouMix>()

        MOODS.forEach { mood ->
            val ranked = moodCandidates(features, mood)
            if (ranked.size < 6) return@forEach
            // Keep the strongest matches but rotate the order daily so the mix feels fresh.
            val rnd = dailyRandom(mood.id)
            val core = diversify(ranked, (limit * 1.5).toInt()).shuffled(rnd).take(limit)
            val songs = spreadArtists(core).map { it.item }
            mixes += AppleMusicFeatures.MadeForYouMix(
                id = "$MOOD_PREFIX${mood.id}",
                title = mood.title,
                subtitle = artistSummary(songs),
                songs = songs,
                gradientStart = mood.gradientStart,
                gradientEnd = mood.gradientEnd
            )
        }

        // Daily-Mix-style genre mixes for the most common genres in the library.
        val genreCounts = HashMap<String, Int>()
        features.forEach { f -> f.genres.filter { it in GENRE_DISPLAY }.forEach { genreCounts[it] = (genreCounts[it] ?: 0) + 1 } }
        val covered = setOf("hiphop", "rap")
        genreCounts.entries
            .filter { it.value >= 8 && it.key !in covered }
            .sortedByDescending { it.value }
            .take(4)
            .forEachIndexed { i, (genre, _) ->
                val rnd = dailyRandom("genre_$genre")
                val ranked = features.filter { genre in it.genres }.shuffled(rnd)
                val songs = spreadArtists(diversify(ranked, limit)).map { it.item }
                val palette = GENRE_PALETTE[i % GENRE_PALETTE.size]
                mixes += AppleMusicFeatures.MadeForYouMix(
                    id = "$GENRE_PREFIX$genre",
                    title = "${GENRE_DISPLAY[genre]} Mix",
                    subtitle = artistSummary(songs),
                    songs = songs,
                    gradientStart = palette.first,
                    gradientEnd = palette.second
                )
            }
        return mixes
    }

    // ---------------------------------------------------------------- DJ

    data class DjPlan(val queue: List<MediaItem>, val announcements: Map<String, String>)

    /**
     * Builds a DJ set by chaining nearest-neighbour tracks from [seed]. Every [segmentLength]
     * tracks the DJ "pivots" to a related-but-different vibe so the session doesn't get stale,
     * and records a short announcement for the first track of each segment.
     */
    fun buildDjPlan(
        seed: MediaItem?,
        allSongs: List<MediaItem>,
        length: Int = 15,
        exclude: Set<String> = emptySet(),
        recentArtists: List<String> = emptyList(),
        segmentLength: Int = 5,
        random: Random = Random(System.nanoTime())
    ): DjPlan {
        val features = featuresFor(allSongs)
        if (features.isEmpty()) return DjPlan(emptyList(), emptyMap())
        val byId = features.associateBy { it.item.mediaId }
        val used = exclude.toMutableSet()
        val artists = recentArtists.toMutableList()
        val queue = ArrayList<MediaItem>()
        val notes = LinkedHashMap<String, String>()

        var current: Features = seed?.let { byId[it.mediaId] }
            ?: features.filter { it.item.mediaId !in used }.randomOrNull(random)
            ?: return DjPlan(emptyList(), emptyMap())

        if (seed == null || current.item.mediaId !in used) {
            queue += current.item
            used += current.item.mediaId
            artists += current.artistKey
            notes[current.item.mediaId] = intro(current)
        }

        while (queue.size < length) {
            val candidates = features.filter { it.item.mediaId !in used }
            if (candidates.isEmpty()) break
            val pivot = queue.isNotEmpty() && queue.size % segmentLength == 0
            val recent = artists.takeLast(3)
            val scored = candidates.map { c ->
                var s = similarity(current, c) + random.nextFloat() * 0.12f
                if (c.artistKey == current.artistKey) s -= 0.6f
                else if (c.artistKey in recent) s -= 0.3f
                c to s
            }.sortedByDescending { it.second }

            val next = if (pivot) {
                // Related but fresh: pick from the 15%..45% band with a different dominant mood.
                val from = (scored.size * 0.15f).toInt()
                val to = (scored.size * 0.45f).toInt().coerceAtLeast(from + 1).coerceAtMost(scored.size)
                val band = scored.subList(from, to).map { it.first }
                band.firstOrNull { it.dominantMood != null && it.dominantMood != current.dominantMood }
                    ?: band.randomOrNull(random) ?: scored.first().first
            } else {
                scored.first().first
            }

            if (pivot) notes[next.item.mediaId] = segmentNote(next)
            queue += next.item
            used += next.item.mediaId
            artists += next.artistKey
            current = next
        }
        return DjPlan(queue, notes)
    }

    private fun describe(f: Features): String {
        val title = f.item.mediaMetadata.title?.toString().orEmpty()
        val artist = f.item.mediaMetadata.artist?.toString().orEmpty()
        return if (artist.isNotBlank()) "\"$title\" by $artist" else "\"$title\""
    }

    private fun intro(f: Features): String {
        val vibe = f.dominantMood?.djLabel ?: "a few tracks I think you'll love"
        return "DJ · Hey! Let's start with $vibe — ${describe(f)}"
    }

    private fun segmentNote(f: Features): String {
        val vibe = f.dominantMood?.djLabel ?: "something a little different"
        return "DJ · Switching it up with $vibe — ${describe(f)}"
    }

    fun moodById(id: String): Mood? = MOODS_BY_ID[id]

    // ---------------------------------------------------------------- live session

    enum class SessionType { MOOD, GENRE, DJ }

    class Session(val type: SessionType, val key: String) {
        val queuedIds = java.util.Collections.synchronizedSet(LinkedHashSet<String>())
        val announcements = java.util.concurrent.ConcurrentHashMap<String, String>()
    }

    @Volatile
    var session: Session? = null

    /** Produces more tracks to keep an active mix / DJ session going forever. */
    fun extendSession(
        session: Session,
        currentQueue: List<MediaItem>,
        allSongs: List<MediaItem>,
        count: Int = 6
    ): List<MediaItem> {
        val queuedIds = currentQueue.map { it.mediaId }.toSet()
        return when (session.type) {
            SessionType.DJ -> {
                val last = currentQueue.lastOrNull()
                val recentArtists = currentQueue.takeLast(4).map { artistKeyOf(it) }
                val plan = buildDjPlan(
                    seed = last,
                    allSongs = allSongs,
                    length = count,
                    exclude = queuedIds,
                    recentArtists = recentArtists,
                    segmentLength = 5
                )
                session.announcements.putAll(plan.announcements)
                plan.queue
            }
            SessionType.MOOD, SessionType.GENRE -> {
                val features = featuresFor(allSongs)
                val pool = if (session.type == SessionType.MOOD) {
                    moodById(session.key)?.let { moodCandidates(features, it) }.orEmpty()
                } else {
                    features.filter { session.key in it.genres }
                }
                val fresh = pool.filter { it.item.mediaId !in queuedIds }
                // Once a mix is exhausted, "add music itself" by pulling the closest-sounding
                // tracks from the rest of the library.
                val picks = if (fresh.size >= count) {
                    fresh.shuffled().take(count)
                } else {
                    val anchor = pool.ifEmpty { features }
                    val outside = features.filter { it.item.mediaId !in queuedIds && it !in fresh }
                        .sortedByDescending { c -> anchor.take(10).maxOfOrNull { similarity(it, c) } ?: 0f }
                    fresh + outside.take(count - fresh.size)
                }
                spreadArtists(picks).map { it.item }
            }
        }
    }

    const val MOOD_PREFIX = "mood_"
    const val GENRE_PREFIX = "genre_"
    const val DJ_ID = "dj"

    private val GENRE_DISPLAY = mapOf(
        "pop" to "Pop", "rock" to "Rock", "alternative" to "Alternative", "indie" to "Indie",
        "rnb" to "R&B", "jazz" to "Jazz", "metal" to "Metal", "country" to "Country",
        "electronic" to "Electronic", "dance" to "Dance", "classical" to "Classical",
        "folk" to "Folk", "soul" to "Soul", "opm" to "OPM", "kpop" to "K-Pop", "jpop" to "J-Pop",
        "hiphop" to "Hip-Hop"
    )

    private val GENRE_PALETTE = listOf(
        0xFF06D6A0.toInt() to 0xFF118AB2.toInt(),
        0xFFEF476F.toInt() to 0xFF7209B7.toInt(),
        0xFF8338EC.toInt() to 0xFF3A86FF.toInt(),
        0xFFFB5607.toInt() to 0xFFFF006E.toInt()
    )
}
