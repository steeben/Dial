package com.music.bitchord.data.aimusic

import kotlin.test.Test
import kotlin.test.assertEquals

class SpotifyAiPersonaFileTest {

    @Test
    fun theKeptAnswersSurviveAFileRoundTrip() {
        val kept = mapOf(
            "4PbKVheWA7ToOxOrqqzjol" to SpotifyAiPersona.Entry(SpotifyAiPersona.Level.LIKELY, 1_700_000_000_000L),
            "32PcXsAFr3ArYaHSYr8qGh" to SpotifyAiPersona.Entry(SpotifyAiPersona.Level.NONE, 1_700_000_000_001L),
        )
        val read = SpotifyAiPersona.decode(SpotifyAiPersona.encode(kept))
        assertEquals(2, read.size)
        assertEquals(SpotifyAiPersona.Level.LIKELY, read.getValue("4PbKVheWA7ToOxOrqqzjol").level)
        assertEquals(1_700_000_000_001L, read.getValue("32PcXsAFr3ArYaHSYr8qGh").checkedAt)
    }

    @Test
    fun aDamagedFileReadsAsEmpty() {
        assertEquals(0, SpotifyAiPersona.decode("{not json").size)
        assertEquals(0, SpotifyAiPersona.decode("""{"too-short":[1,2]}""").size)
    }
}
