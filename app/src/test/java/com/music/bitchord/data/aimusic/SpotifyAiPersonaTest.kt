package com.music.bitchord.data.aimusic

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SpotifyAiPersonaTest {

    private fun answer(label: String?, uri: String? = "spotify:artist:4PbKVheWA7ToOxOrqqzjol"): String {
        val aiPersona = if (label == null) "null" else "\"$label\""
        val artistUri = if (uri == null) "null" else "\"$uri\""
        return """{"data":{"artistUnion":{"__typename":"Artist","uri":$artistUri,"id":"4PbKVheWA7ToOxOrqqzjol",
            "onPlatformReputationTrait":{"verification":{"isVerified":false,"aiPersona":$aiPersona}}}}}"""
    }

    private fun parse(text: String) = SpotifyAiPersona.parse(Json.parseToJsonElement(text).jsonObject)

    @Test
    fun readsTheLabelsOfTheArtistPage() {
        assertEquals(SpotifyAiPersona.Level.CONFIRMED, parse(answer("CONFIRMED")))
        assertEquals(SpotifyAiPersona.Level.LIKELY, parse(answer("likely")))
    }

    @Test
    fun anArtistWithoutALabelIsNone() {
        assertEquals(SpotifyAiPersona.Level.NONE, parse(answer(null)))
        assertEquals(SpotifyAiPersona.Level.NONE, parse(answer("SOMETHING_NEW")))
        assertEquals(
            SpotifyAiPersona.Level.NONE,
            parse("""{"data":{"artistUnion":{"uri":"spotify:artist:x"}}}"""),
        )
    }

    @Test
    fun anAnswerWithoutAnArtistKeepsNothing() {
        assertNull(parse("""{"data":{"artistUnion":null}}"""))
        assertNull(parse("""{"data":{}}"""))
        assertNull(parse(answer("CONFIRMED", uri = null).replace("\"id\":\"4PbKVheWA7ToOxOrqqzjol\",", "")))
    }
}
