package ai.clomni.messenger.protocol

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import java.io.File
import kotlin.reflect.KClass

/**
 * Every file of `protocol/fixtures` and `protocol/examples/brief`, through the parser its index entry names.
 * A valid file must land on the type below; a `"valid": false` one must not crash the SDK.
 */
@RunWith(Parameterized::class)
class ProtocolFixturesTest(path: String) {
    private val entry = ProtocolFiles.entries().first { it.path == path }

    private val protocol = RecordingProtocol()

    @Test
    fun parsesToTheExpectedType() {
        assertTrue("${entry.path}: no expectation in ProtocolFixturesTest.expected", entry.path in expected)
        val result = parse()
        assertEquals("${entry.path} (${entry.schema})", expected[entry.path], result?.let { it::class })
        if (entry.valid && entry.path !in loggedWhenValid) {
            assertEquals("${entry.path} logged", emptyList<String>(), protocol.warnings)
        }
    }

    private fun parse(): Any? {
        val json = ProtocolFiles.read(entry.path)
        val (schema, pointer) = entry.schema.split('#').let { it[0] to it.getOrNull(1) }
        return when {
            pointer != null -> {
                // A content object on its own, e.g. message.json#/$defs/quick_replies: the def is named after the type.
                assertEquals("message.json", schema)
                protocol.json.parseContent(pointer.removePrefix("/\$defs/"), Json.parseToJsonElement(json))
            }
            schema == "message.json" -> protocol.json.parseMessage(json)?.content
            schema == "event.json" -> protocol.json.parseEvent(json)?.data
            schema == "config.json" -> protocol.json.parseConfig(json)
            schema == "push.json" -> protocol.json.parsePush(json)
            // The panel's document; the SDK reads only what the server makes of it, config.json.
            schema == "appearance.json" -> Json.parseToJsonElement(json)
            // A request body the SDK writes (ApiClient.createConversation); checked against what it writes there.
            schema == "conversation-start.json" -> Json.parseToJsonElement(json)
            // The news: kept items as a list (a broken one comes out repaired, and logged).
            schema == "news.json" -> protocol.json.parseNews(json)
            // The questions (FAQ, 1.0.7): a list, a question without its answer left out.
            schema == "faq.json" -> protocol.json.parseFaq(json)
            // The conversations' list (1.0.7b §5.4): the conversation to resume only when it is a conversation's id.
            schema == "conversation-list.json" -> protocol.json.parseConversationPage(json)?.also { page ->
                assertEquals("${entry.path} resume", entry.valid, page.resumeConversationId != null)
            }
            // What the app says over the socket: only the pong (RealtimeClient); typing goes over REST.
            schema == "realtime-client.json" -> Json.parseToJsonElement(json)
            schema == "client-message.json" -> {
                // Built the way the SDK builds it, the message encodes to the fixture, and the fixture reads back to it.
                val built = ClientMessageFixtures.all[entry.path]
                if (built == null && !entry.valid) return protocol.json.parseClientMessage(json)
                if (built == null) throw AssertionError("${entry.path}: no ClientMessage in ClientMessageFixtures")
                assertEquals(entry.path, Json.parseToJsonElement(json).unquoted(), Json.parseToJsonElement(protocol.json.encode(built)))
                assertEquals(entry.path, built, protocol.json.parseClientMessage(json))
                built
            }
            else -> throw AssertionError("${entry.path}: unknown schema ${entry.schema}")
        }
    }

    /** A message that answers nothing: the SDK leaves `reply_to` out, which says the same as null. */
    private fun JsonElement.unquoted(): JsonElement {
        val content = jsonObject.getValue("content").jsonObject
        if (content["reply_to"] != JsonNull) return this
        return JsonObject(jsonObject + ("content" to JsonObject(content - "reply_to")))
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun entries(): List<String> = ProtocolFiles.entries().map { it.path }

        /** Valid files that are still reported to the debug log: unknown on purpose. */
        val loggedWhenValid = setOf("fixtures/29-unknown-type.json", "fixtures/41-event-unknown.json")

        /** The type each file parses to; null means the SDK drops it. */
        val expected: Map<String, KClass<*>?> = mapOf(
            "fixtures/01-text-bot.json" to MessageContent.Text::class,
            "fixtures/02-text-operator-markdown.json" to MessageContent.Text::class,
            "fixtures/03-text-user.json" to MessageContent.Text::class,
            "fixtures/04-text-long.json" to MessageContent.Text::class,
            "fixtures/05-text-emoji-only.json" to MessageContent.Text::class,
            "fixtures/06-text-unsafe-link.json" to MessageContent.Text::class,
            "fixtures/07-language-select.json" to MessageContent.QuickReplies::class,
            "fixtures/08-language-select-answered.json" to MessageContent.QuickReplies::class,
            "fixtures/09-example-level1-A.json" to MessageContent.QuickReplies::class,
            "fixtures/10-example-level2-S-chips.json" to MessageContent.QuickReplies::class,
            "fixtures/11-example-level3-U.json" to MessageContent.QuickReplies::class,
            "fixtures/12-example-level4-handoff.json" to MessageContent.QuickReplies::class,
            "fixtures/50-example-end.json" to MessageContent.Text::class,
            "fixtures/13-button-title-over-80.json" to MessageContent.QuickReplies::class,
            "fixtures/14-ten-buttons.json" to MessageContent.QuickReplies::class,
            "fixtures/15-quick-replies-no-text.json" to MessageContent.QuickReplies::class,
            "fixtures/16-image.json" to MessageContent.Image::class,
            "fixtures/17-image-no-dimensions.json" to MessageContent.Image::class,
            "fixtures/18-file-pdf.json" to MessageContent.File::class,
            "fixtures/19-form-contact.json" to MessageContent.Form::class,
            "fixtures/20-form-all-field-types.json" to MessageContent.Form::class,
            "fixtures/21-form-submitted.json" to MessageContent.Form::class,
            "fixtures/22-system-waiting-in-queue.json" to MessageContent.System::class,
            "fixtures/23-system-operator-joined.json" to MessageContent.System::class,
            "fixtures/24-system-conversation-closed.json" to MessageContent.System::class,
            "fixtures/25-system-unknown-event.json" to MessageContent.System::class,
            "fixtures/26-card.json" to MessageContent.Card::class,
            "fixtures/27-carousel.json" to MessageContent.Card::class,
            "fixtures/28-rating.json" to MessageContent.Rating::class,
            "fixtures/29-unknown-type.json" to MessageContent.Unknown::class,
            "fixtures/30-unknown-fields.json" to MessageContent.Text::class,
            "fixtures/31-operator-no-avatar.json" to MessageContent.Text::class,
            "fixtures/32-other-language-ru.json" to MessageContent.Text::class,
            "fixtures/33-event-ready.json" to RealtimeEvent.Payload.Ready::class,
            "fixtures/34-event-message-created.json" to RealtimeEvent.Payload.MessageCreated::class,
            "fixtures/35-event-message-updated.json" to RealtimeEvent.Payload.MessageUpdated::class,
            "fixtures/36-event-typing.json" to RealtimeEvent.Payload.Typing::class,
            "fixtures/37-event-read.json" to RealtimeEvent.Payload.Read::class,
            "fixtures/38-event-conversation-updated.json" to RealtimeEvent.Payload.ConversationUpdated::class,
            "fixtures/39-event-unread-changed.json" to RealtimeEvent.Payload.UnreadChanged::class,
            "fixtures/40-event-config-changed.json" to RealtimeEvent.Payload.ConfigChanged::class,
            "fixtures/41-event-unknown.json" to RealtimeEvent.Payload.Unknown::class,
            "fixtures/55-event-ping.json" to RealtimeEvent.Payload.Ping::class,
            "fixtures/56-client-pong.json" to JsonObject::class,
            "fixtures/57-client-typing.json" to JsonObject::class,
            "fixtures/58-config-example-en.json" to MessengerConfig::class,
            "fixtures/59-config-wordmark.json" to MessengerConfig::class,
            "fixtures/84-invalid-client-message-over-socket.json" to JsonObject::class,
            "fixtures/42-config-example.json" to MessengerConfig::class,
            "fixtures/43-config-minimal.json" to MessengerConfig::class,
            "fixtures/44-push-message.json" to PushPayload::class,
            "fixtures/45-client-text.json" to ClientMessage.Text::class,
            "fixtures/46-client-button-reply.json" to ClientMessage.ButtonReply::class,
            "fixtures/47-client-back.json" to ClientMessage.ButtonReply::class,
            "fixtures/48-client-form-submit.json" to ClientMessage.FormSubmit::class,
            "fixtures/49-client-attachment.json" to ClientMessage.Attachment::class,
            "fixtures/51-client-button-end.json" to ClientMessage.ButtonReply::class,
            "fixtures/52-client-rating.json" to ClientMessage.RatingSubmit::class,
            "fixtures/53-appearance-example.json" to JsonObject::class,
            "fixtures/54-appearance-default.json" to JsonObject::class,
            "fixtures/60-conversation-start-client-id.json" to JsonObject::class,
            "fixtures/61-news.json" to java.util.ArrayList::class,
            "fixtures/62-news-empty.json" to java.util.ArrayList::class,
            "fixtures/63-invalid-news-button-without-url.json" to java.util.ArrayList::class,
            "fixtures/64-invalid-news-title-too-long.json" to java.util.ArrayList::class,
            "fixtures/66-reply-user-to-operator.json" to MessageContent.Text::class,
            "fixtures/67-reply-operator-to-image.json" to MessageContent.Text::class,
            "fixtures/68-reply-to-deleted.json" to MessageContent.Text::class,
            "fixtures/69-client-text-reply.json" to ClientMessage.Text::class,
            "fixtures/71-event-flow-menu.json" to RealtimeEvent.Payload.ConversationUpdated::class,
            "fixtures/72-event-flow-text.json" to RealtimeEvent.Payload.ConversationUpdated::class,
            "fixtures/73-event-flow-ended.json" to RealtimeEvent.Payload.ConversationUpdated::class,
            "fixtures/99-invalid-conversation-start-client-id-empty.json" to JsonObject::class,
            "fixtures/100-audio-voice-user.json" to MessageContent.Audio::class,
            "fixtures/101-audio-operator-no-waveform.json" to MessageContent.Audio::class,
            "fixtures/102-client-attachment-voice.json" to ClientMessage.Attachment::class,
            "fixtures/104-reply-operator-to-voice.json" to MessageContent.Text::class,
            "fixtures/105-event-flow-input-disabled.json" to RealtimeEvent.Payload.ConversationUpdated::class,
            "fixtures/106-quick-replies-typing-allowed.json" to MessageContent.QuickReplies::class,
            "fixtures/107-deleted-user-message.json" to MessageContent.Deleted::class,
            "fixtures/108-event-message-deleted-by-operator.json" to RealtimeEvent.Payload.MessageUpdated::class,
            "fixtures/109-config-tab-bar-faq.json" to MessengerConfig::class,
            "fixtures/110-faq.json" to java.util.ArrayList::class,
            "fixtures/111-faq-empty.json" to java.util.ArrayList::class,
            "fixtures/116-conversation-list-resume.json" to ConversationPage::class,
            "fixtures/118-config-voice-off.json" to MessengerConfig::class,
            "fixtures/120-faq-rich-text.json" to java.util.ArrayList::class,
            "fixtures/121-faq-rich-text-before-1.0.8.json" to java.util.ArrayList::class,
            "fixtures/122-news-rich-text.json" to java.util.ArrayList::class,
            "fixtures/123-image-gif.json" to MessageContent.Image::class,
            "fixtures/124-config-location.json" to MessengerConfig::class,
            "fixtures/125-client-location.json" to ClientMessage.Location::class,
            "fixtures/126-location-user.json" to MessageContent.Location::class,
            "fixtures/127-location-operator.json" to MessageContent.Location::class,
            "fixtures/137-config-new-year.json" to MessengerConfig::class,
            "fixtures/145-location-request.json" to MessageContent.LocationRequest::class,
            // "valid": false: none of these may crash; this is what the SDK makes of each (the same as iOS).
            "fixtures/85-invalid-appearance-text-too-long.json" to JsonObject::class,
            "fixtures/65-invalid-appearance-default-language-off.json" to JsonObject::class,
            // The message without its quote; the update with the unknown value kept (it is not text: no composer).
            "fixtures/70-invalid-reply-to-without-kind.json" to MessageContent.Text::class,
            "fixtures/74-invalid-flow-awaiting-unknown.json" to RealtimeEvent.Payload.ConversationUpdated::class,
            "fixtures/86-invalid-appearance-whatsapp-url.json" to JsonObject::class,
            "fixtures/87-invalid-appearance-cards-without-send.json" to JsonObject::class,
            "fixtures/88-invalid-appearance-unknown-text.json" to JsonObject::class,
            "fixtures/89-invalid-appearance-custom-reply-time.json" to JsonObject::class,
            "fixtures/90-invalid-quick-replies-empty.json" to MessageContent.Unknown::class,
            "fixtures/91-invalid-missing-seq.json" to null,
            "fixtures/92-invalid-push-body-too-long.json" to PushPayload::class,
            "fixtures/93-invalid-client-text-empty.json" to ClientMessage.Text::class,
            "fixtures/94-invalid-select-without-options.json" to MessageContent.Unknown::class,
            "fixtures/95-invalid-lang.json" to MessageContent.Text::class,
            "fixtures/96-invalid-config-color.json" to MessengerConfig::class,
            "fixtures/97-invalid-event-ready-without-data.json" to RealtimeEvent.Payload.Unknown::class,
            "fixtures/98-invalid-card-button-both.json" to MessageContent.Card::class,
            // The voice message without its waveform: plain bars.
            "fixtures/103-invalid-audio-waveform-level.json" to MessageContent.Audio::class,
            // 1.0.7: a question without its answer is left out; news_on_home is brought into 1–3; a deleted message
            // is deleted whatever else it carries.
            "fixtures/112-invalid-faq-empty-answer.json" to java.util.ArrayList::class,
            "fixtures/113-invalid-config-news-on-home.json" to MessengerConfig::class,
            "fixtures/114-invalid-deleted-with-text.json" to MessageContent.Deleted::class,
            "fixtures/115-invalid-deleted-with-reply-to.json" to MessageContent.Deleted::class,
            // A resume id without conv_ is dropped: the page stays, a new conversation is what opens.
            "fixtures/117-invalid-conversation-list-resume-id.json" to ConversationPage::class,
            // 1.0.8: composer.voice that is not a boolean is taken as absent, on.
            "fixtures/119-invalid-config-voice-not-boolean.json" to MessengerConfig::class,
            // No such place on Earth: an outbox entry that cannot be sent is dropped.
            "fixtures/128-invalid-client-location-latitude.json" to null,
            // Half a place: the fallback text.
            "fixtures/129-invalid-location-without-lng.json" to MessageContent.Unknown::class,
            // A question without its words: the fallback text.
            "fixtures/146-invalid-location-request-without-text.json" to MessageContent.Unknown::class,
            "examples/brief/s5-language-select.json" to MessageContent.QuickReplies::class,
            "examples/brief/s5-button-reply.json" to ClientMessage.ButtonReply::class,
            "examples/brief/s5.1-envelope.json" to MessageContent.Text::class,
            "examples/brief/s5.2-text.json" to MessageContent.Text::class,
            "examples/brief/s5.2-quick-replies.json" to MessageContent.QuickReplies::class,
            "examples/brief/s5.2-image.json" to MessageContent.Image::class,
            "examples/brief/s5.2-file.json" to MessageContent.File::class,
            "examples/brief/s5.2-form.json" to MessageContent.Form::class,
            "examples/brief/s5.2-system.json" to MessageContent.System::class,
            "examples/brief/s5.2-card.json" to MessageContent.Card::class,
            "examples/brief/s5.2-rating.json" to MessageContent.Rating::class,
            "examples/brief/s6.3-config.json" to MessengerConfig::class,
            "examples/brief/s6.5-push.json" to PushPayload::class,
        )
    }
}

/** What the server's validator checks too: no file escapes the index, and the index names no missing file. */
class ProtocolIndexTest {

    @Test
    fun everyFileIsListedInItsIndex() {
        for (folder in ProtocolFiles.folders) {
            val listed = ProtocolFiles.index(folder).map { it.path.substringAfterLast('/') }.toSet()
            val onDisk = File(ProtocolFiles.root, folder).list { _, name -> name.endsWith(".json") && name != "index.json" }!!
            assertEquals("$folder: files missing from index.json", emptyList<String>(), onDisk.filter { it !in listed }.sorted())
            assertEquals("$folder: index.json lists missing files", emptyList<String>(), listed.filter { it !in onDisk }.sorted())
        }
    }

    @Test
    fun expectationsMatchTheIndex() {
        val indexed = ProtocolFiles.entries().map { it.path }.toSet()
        assertEquals(
            "expectations for files no index lists",
            emptyList<String>(),
            ProtocolFixturesTest.expected.keys.filter { it !in indexed }.sorted(),
        )
        assertEquals(
            "client messages for files no index lists",
            emptyList<String>(),
            ClientMessageFixtures.all.keys.filter { it !in indexed }.sorted(),
        )
    }
}
