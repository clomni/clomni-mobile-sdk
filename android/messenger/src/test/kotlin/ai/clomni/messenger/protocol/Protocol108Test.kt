package ai.clomni.messenger.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * SDK 1.0.8 (contracts A, C, L, N): the config's composer.voice, composer.location and season, a GIF's thumbnail, and the
 * location message and the one that asks for it (fixtures 118, 119, 123 to 129, 137, 145).
 */
class Protocol108Test {
    private val protocol = RecordingProtocol()

    /** Fixture 43 (the minimal config) with its composer section replaced. */
    private fun config(composer: String): MessengerConfig =
        protocol.json.parseConfig(ProtocolFiles.read("fixtures/43-config-minimal.json").replace("\"composer\": {}", "\"composer\": $composer"))!!

    @Test
    fun composerVoice() {
        assertFalse(config("""{"attachments":true,"emoji":true,"voice":false}""").composer.voice)
        assertTrue(config("""{"attachments":true,"emoji":true,"voice":true}""").composer.voice)
        assertTrue("absent, as from a server before 1.0.8: on", config("{}").composer.voice)
        assertTrue("not a boolean: on", config("""{"voice":"no"}""").composer.voice)
        assertEquals(MessengerConfig.Composer(attachments = false, emoji = true, voice = false), config("""{"attachments":false,"voice":false}""").composer)
    }

    @Test
    fun fixture118TurnsTheMicrophoneOff() {
        val config = protocol.json.parseConfig(ProtocolFiles.read("fixtures/118-config-voice-off.json"))!!
        assertEquals(MessengerConfig.Composer(attachments = true, emoji = true, voice = false), config.composer)
        assertEquals(emptyList<String>(), protocol.warnings)
    }

    /** "voice": "off" is not a boolean: the config stays, and voice stays on, as when it is absent. */
    @Test
    fun fixture119VoiceThatIsNotABooleanLeavesItOn() {
        val config = protocol.json.parseConfig(ProtocolFiles.read("fixtures/119-invalid-config-voice-not-boolean.json"))!!
        assertTrue(config.composer.voice)
        assertTrue(config.composer.attachments)
    }

    /** The other way round from the voice: the location is off until the panel turns it on. */
    @Test
    fun composerLocation() {
        assertTrue(config("""{"location":true}""").composer.location)
        assertFalse(config("""{"location":false}""").composer.location)
        assertFalse("absent, as from a server before 1.0.8: off", config("{}").composer.location)
        assertFalse("not a boolean: off", config("""{"location":"yes"}""").composer.location)
    }

    @Test
    fun fixture124TurnsTheLocationOnAndFixture137TheNewYear() {
        val config = protocol.json.parseConfig(ProtocolFiles.read("fixtures/124-config-location.json"))!!
        assertEquals(MessengerConfig.Composer(attachments = true, emoji = true, voice = true, location = true), config.composer)
        assertFalse(config.newYear)
        assertTrue(protocol.json.parseConfig(ProtocolFiles.read("fixtures/137-config-new-year.json"))!!.newYear)
        assertEquals(emptyList<String>(), protocol.warnings)
    }

    @Test
    fun anotherSeasonOrNoneIsAnOrdinaryHome() {
        val minimal = ProtocolFiles.read("fixtures/43-config-minimal.json")
        fun season(value: String) = protocol.json.parseConfig(minimal.replace("\"composer\": {}", "\"composer\": {}, \"season\": $value"))!!.newYear
        assertFalse(protocol.json.parseConfig(minimal)!!.newYear)
        assertTrue(season("\"new_year\""))
        assertFalse(season("\"spring\""))
        assertFalse(season("null"))
        assertFalse(season("true"))
    }

    @Test
    fun aLocationIsReadFromEitherSide() {
        fun content(name: String) = protocol.json.parseMessage(ProtocolFiles.read("fixtures/$name"))!!.content
        val maps = "https://app.clomni.ai/v1/maps/"
        assertEquals(
            MessageContent.Location(40.37215, 49.8432, 12, null, maps + "eyJfcmFpbHMiOnsiZGF0YSI6ODEsInB1ciI6Im1hcCJ9fQ--0f3c9d"),
            content("126-location-user.json"),
        )
        assertEquals(
            MessageContent.Location(40.3777, 49.892, null, "Mərkəz ofis", maps + "eyJfcmFpbHMiOnsiZGF0YSI6ODIsInB1ciI6Im1hcCJ9fQ--7ab41e"),
            content("127-location-operator.json"),
        )
        assertEquals("location", protocol.json.parseMessage(ProtocolFiles.read("fixtures/127-location-operator.json"))!!.replyTo?.kind)
        assertEquals(emptyList<String>(), protocol.warnings)
    }

    @Test
    fun aPlaceThatIsNotOneKeepsItsFallbackText() {
        val fixture = ProtocolFiles.read("fixtures/126-location-user.json")
        fun content(from: String, to: String) = protocol.json.parseMessage(fixture.replace(from, to))!!.content
        val broken = listOf(
            "\"lat\": 40.37215" to "\"lat\": 90.5",
            "\"lng\": 49.8432" to "\"lng\": -180.01",
            "\"lat\": 40.37215" to "\"lat\": \"40\"",
            "\"lng\": 49.8432," to "",
        )
        for ((from, to) in broken) {
            assertTrue("$from -> $to", content(from, to) is MessageContent.Unknown)
        }
        assertEquals("the edges of the Earth are on it", -90.0, (content("\"lat\": 40.37215", "\"lat\": -90") as MessageContent.Location).lat, 0.0)
        assertEquals("an accuracy that makes no sense is none", null, (content("\"accuracy_m\": 12", "\"accuracy_m\": -3") as MessageContent.Location).accuracyM)
        assertEquals("an empty name is none", null, (content("\"label\": null", "\"label\": \" \"") as MessageContent.Location).label)
    }

    /** Contract R: the question is a text to whoever does not know the type, and to the store it is itself. */
    @Test
    fun aLocationRequestIsRead() {
        val asks = protocol.json.parseMessage(ProtocolFiles.read("fixtures/145-location-request.json"))!!
        assertEquals(MessageContent.LocationRequest("Kuryer üçün olduğunuz yeri göndərin."), asks.content)
        assertEquals(emptyList<String>(), protocol.warnings)
        val bare = protocol.json.parseMessage(ProtocolFiles.read("fixtures/146-invalid-location-request-without-text.json"))!!
        assertTrue("without its words: the fallback text", bare.content is MessageContent.Unknown)
    }

    /** What goes out is what fixture 125 says, and nothing that is not known. */
    @Test
    fun aLocationGoesOutWithWhatThePhoneKnows() {
        val bare = ClientMessage.Location(40.5, 49.25, accuracyM = null, capturedAt = null, simulated = true, clientId = "c1")
        val json = kotlinx.serialization.json.Json.parseToJsonElement(protocol.json.encode(bare)).toString()
        assertEquals(
            """{"client_id":"c1","type":"location","content":{"lat":40.5,"lng":49.25,"simulated":true}}""",
            json,
        )
    }

    /** A GIF's thumbnail is the file itself (a resized variant keeps one frame), so the bubble moves too. */
    @Test
    fun fixture123AGifIsItsOwnThumbnail() {
        val image = protocol.json.parseMessage(ProtocolFiles.read("fixtures/123-image-gif.json"))!!.content as MessageContent.Image
        assertEquals(MessageContent.Image("https://app.clomni.ai/f/salam.gif", "https://app.clomni.ai/f/salam.gif", 498, 280, null), image)
    }
}
