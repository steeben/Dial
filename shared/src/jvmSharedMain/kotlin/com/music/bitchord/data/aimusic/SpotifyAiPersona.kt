package com.music.bitchord.data.aimusic

import com.music.bitchord.data.DebugLog as Log
import com.music.bitchord.data.spotify.SpotifyLibrary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import java.io.File

/**
 * Spotify's own AI label, the "AI Persona" badge, asked artist by artist.
 *
 * Spotify labels an artist whose public identity is an AI-generated person: "AI
 * Persona" when the artist said so, "Likely AI Persona" when Spotify decided.
 * The official Web API does not give this. The web player's artist page query
 * (`queryArtistOverview`) does, as `onPlatformReputationTrait.verification.aiPersona`,
 * `"CONFIRMED"` or `"LIKELY"`, and null for an artist with no label. That is the
 * query [SpotifyLibrary.artistPersona] sends, with the listener's own Spotify sign-in.
 *
 * One query per artist, so each answer is kept: a label for 30 days, "no label"
 * for 7 (the label is still rolling out). [scout] asks only about artists not
 * kept yet, a few at a time, and waits a short while for the answers; an artist
 * it could not ask about is asked again later. Used only while "Hide AI music"
 * is on, like the community lists.
 */
object SpotifyAiPersona {

    private const val TAG = "AiPersona"

    /** What Spotify says about an artist. */
    enum class Level { NONE, LIKELY, CONFIRMED }

    private const val FILE = "spotify-personas.json"
    private const val LABEL_TTL_MS = 30L * 24 * 60 * 60 * 1000
    private const val NONE_TTL_MS = 7L * 24 * 60 * 60 * 1000
    private const val RETRY_AFTER_MS = 10L * 60 * 1000
    private const val MAX_NONE_KEPT = 4_000

    /** Most artists asked about in one [scout], and how many questions run at once. */
    const val MAX_PER_SCOUT = 16
    private const val PARALLEL = 4

    /** How long [scout] waits for its answers. What is not back by then is kept for the next time. */
    const val SCOUT_TIMEOUT_MS = 2_500L

    private val SPOTIFY_ID = Regex("^[0-9A-Za-z]{22}$")
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    internal class Entry(val level: Level, val checkedAt: Long)

    private val lock = Any()
    private val entries = HashMap<String, Entry>()
    private val failedAt = HashMap<String, Long>()
    private var file: File? = null

    /**
     * The level in a `queryArtistOverview` answer: [Level.NONE] for an artist
     * without a label, null when the answer holds no artist (so nothing is kept).
     */
    fun parse(root: JsonObject): Level? {
        val artist = (root["data"] as? JsonObject)?.get("artistUnion") as? JsonObject ?: return null
        if (artist.text("uri") == null && artist.text("id") == null) return null
        val label = ((artist["onPlatformReputationTrait"] as? JsonObject)?.get("verification") as? JsonObject)
            ?.text("aiPersona")
        return when (label?.trim()?.uppercase()) {
            "CONFIRMED" -> Level.CONFIRMED
            "LIKELY" -> Level.LIKELY
            else -> Level.NONE
        }
    }

    /** Reads the kept answers from [filesDir] and puts the labelled artists in use. */
    fun load(filesDir: File) {
        val target = File(File(filesDir, "ai-music").apply { mkdirs() }, FILE)
        synchronized(lock) {
            file = target
            entries.clear()
            runCatching { target.takeIf { it.isFile }?.readText() }.getOrNull()?.let { entries.putAll(decode(it)) }
        }
        publish()
    }

    /** Takes the labels out of use; the kept answers stay for the next time it is switched on. */
    fun clear() {
        AiMusicFilter.setPersonas(emptySet())
    }

    /**
     * Asks Spotify about the [artistIds] it has no fresh answer for, at most
     * [MAX_PER_SCOUT] of them, and waits up to [SCOUT_TIMEOUT_MS]. Does nothing
     * with "Hide AI music" off or before [load]. Never throws.
     */
    suspend fun scout(artistIds: Collection<String>) {
        if (!AiMusicFilter.enabled) return
        val now = System.currentTimeMillis()
        val todo = synchronized(lock) {
            if (file == null) return
            artistIds.asSequence()
                .map { it.removePrefix("spotify:artist:") }
                .filter { SPOTIFY_ID.matches(it) }
                .distinct()
                .filter { id -> !fresh(entries[id], now) && now - (failedAt[id] ?: 0L) > RETRY_AFTER_MS }
                .take(MAX_PER_SCOUT)
                .toList()
        }
        if (todo.isEmpty()) return
        val gate = Semaphore(PARALLEL)
        try {
            withTimeoutOrNull(SCOUT_TIMEOUT_MS) {
                coroutineScope {
                    todo.map { id ->
                        async {
                            gate.withPermit {
                                val level = try {
                                    SpotifyLibrary.artistPersona(id)
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (error: Exception) {
                                    Log.w(TAG, "artist $id: ${error.message}")
                                    null
                                }
                                synchronized(lock) {
                                    if (level == null) failedAt[id] = System.currentTimeMillis()
                                    else entries[id] = Entry(level, System.currentTimeMillis())
                                }
                            }
                        }
                    }.forEach { it.await() }
                }
            }
        } finally {
            // Whatever came back in time is kept, also when the wait ran out.
            save()
            publish()
        }
    }

    private fun fresh(entry: Entry?, now: Long): Boolean =
        entry != null && now - entry.checkedAt < if (entry.level == Level.NONE) NONE_TTL_MS else LABEL_TTL_MS

    private fun publish() {
        val labelled = synchronized(lock) {
            entries.filterValues { it.level != Level.NONE }.keys.toSet()
        }
        AiMusicFilter.setPersonas(labelled)
        if (labelled.isNotEmpty()) Log.d(TAG, "${labelled.size} Spotify artists with an AI Persona label")
    }

    private fun save() {
        val (target, text) = synchronized(lock) {
            val target = file ?: return
            // Keep every label, and only the newest "no label" answers.
            val none = entries.filterValues { it.level == Level.NONE }.entries
                .sortedByDescending { it.value.checkedAt }.take(MAX_NONE_KEPT).map { it.key }.toSet()
            entries.keys.retainAll { entries.getValue(it).level != Level.NONE || it in none }
            target to encode(entries)
        }
        runCatching {
            val temp = File(target.parentFile, "${target.name}.tmp")
            temp.writeText(text)
            if (!temp.renameTo(target)) {
                target.delete()
                temp.renameTo(target)
            }
        }
    }

    /** `{"<artist id>":[level, checkedAt]}`, level 0 none, 1 likely, 2 confirmed. */
    internal fun encode(map: Map<String, Entry>): String = buildString {
        append('{')
        var first = true
        for ((id, entry) in map) {
            if (!first) append(',')
            first = false
            append('"').append(id).append("\":[").append(entry.level.ordinal).append(',').append(entry.checkedAt).append(']')
        }
        append('}')
    }

    internal fun decode(text: String): Map<String, Entry> = runCatching {
        val root = json.parseToJsonElement(text) as JsonObject
        buildMap {
            for ((id, value) in root) {
                if (!SPOTIFY_ID.matches(id)) continue
                val pair = value as? JsonArray ?: continue
                val level = (pair.getOrNull(0) as? JsonPrimitive)?.intOrNull?.let { Level.entries.getOrNull(it) } ?: continue
                val at = (pair.getOrNull(1) as? JsonPrimitive)?.longOrNull ?: continue
                put(id, Entry(level, at))
            }
        }
    }.getOrDefault(emptyMap())

    private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull
}
