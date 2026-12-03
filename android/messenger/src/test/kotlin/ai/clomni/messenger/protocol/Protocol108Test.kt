package ai.clomni.messenger.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** SDK 1.0.8 (contracts A, C): the config's composer.voice, and a GIF's thumbnail (fixtures 118, 119, 123). */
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

    /** A GIF's thumbnail is the file itself (a resized variant keeps one frame), so the bubble moves too. */
    @Test
    fun fixture123AGifIsItsOwnThumbnail() {
        val image = protocol.json.parseMessage(ProtocolFiles.read("fixtures/123-image-gif.json"))!!.content as MessageContent.Image
        assertEquals(MessageContent.Image("https://app.clomni.ai/f/salam.gif", "https://app.clomni.ai/f/salam.gif", 498, 280, null), image)
    }
}
