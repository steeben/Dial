package com.music.bitchord.data.aimusic

import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.Song
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * "Hide AI music": takes songs and artists of known AI music acts out of what
 * YouTube Music and Spotify suggest — search, Home shelves, the dials, mixes,
 * radio and autoplay. What the listener saved themselves (their library, their
 * own playlists, their history) is not filtered here, and neither are device files.
 *
 * Neither service marks AI songs in the data Dial reads (checked on
 * 2026-11-23: YouTube Music's player label is in none of its JSON answers, and
 * Spotify's song-credit disclosure is not in the track data), so the test is
 * the artist: a row is AI music when one of its credited artists is on a
 * community list of AI acts ([AiMusicLists]). It goes by channel and artist
 * id, never by name, as two acts can share a name. An act that no list has yet
 * gets through, which is why the setting says the filter is not 100% effective.
 */
object AiMusicFilter {

    /** The switch in Settings. The lists are only read while it is on. */
    @Volatile
    var enabled: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            announce()
        }

    private val _changes = MutableStateFlow(0)
    private val _flags = MutableStateFlow(0)

    /**
     * Goes up each time what the filter takes out can have changed: switched on
     * or off, new lists put in use, or an artist marked by hand. Pages already
     * read are read again on it.
     */
    val changes: StateFlow<Int> = _changes.asStateFlow()

    /**
     * Goes up each time which artists carry the AI badge can have changed: on
     * every change of [changes], and when Spotify's AI Persona list grows. Rows
     * that draw the badge read it so that they draw it again.
     */
    val flags: StateFlow<Int> = _flags.asStateFlow()

    @Volatile
    private var youtubeChannels: Set<String> = emptySet()

    @Volatile
    private var spotifyArtists: Set<String> = emptySet()

    /** The YouTube Music channels the listener marked as AI by hand (artist page, ⋯). */
    @Volatile
    private var markedChannels: Set<String> = emptySet()

    /** Spotify artists that Spotify itself labels "AI Persona" or "Likely AI Persona". */
    @Volatile
    private var personaArtists: Set<String> = emptySet()

    /** Puts the lists in use: YouTube Music channel ids (`UC…`) and Spotify artist ids. */
    fun setLists(youtube: Set<String>, spotify: Set<String>) {
        if (youtube == youtubeChannels && spotify == spotifyArtists) return
        youtubeChannels = youtube
        spotifyArtists = spotify
        announce()
    }

    /** Puts the listener's own marks in use: YouTube Music channel ids. Read at launch and after each change. */
    fun setMarkedChannels(channels: Set<String>) {
        if (channels == markedChannels) return
        markedChannels = channels
        // With the switch off a mark takes nothing out, so no page has to be read again.
        if (enabled) announce() else _flags.update { it + 1 }
    }

    /** The channels marked as AI by hand. */
    val marked: Set<String> get() = markedChannels

    /**
     * Puts the Spotify artists with an AI Persona label in use. A new label
     * never takes anything out of a page already read (Spotify answers are
     * checked for it before they are filtered), so only the badges are told.
     */
    fun setPersonas(artists: Set<String>) {
        if (artists == personaArtists) return
        personaArtists = artists
        _flags.update { it + 1 }
    }

    /** Spotify artists that carry an AI Persona label, as far as they have been looked up. */
    val personas: Set<String> get() = personaArtists

    private fun announce() {
        _changes.update { it + 1 }
        _flags.update { it + 1 }
    }

    /** How many YouTube Music channels and Spotify artists the lists in use hold. */
    val listSizes: Pair<Int, Int> get() = youtubeChannels.size to spotifyArtists.size

    /** On, and with a list, a mark or an AI Persona to test against. */
    val active: Boolean
        get() = enabled && (
            youtubeChannels.isNotEmpty() || spotifyArtists.isNotEmpty() ||
                markedChannels.isNotEmpty() || personaArtists.isNotEmpty()
            )

    /**
     * Whether [channelId] carries the AI badge: marked by hand (always), or on
     * a list while "Hide AI music" is on. Not tied to the switch for a mark,
     * because the listener put it there.
     */
    fun isFlaggedChannel(channelId: String?): Boolean =
        channelId != null && (channelId in markedChannels || (enabled && channelId in youtubeChannels))

    /** Whether the Spotify artist [artistId] (bare, or a uri) carries the badge: listed or AI Persona, with the switch on. */
    fun isFlaggedSpotifyArtist(artistId: String?): Boolean {
        if (!enabled || artistId == null) return false
        val id = artistId.removePrefix(SPOTIFY_ARTIST_URI)
        return id in spotifyArtists || id in personaArtists
    }

    /** Whether any credited artist of [song] carries the badge. A device file never does. */
    fun isFlagged(song: Song): Boolean {
        if (song.localUri != null) return false
        return isFlaggedChannel(song.artistId) || song.artists.any { isFlaggedChannel(it.browseId) }
    }

    /** Whether this card is a flagged act's page, or a song or release credited to one. */
    fun isFlagged(item: ShelfItem): Boolean =
        isFlaggedChannel(item.browseId) || item.artistIds.any(::isFlaggedChannel) ||
            isFlaggedSpotifyArtist(item.browseId?.takeIf { it.startsWith(SPOTIFY_ARTIST_URI) })

    /** Whether [channelId] is the YouTube Music channel of an AI act to take out: flagged, with the switch on. */
    fun isAiChannel(channelId: String?): Boolean = enabled && isFlaggedChannel(channelId)

    /** Whether [artistId] (bare, or a `spotify:artist:` uri) is an AI act on Spotify to take out. */
    fun isAiSpotifyArtist(artistId: String?): Boolean = isFlaggedSpotifyArtist(artistId)

    /** Whether any of [artistIds] is a listed AI act on Spotify. */
    fun anyAiSpotifyArtist(artistIds: List<String>): Boolean =
        active && artistIds.any(::isAiSpotifyArtist)

    /** Whether one of this song's credited artists is a listed AI act. A device file never is. */
    fun isAi(song: Song): Boolean {
        if (!active || song.localUri != null) return false
        return isAiChannel(song.artistId) || song.artists.any { isAiChannel(it.browseId) }
    }

    /** Whether this card is a listed AI act's page, or a song or release credited to one. */
    fun isAi(item: ShelfItem): Boolean {
        if (!active) return false
        return isAiChannel(item.browseId) || item.artistIds.any(::isAiChannel)
    }

    /**
     * [songs] without AI music. [keepVideoId] is the song the listener chose to
     * play: a mix or radio built from it keeps it, so that a tap always plays
     * what was tapped.
     */
    fun songs(songs: List<Song>, keepVideoId: String? = null): List<Song> {
        if (!active) return songs
        return songs.filter { it.videoId == keepVideoId || !isAi(it) }
    }

    /**
     * [shelves] without AI cards. A shelf that had only AI cards goes; a shelf
     * that came with no cards stays as it was.
     */
    fun shelves(shelves: List<HomeShelf>): List<HomeShelf> {
        if (!active) return shelves
        return shelves.mapNotNull { shelf ->
            if (shelf.items.isEmpty()) return@mapNotNull shelf
            val kept = shelf.items.filterNot(::isAi)
            when {
                kept.isEmpty() -> null
                kept.size == shelf.items.size -> shelf
                else -> shelf.copy(items = kept)
            }
        }
    }

    /** [items] without AI cards. */
    fun items(items: List<ShelfItem>): List<ShelfItem> = if (active) items.filterNot(::isAi) else items

    /** Search rows without AI songs and AI artists. */
    fun searchRows(rows: List<SearchResult>): List<SearchResult> {
        if (!active) return rows
        return rows.filterNot { row ->
            when (row) {
                is SearchResult.TopTrack -> isAi(row.song)
                is SearchResult.Track -> isAi(row.song)
                is SearchResult.Browse -> isAiChannel(row.item.browseId)
            }
        }
    }

    private const val SPOTIFY_ARTIST_URI = "spotify:artist:"
}
