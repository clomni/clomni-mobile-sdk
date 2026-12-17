package ai.clomni.messenger.presentation

import ai.clomni.messenger.core.ClomniChange
import ai.clomni.messenger.protocol.Conversation
import ai.clomni.messenger.protocol.Message
import ai.clomni.messenger.protocol.MessageContent
import ai.clomni.messenger.protocol.MessengerConfig
import ai.clomni.messenger.store.PendingMessage
import kotlinx.serialization.json.JsonElement
import java.io.File
import java.util.UUID
import java.util.concurrent.Future

/** What the conversation screen reads and does; `ClomniEngine` is one, tests use a fake. */
internal interface ChatDataSource {
    val config: MessengerConfig?

    /** The socket is connected and delivering: no need to ask for new messages by hand. */
    val isLive: Boolean

    fun conversation(id: String): Conversation?

    fun refreshConversation(id: String): Future<Unit>

    /**
     * The conversation a new one is, by the server's last list (`resume_conversation_id`, contract 1.0.7b §5.4); null
     * when it said none or no list came yet. [refreshConversations] asks the server.
     */
    val resumeConversationId: String?

    fun refreshConversations(): Future<Unit>

    fun messages(conversationId: String): List<Message>

    fun pending(conversationId: String): List<PendingMessage>

    fun canAnswer(message: Message): Boolean

    fun readByOperator(conversationId: String): Long?

    fun localFile(pending: PendingMessage): File?

    fun loadMessages(conversationId: String): Future<Unit>

    fun loadOlder(conversationId: String): Future<Boolean>

    fun markRead(conversationId: String): Future<Unit>

    fun setTyping(isTyping: Boolean, conversationId: String): Future<Unit>

    /** [replyTo]: the message the user answers, quoted over the new one. */
    fun sendText(text: String, conversationId: String, replyTo: String? = null): Future<PendingMessage>

    fun reply(message: Message, button: MessageContent.Button): Future<PendingMessage>

    fun goBack(message: Message): Future<PendingMessage>

    fun submitForm(message: Message, values: Map<String, JsonElement>): Future<PendingMessage>

    /** A rating (CSAT): [score] 1–5 and the comment, if any. One that failed to go may be given again. */
    fun submitRating(message: Message, score: Int, comment: String?): Future<PendingMessage>

    /** [durationMs] and [waveform]: a voice message's, as recorded (CM-130). */
    fun sendFile(
        data: ByteArray,
        fileName: String,
        mime: String,
        caption: String?,
        conversationId: String,
        replyTo: String? = null,
        durationMs: Long? = null,
        waveform: List<Int>? = null,
    ): Future<PendingMessage>

    /** Where the user is (SDK 1.0.8), through the outbox like a text. */
    fun sendLocation(position: PhonePosition, conversationId: String, replyTo: String? = null): Future<PendingMessage>

    /**
     * Our server's map around a point, a PNG ([MapPicture]): [done], on any thread, gets null when there is none or no
     * answer. What it returns drops the request while it has not started.
     */
    fun mapPicture(lat: Double, lng: Double, done: (ByteArray?) -> Unit): () -> Unit

    fun retry(clientId: String): Future<Unit>

    /** The user's own message, deleted for everyone; fails with `409 conversation_closed` when it is closed. */
    fun deleteMessage(message: Message): Future<Unit>

    /** The user's message not sent yet, taken out of the outbox (deleted on the server if it got there meanwhile). */
    fun deletePending(clientId: String): Future<Unit>

    /** A new conversation to write in; the server has it only once its first message goes (`ClomniChange.Started`). */
    fun draft(openedFrom: String?): String

    fun observe(handler: (ClomniChange) -> Unit): UUID

    fun stopObserving(token: UUID)
}
