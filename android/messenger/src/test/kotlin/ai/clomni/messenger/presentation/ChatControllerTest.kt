package ai.clomni.messenger.presentation

import ai.clomni.messenger.api.ClomniError
import ai.clomni.messenger.core.ClomniChange
import ai.clomni.messenger.protocol.ClientMessage
import ai.clomni.messenger.protocol.Conversation
import ai.clomni.messenger.protocol.Message
import ai.clomni.messenger.protocol.MessageContent
import ai.clomni.messenger.protocol.MessengerConfig
import ai.clomni.messenger.protocol.Sender
import ai.clomni.messenger.protocol.SenderType
import ai.clomni.messenger.protocol.ServerError
import ai.clomni.messenger.store.PendingMessage
import ai.clomni.messenger.store.PendingUpload
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Executor
import java.util.concurrent.Future

/** A conversation the test fills in, recording what the controller asked for. */
private class FakeChat : ChatDataSource {
    var cachedConfig: MessengerConfig? = Fixture.exampleConfig
    val conversations = mutableMapOf<String, Conversation>()
    val stored = mutableMapOf<String, List<Message>>()
    val outbox = mutableListOf<PendingMessage>()
    var answerable = mutableSetOf<String>()
    var loadFails = false

    /** conversation.flow (JSON) of the conversations [set] and [refreshConversation] give. */
    var flow = "null"
    val calls = mutableListOf<String>()
    val typingStates = mutableListOf<Boolean>()
    val observers = LinkedHashMap<UUID, (ClomniChange) -> Unit>()

    override val config: MessengerConfig? get() = cachedConfig

    override var isLive: Boolean = true

    fun set(
        messages: List<Message>,
        id: String = "conv_5521",
        answerable: Set<String> = emptySet(),
        loadFails: Boolean = false,
        flow: String = "null",
    ) {
        this.flow = flow
        // Known from the first frame, as the store keeps it, while a flow drives it.
        if (flow != "null" || id in conversations) {
            conversations[id] = ChatFixture.conversation(conversations[id]?.status?.wire ?: "bot", id = id, flow = flow)
        }
        stored[id] = messages
        this.answerable = answerable.toMutableSet()
        this.loadFails = loadFails
    }

    fun push(change: ClomniChange) = observers.values.toList().forEach { it(change) }

    private fun <T> done(value: T): Future<T> = CompletableFuture.completedFuture(value)

    private fun <T> failed(error: Throwable): Future<T> = CompletableFuture<T>().apply { completeExceptionally(error) }

    override fun conversation(id: String): Conversation? = conversations[id]

    override fun refreshConversation(id: String): Future<Unit> {
        calls += "refreshConversation $id"
        conversations[id] = ChatFixture.conversation("bot", id = id, flow = flow)
        return done(Unit)
    }

    override var resumeConversationId: String? = null

    /** The resume_conversation_id of the server's next list. */
    var serverResume: String? = null

    override fun refreshConversations(): Future<Unit> {
        calls += "conversations"
        resumeConversationId = serverResume
        return done(Unit)
    }

    override fun messages(conversationId: String): List<Message> = stored[conversationId].orEmpty()

    override fun pending(conversationId: String): List<PendingMessage> = outbox.filter { it.conversationId == conversationId }

    override fun canAnswer(message: Message): Boolean = message.id in answerable

    override fun readByOperator(conversationId: String): Long? = null

    override fun localFile(pending: PendingMessage): File? = pending.upload?.let { File("/tmp/${it.storedAs}") }

    override fun loadMessages(conversationId: String): Future<Unit> {
        calls += "load $conversationId"
        return if (loadFails) failed(ClomniError.Network("offline")) else done(Unit)
    }

    override fun loadOlder(conversationId: String): Future<Boolean> {
        calls += "older $conversationId"
        return done(false)
    }

    override fun markRead(conversationId: String): Future<Unit> {
        calls += "read $conversationId"
        return done(Unit)
    }

    override fun setTyping(isTyping: Boolean, conversationId: String): Future<Unit> {
        typingStates += isTyping
        return done(Unit)
    }

    override fun sendText(text: String, conversationId: String, replyTo: String?): Future<PendingMessage> {
        calls += "text $text" + replyTo?.let { " ↩ $it" }.orEmpty()
        return done(queue(ClientMessage.Text(text, replyTo = replyTo), conversationId, text))
    }

    override fun reply(message: Message, button: MessageContent.Button): Future<PendingMessage> {
        if (!answerable.remove(message.id)) return failed(ClomniError.Rejected("already answered"))
        calls += "reply ${message.id} ${button.id}"
        return done(queue(ClientMessage.ButtonReply(message.id, button.id, button.payload), message.conversationId, button.title))
    }

    override fun goBack(message: Message): Future<PendingMessage> {
        calls += "back ${message.id}"
        return done(queue(ClientMessage.back(message.id), message.conversationId, null))
    }

    var refuseRatings = false

    override fun submitRating(message: Message, score: Int, comment: String?): Future<PendingMessage> {
        calls += "rate ${message.id} $score $comment"
        if (refuseRatings) return failed(ClomniError.Rejected("rating not open"))
        return done(queue(ClientMessage.RatingSubmit(message.id, score, comment), message.conversationId, null))
    }

    override fun submitForm(message: Message, values: Map<String, JsonElement>): Future<PendingMessage> {
        calls += "form ${message.id} ${JsonObject(values.toSortedMap())}"
        return done(queue(ClientMessage.FormSubmit(message.id, "frm", values), message.conversationId, null))
    }

    override fun sendFile(
        data: ByteArray,
        fileName: String,
        mime: String,
        caption: String?,
        conversationId: String,
        replyTo: String?,
        durationMs: Long?,
        waveform: List<Int>?,
    ): Future<PendingMessage> {
        if (data.size > 10) return failed(ClomniError.Rejected("file over 10 MB"))
        if (data.isEmpty()) return failed(ClomniError.Rejected("file not stored"))
        calls += "file $fileName" + (durationMs?.let { " $mime ${it}ms ${waveform?.size} levels" } ?: "")
        val entry = queue(ClientMessage.Attachment("", caption, durationMs = durationMs, waveform = waveform), conversationId, caption)
            .copy(upload = PendingUpload(fileName, mime, data.size.toLong(), "upload-1"))
        outbox[outbox.size - 1] = entry
        return done(entry)
    }

    override fun sendLocation(position: PhonePosition, conversationId: String, replyTo: String?): Future<PendingMessage> {
        calls += "location ${position.lat} ${position.lng}" + replyTo?.let { " ↩ $it" }.orEmpty()
        return done(queue(position.message(replyTo), conversationId, null))
    }

    /** The map requests under way; a test answers them by hand. */
    val maps = mutableMapOf<String, (ByteArray?) -> Unit>()

    override fun mapPicture(lat: Double, lng: Double, done: (ByteArray?) -> Unit): () -> Unit {
        calls += "map $lat $lng"
        maps["$lat $lng"] = done
        return { calls += "map dropped $lat $lng" }
    }

    override fun retry(clientId: String): Future<Unit> {
        calls += "retry $clientId"
        return done(Unit)
    }

    /** What DELETE answers: null for 204, else the error. */
    var deleteFails: Throwable? = null

    override fun deleteMessage(message: Message): Future<Unit> {
        calls += "delete ${message.id}"
        deleteFails?.let { return failed(it) }
        stored[message.conversationId] = stored[message.conversationId].orEmpty()
            .map { if (it.id == message.id) it.copy(content = MessageContent.Deleted, replyTo = null) else it }
        return done(Unit)
    }

    override fun deletePending(clientId: String): Future<Unit> {
        calls += "delete pending $clientId"
        outbox.removeAll { it.id == clientId }
        return done(Unit)
    }

    override fun draft(openedFrom: String?): String {
        calls += "draft"
        return "draft_new"
    }

    override fun observe(handler: (ClomniChange) -> Unit): UUID = UUID.randomUUID().also { observers[it] = handler }

    override fun stopObserving(token: UUID) {
        observers.remove(token)
    }

    private fun queue(content: ClientMessage, conversationId: String, preview: String?): PendingMessage {
        val entry = PendingMessage(conversationId, content, preview, 1_790_850_700_000L)
        outbox += entry
        return entry
    }
}

/** Timers the test fires by hand. */
private class Timers : Scheduler {
    val pending = mutableListOf<() -> Unit>()
    val delays = mutableListOf<Long>()

    override fun after(delayMs: Long, action: () -> Unit): () -> Unit {
        pending += action
        delays += delayMs
        return { pending.remove(action) }
    }

    fun fire() = pending.toList().also { pending.clear() }.forEach { it() }
}

class ChatControllerTest {
    private val source = FakeChat()
    private val timers = Timers()
    private val menu = ChatFixture.flow("menu")
    private val polls = Timers()
    private val steps = Timers()
    private val direct = Executor { it.run() }
    private var renders = 0

    private fun controller(worker: Executor = direct, main: Executor = direct, id: String = "conv_5521") = ChatController(
        source, id, "az", worker, main, timers,
        known = mapOf("name" to "Aysel"), timeZone = TimeZone.getTimeZone("UTC"), now = { 1_790_850_720_000L }, poll = polls,
        step = steps,
    ).also { it.onChange = { renders++ } }

    private fun bubbleTexts(chat: ChatController) = chat.screen.items.filterIsInstance<ChatItem.BubbleItem>()
        .mapNotNull { (it.bubble.body as? Bubble.TextBody)?.runs?.joinToString("") { run -> run.text } }

    @Test
    fun loadsCacheThenServerAndMarksRead() {
        source.set(listOf(ChatFixture.message("01-text-bot.json")))
        val chat = controller()
        assertEquals("the cache draws the first frame", HomeScreen.Phase.READY, chat.screen.phase)
        assertEquals(1, chat.screen.items.count { it is ChatItem.BubbleItem })
        chat.load()
        assertEquals(HomeScreen.Phase.READY, chat.screen.phase)
        assertEquals(2, renders)
        assertEquals(listOf("refreshConversation conv_5521", "load conv_5521", "read conv_5521"), source.calls)
        assertEquals("Example", chat.screen.header.title)
        assertEquals("Example", chat.config?.brand?.name)
        chat.load()
        assertEquals("loading again does not listen twice", 1, source.observers.size)
        assertEquals("the conversation is known now", 1, source.calls.count { it.startsWith("refreshConversation") })
    }

    /**
     * Contract 1.0.7 §1: «Sil» confirmed deletes the user's own message on the server; refused with 409 it stays and the
     * user hears "Söhbət bağlanıb, mesaj silinmir."; one not sent yet only leaves the outbox. A message deleted in the
     * panel arrives as message.updated and turns into the deleted bubble.
     */
    @Test
    fun deletingOnesOwnMessage() {
        val mine = ChatFixture.message("03-text-user.json")
        val operator = ChatFixture.message("02-text-operator-markdown.json", "seq" to 2)
        source.set(listOf(mine, operator))
        val chat = controller()
        chat.load()
        val warnings = mutableListOf<String?>()

        source.deleteFails = ClomniError.Server(409, ServerError("conversation_closed", "closed", null, emptyMap()))
        chat.delete(mine.clientId ?: mine.id, mine.id) { warnings += it }
        assertEquals(listOf("Söhbət bağlanıb, mesaj silinmir."), warnings)
        assertTrue("it stays", chat.screen.items.filterIsInstance<ChatItem.BubbleItem>().none { it.bubble.body is Bubble.DeletedBody })

        source.deleteFails = ClomniError.Network("offline")
        chat.delete(mine.clientId ?: mine.id, mine.id) { warnings += it }
        assertEquals("Nəsə səhv getdi", warnings.last())

        source.deleteFails = null
        chat.delete(mine.clientId ?: mine.id, mine.id) { warnings += it }
        assertEquals(null, warnings.last())
        assertEquals(3, source.calls.count { it == "delete ${mine.id}" })
        val bubbles = chat.screen.items.filterIsInstance<ChatItem.BubbleItem>().map { it.bubble }
        assertEquals(Bubble.DeletedBody("Bu mesaj silindi"), bubbles.first().body)
        assertTrue("the operator's stays", bubbles.last().body is Bubble.TextBody)

        // Pending: only the outbox.
        chat.send("Hələ getməyib")
        val waiting = source.outbox.single()
        chat.delete(waiting.id, null) { warnings += it }
        assertEquals("delete pending ${waiting.id}", source.calls.last())
        assertTrue(source.outbox.isEmpty())
        assertTrue("Hələ getməyib" !in bubbleTexts(chat))

        // Deleted in the panel: message.updated, the same message with the deleted content.
        source.set(listOf(mine, operator.copy(content = MessageContent.Deleted)))
        source.push(ClomniChange.Messages("conv_5521"))
        assertEquals(Bubble.DeletedBody("Bu mesaj silindi"), chat.screen.items.filterIsInstance<ChatItem.BubbleItem>().last().bubble.body)
        // A message no longer here: nothing happens.
        chat.delete("msg_gone", "msg_gone") { warnings += it }
        assertTrue(source.calls.none { it == "delete msg_gone" })
    }

    /** SDK 1.0.8: a location goes like a text, with the quote over the field, and shows at once as the user's. */
    @Test
    fun aLocationIsSentWithTheQuote() {
        source.set(listOf(ChatFixture.message("02-text-operator-markdown.json")))
        val chat = controller()
        chat.load()
        val quoted = chat.screen.items.filterIsInstance<ChatItem.BubbleItem>().single().bubble.messageId!!
        chat.replyTo(quoted)
        assertTrue(chat.screen.composer.quote != null)
        chat.sendLocation(PhonePosition(40.37215, 49.8432, 12f, 1_790_850_700_000L))
        assertEquals("location 40.37215 49.8432 ↩ $quoted", source.calls.last { it.startsWith("location") })
        source.push(ClomniChange.Messages("conv_5521"))
        val mine = chat.screen.items.filterIsInstance<ChatItem.BubbleItem>().last().bubble
        assertEquals(Bubble.LocationBody(40.37215, 49.8432, 12, "Məkanım", null), mine.body)
        assertEquals("the quote went with it", null, chat.screen.composer.quote)
    }

    /** Contract R: from the button under a question it answers no message, and the quote over the field waits for the next. */
    @Test
    fun anAskedLocationQuotesNothing() {
        source.set(listOf(ChatFixture.message("02-text-operator-markdown.json")))
        val chat = controller()
        chat.load()
        chat.replyTo(chat.screen.items.filterIsInstance<ChatItem.BubbleItem>().single().bubble.messageId!!)
        chat.sendLocation(PhonePosition(40.37215, 49.8432, 12f, 1_790_850_700_000L), asked = true)
        assertEquals("location 40.37215 49.8432", source.calls.last { it.startsWith("location") })
        assertTrue(chat.screen.composer.quote != null)
    }

    /** The map of a position the sheet no longer shows is not drawn over the new one. */
    @Test
    fun aDroppedMapNeverArrives() {
        val chat = controller()
        val got = mutableListOf<ByteArray?>()
        val drop = chat.mapPicture(PhonePosition(40.0, 49.0, 60f, 0)) { got += it }
        chat.mapPicture(PhonePosition(40.1, 49.1, 9f, 0)) { got += it }
        drop()
        source.maps.getValue("40.0 49.0")(byteArrayOf(1))
        source.maps.getValue("40.1 49.1")(null)
        assertEquals(listOf<ByteArray?>(null), got)
        assertTrue("map dropped 40.0 49.0" in source.calls)
    }

    @Test
    fun failedFirstLoadOffersRetry() {
        source.set(emptyList(), loadFails = true)
        val chat = controller()
        chat.load()
        assertEquals(HomeScreen.Phase.FAILED, chat.screen.phase)
        source.set(listOf(ChatFixture.message("01-text-bot.json")))
        chat.retry()
        assertEquals(HomeScreen.Phase.READY, chat.screen.phase)
    }

    @Test
    fun buttonsBackAndASecondTap() {
        val step = ChatFixture.message("10-example-level2-S-chips.json")
        source.set(listOf(step), answerable = setOf(step.id), flow = menu)
        val chat = controller()
        chat.load()
        assertEquals(ChatComposer.Mode.Hidden, chat.screen.composer.mode)
        chat.tap("o_t", step.id)
        chat.tap("o_u", step.id)
        chat.tap("missing", "msg_unknown")
        chat.tap("missing", step.id)
        assertEquals("the second tap finds the buttons gone", listOf("reply msg_f10 o_t"), source.calls.filter { it.startsWith("reply") })
        assertTrue(chat.screen.items.none { it is ChatItem.RepliesItem })
        assertTrue("the choice stays as the user's message", "Velosiped dayandı" in bubbleTexts(chat))
        source.set(listOf(step), answerable = setOf(step.id), flow = menu)
        chat.tap("back", step.id)
        assertTrue("back msg_f10" in source.calls)
        val text = ChatFixture.message("01-text-bot.json")
        source.set(listOf(text))
        chat.load()
        chat.tap("x", text.id)
        assertTrue("not quick replies: nothing", source.calls.none { it.startsWith("reply msg_f01") })
    }

    /**
     * G-03 (test report): "Region" → "Tərtər" had no next step. The server answered the choice with nothing (still
     * "menu"), and the user had no buttons and no composer. After a pause of silence the composer is back.
     */
    @Test
    fun aChoiceThatLeadsNowhereGivesTheComposerBack() {
        val step = ChatFixture.message("10-example-level2-S-chips.json")
        source.set(listOf(step), answerable = setOf(step.id), flow = menu)
        val chat = controller()
        chat.load()
        steps.fire()
        assertEquals("buttons to tap: no composer, however long", ChatComposer.Mode.Hidden, chat.screen.composer.mode)
        chat.tap("o_t", step.id)
        source.outbox.clear()
        source.push(ClomniChange.Messages("conv_5521"))
        assertEquals("just answered: the next step may come", ChatComposer.Mode.Hidden, chat.screen.composer.mode)
        assertEquals("8 s, as on iOS", 8_000L, steps.delays.last())
        steps.fire()
        assertEquals("nothing came: the composer is back", ChatComposer.Mode.Open, chat.screen.composer.mode)

        // The flow writes again (its next step): the composer waits for it once more.
        val next = ChatFixture.message("10-example-level2-S-chips.json", "id" to "msg_next", "seq" to 9)
        source.set(listOf(step, next), answerable = setOf("msg_next"), flow = menu)
        source.push(ClomniChange.Messages("conv_5521"))
        assertEquals(ChatComposer.Mode.Hidden, chat.screen.composer.mode)
    }

    @Test
    fun aRatingRefusedOpensAgain() {
        val rating = ChatFixture.message("28-rating.json")
        source.set(listOf(rating))
        val chat = controller()
        chat.load()
        fun card() = chat.screen.items.filterIsInstance<ChatItem.BubbleItem>().single().bubble.body as RatingCard
        source.refuseRatings = true
        chat.rate(rating.id, 2, null)
        assertFalse(card().given)
        source.refuseRatings = false
        chat.rate(rating.id, 5, "Tez")
        assertEquals(true to 5, card().given to card().score)
        assertEquals(listOf("rate msg_f28 2 null", "rate msg_f28 5 Tez"), source.calls.filter { it.startsWith("rate") })
    }

    @Test
    fun formErrorsThenSubmit() {
        val form = ChatFixture.message("19-form-contact.json")
        source.set(listOf(form), answerable = setOf(form.id))
        val chat = controller()
        chat.load()
        val card = chat.screen.items.filterIsInstance<ChatItem.BubbleItem>().single().bubble.body as FormCard
        assertEquals("known details prefill the form", "Aysel", card.fields.first().initialValue)
        val errors = chat.submit(form.id, mapOf("name" to "", "phone" to "12"))
        assertEquals(mapOf("name" to "Bu sahəni doldurun", "phone" to "Telefon nömrəsi düzgün deyil"), errors)
        assertTrue(source.calls.none { it.startsWith("form") })
        assertEquals(emptyMap<String, String>(), chat.submit(form.id, mapOf("name" to "Aysel", "phone" to "050 123 45 67")))
        assertTrue(source.calls.toString(), """form msg_f19 {"email":"","name":"Aysel","phone":"+994501234567"}""" in source.calls)
        assertEquals(emptyMap<String, String>(), chat.submit("msg_unknown", emptyMap()))
        source.set(listOf(ChatFixture.message("01-text-bot.json")))
        chat.load()
        assertEquals("not a form", emptyMap<String, String>(), chat.submit("msg_f01", emptyMap()))
    }

    /** A swipe or "Cavabla" quotes the message over the field; the next message takes it, and the ✕ drops it. */
    @Test
    fun answeringAMessage() {
        val operator = ChatFixture.message("02-text-operator-markdown.json")
        source.set(listOf(operator))
        val chat = controller()
        chat.load()
        chat.replyTo(operator.id)
        assertEquals(operator.id, chat.screen.composer.quote?.messageId)
        chat.replyTo(null)
        assertNull(chat.screen.composer.quote)
        chat.replyTo(operator.id)
        assertTrue(chat.send("Bəli"))
        assertNull("sent with the message", chat.screen.composer.quote)
        assertTrue(chat.send("Bir də"))
        assertEquals(listOf("text Bəli ↩ ${operator.id}", "text Bir də"), source.calls.filter { it.startsWith("text") })
    }

    @Test
    fun sendingTextFilesAndRetry() {
        val chat = controller()
        chat.load()
        assertFalse(chat.send("   "))
        assertTrue(chat.send("Salam"))
        chat.textChanged("Sa")
        chat.textChanged("  ")
        assertEquals("off after sending, on while typing, off when cleared", listOf(false, true, false), source.typingStates)

        val refusals = mutableListOf<String?>()
        chat.sendFile(ByteArray(20), "big.jpg", "image/jpeg") { refusals += it }
        chat.sendFile(ByteArray(20), "big.pdf", "application/pdf") { refusals += it }
        chat.sendFile(ByteArray(0), "empty.pdf", "application/pdf") { refusals += it }
        chat.sendFile(ByteArray(5), "velo.jpg", "image/jpeg", "Velosiped") { refusals += it }
        assertEquals(
            listOf("Fayl çox böyükdür (maks. 10 MB)", "Fayl çox böyükdür (maks. 25 MB)", "Nəsə səhv getdi", null),
            refusals,
        )
        chat.attach({ refusals += it }) { null }
        chat.attach({ refusals += it }) { error("the picker's file is gone") }
        assertEquals("a file that cannot be read", listOf("Nəsə səhv getdi", "Nəsə səhv getdi"), refusals.takeLast(2))
        source.push(ClomniChange.Messages("conv_5521"))
        val images = chat.screen.items.mapNotNull { ((it as? ChatItem.BubbleItem)?.bubble?.body as? Bubble.ImageBody)?.localFile }
        assertEquals(listOf(File("/tmp/upload-1")), images)
        chat.retrySending("abc")
        assertEquals(
            listOf("text Salam", "file velo.jpg", "retry abc"),
            source.calls.filter { !it.startsWith("load") && !it.startsWith("read") && !it.startsWith("refresh") },
        )
    }

    /** CM-130: a recording goes like a file, through the outbox, with its length and waveform; then it is let go. */
    @Test
    fun aVoiceMessageGoesThroughTheOutbox() {
        val chat = controller()
        chat.load()
        val recording = File.createTempFile("voice-", ".m4a").apply { writeBytes(ByteArray(5)) }
        val refusals = mutableListOf<String?>()
        chat.sendVoice(VoiceClip(recording, 3_200, List(64) { 50 })) { refusals += it }
        assertEquals(listOf<String?>(null), refusals)
        assertEquals(listOf("file ${recording.name} audio/mp4 3200ms 64 levels"), source.calls.filter { it.startsWith("file") })
        assertFalse("the outbox keeps its own copy", recording.exists())
        val queued = source.outbox.single().message as ClientMessage.Attachment
        assertEquals(3_200L to 64, queued.durationMs to queued.waveform?.size)
        // Too large for the outbox: said, and still let go.
        val big = File.createTempFile("voice-", ".m4a").apply { writeBytes(ByteArray(20)) }
        chat.sendVoice(VoiceClip(big, 300_000, emptyList())) { refusals += it }
        assertEquals("Nəsə səhv getdi", refusals.last())
        assertFalse(big.exists())
    }

    @Test
    fun typingShowsAndHides() {
        source.set(listOf(ChatFixture.message("03-text-user.json")))
        val chat = controller()
        chat.load()
        val leyla = Sender(SenderType.OPERATOR, name = "Leyla")
        source.push(ClomniChange.Typing("conv_5521", leyla, true))
        source.push(ClomniChange.Typing("conv_other", leyla, true))
        assertTrue("typing shows", chat.screen.items.last() is ChatItem.TypingItem)
        assertEquals(1, timers.pending.size)
        source.push(ClomniChange.Typing("conv_5521", leyla, true))
        assertEquals("a new \"typing\" starts the 6 s again", listOf(6_000L, 6_000L), timers.delays)
        assertEquals(1, timers.pending.size)
        timers.fire()
        assertFalse("hidden after the timeout", chat.screen.items.last() is ChatItem.TypingItem)

        // A message from the one typing ends it at once.
        source.push(ClomniChange.Typing("conv_5521", leyla, true))
        source.set(
            listOf(
                ChatFixture.message("03-text-user.json"),
                ChatFixture.message("31-operator-no-avatar.json", "created_at" to "2026-10-01T10:31:00Z"),
            ),
        )
        source.push(ClomniChange.Messages("conv_5521"))
        assertFalse("the message replaced the indicator", chat.screen.items.last() is ChatItem.TypingItem)
        assertTrue("and its timer", timers.pending.isEmpty())

        // A message from someone else leaves it.
        val bot = Sender(SenderType.BOT)
        source.push(ClomniChange.Typing("conv_5521", bot, true))
        source.set(source.stored.getValue("conv_5521") + ChatFixture.message("03-text-user.json", "id" to "msg_u2", "seq" to 31))
        source.push(ClomniChange.Messages("conv_5521"))
        assertTrue(chat.screen.items.last() is ChatItem.TypingItem)

        source.push(ClomniChange.Typing("conv_5521", leyla, false))
        assertFalse("off is off", chat.screen.items.last() is ChatItem.TypingItem)
        assertTrue(timers.pending.isEmpty())

        // The user's own typing, echoed back by the server, is nobody writing to them.
        source.push(ClomniChange.Typing("conv_5521", Sender(SenderType.USER, "usr_12345"), true))
        assertFalse(chat.screen.items.last() is ChatItem.TypingItem)
    }

    /**
     * The indicator goes at once on a message from the one typing, even a copy of one already here; on any "off"; and
     * while the flow waits for a choice (operator, 2026-10-06).
     */
    @Test
    fun typingEndsOnACopyOffOrAChoice() {
        val bot = ChatFixture.message("01-text-bot.json")
        source.set(listOf(bot))
        val chat = controller()
        chat.load()
        fun typing() = chat.screen.items.last() is ChatItem.TypingItem

        source.push(ClomniChange.Typing("conv_5521", Sender(SenderType.BOT, "bot_flow"), true))
        assertTrue(typing())
        source.push(ClomniChange.Arrived("conv_other", bot.sender))
        assertTrue("another conversation's message", typing())
        source.push(ClomniChange.Arrived("conv_5521", bot.sender))
        assertFalse("a copy from the bot, whichever bot id", typing())
        assertTrue(timers.pending.isEmpty())

        val leyla = Sender(SenderType.OPERATOR, "op_1", "Leyla")
        source.push(ClomniChange.Typing("conv_5521", leyla, true))
        source.push(ClomniChange.Arrived("conv_5521", Sender(SenderType.OPERATOR, "op_2", "Nigar")))
        assertTrue("someone else's message leaves it", typing())
        source.push(ClomniChange.Arrived("conv_5521", leyla))
        assertFalse(typing())

        source.push(ClomniChange.Typing("conv_5521", leyla, true))
        source.push(ClomniChange.Typing("conv_5521", Sender(SenderType.BOT, "bot_x"), false))
        assertFalse("off is off, whoever it names", typing())

        // The flow's menu is the last word: a "typing" has nothing to show, nor a timer to keep.
        val step = ChatFixture.message("10-example-level2-S-chips.json", "seq" to 2)
        source.set(listOf(bot, step), answerable = setOf(step.id), flow = menu)
        source.push(ClomniChange.Messages("conv_5521"))
        source.push(ClomniChange.Typing("conv_5521", Sender(SenderType.BOT), true))
        assertFalse("a flow waiting for a choice", typing())
        assertTrue(timers.pending.isEmpty())
        // Shown before the menu came: the menu ends it.
        source.set(listOf(bot), flow = "null")
        source.push(ClomniChange.Messages("conv_5521"))
        source.push(ClomniChange.Typing("conv_5521", Sender(SenderType.BOT), true))
        assertTrue(typing())
        source.set(listOf(bot, step), answerable = setOf(step.id), flow = menu)
        source.push(ClomniChange.Conversations)
        assertFalse(typing())
        assertTrue(timers.pending.isEmpty())
    }

    @Test
    fun otherChangesAndStop() {
        val chat = controller()
        chat.load()
        val before = renders
        source.push(ClomniChange.Unread(3))
        source.push(ClomniChange.Messages("conv_other"))
        source.push(ClomniChange.Read("conv_other", 3))
        assertEquals("not this conversation's business", before, renders)
        source.push(ClomniChange.Read("conv_5521", 3))
        source.push(ClomniChange.Conversations)
        source.push(ClomniChange.Config)
        source.push(ClomniChange.Session)
        assertEquals(before + 4, renders)
        chat.isOffline = true
        assertEquals("İnternet yoxdur", chat.screen.offline)
        val older = mutableListOf<Boolean>()
        chat.loadOlder { older += it }
        assertEquals(listOf(false), older)
        source.push(ClomniChange.Typing("conv_5521", Sender(SenderType.BOT), true))
        chat.stop()
        assertTrue(source.observers.isEmpty())
        assertEquals(false, source.typingStates.last())
        assertTrue("the typing timer is cancelled", timers.pending.isEmpty())
    }

    /** "Yeni söhbət başlat": the screen moves to an empty draft at once; its first message creates it. */
    @Test
    fun startingANewConversationInPlace() {
        source.set(listOf(ChatFixture.message("24-system-conversation-closed.json")))
        val chat = controller()
        chat.load()
        source.push(ClomniChange.Typing("conv_5521", Sender(SenderType.BOT), true))
        chat.startNewConversation()
        assertEquals("draft_new", chat.conversationId)
        assertTrue(chat.screen.items.isEmpty())
        assertEquals("the typing timer is gone; Example starts with a flow, so the screen waits for it", 1, timers.pending.size)
        assertEquals(HomeScreen.Phase.LOADING, chat.screen.phase)
        assertEquals(false, source.typingStates.last())
        source.push(ClomniChange.Messages("conv_5521"))
        assertTrue("the old conversation is not this screen's any more", chat.screen.items.isEmpty())

        // Its first message created conversation conv_new: the screen goes on there.
        source.set(listOf(ChatFixture.message("03-text-user.json")), id = "conv_new")
        source.push(ClomniChange.Started("draft_new", "conv_new"))
        assertEquals("conv_new", chat.conversationId)
        assertTrue("load conv_new" in source.calls)
        assertEquals(listOf("Gedişim bitmədi, pul çıxılmağa davam edir"), bubbleTexts(chat))
    }

    /**
     * Contract 1.0.7b §5.4: with the panel's single conversation on, "Bizə mesaj göndərin" (a draft) opens the
     * conversation the server's list names (resume_conversation_id) with its history, never an empty new one that later
     * jumps to it: the list is asked for while the screen loads (its spinner), and a remembered answer is not trusted.
     */
    @Test
    fun aNewConversationIsTheOneTheServerNames() {
        source.cachedConfig = Fixture.exampleConfig.copy(singleConversation = true)
        source.set(listOf(ChatFixture.message("03-text-user.json")))
        source.serverResume = "conv_5521"
        val worker = Queue()
        val chat = controller(worker = worker, id = "draft_new")
        chat.load()
        assertEquals("waiting for the list: loading, nothing shown", HomeScreen.Phase.LOADING, chat.screen.phase)
        assertTrue(chat.screen.items.isEmpty())
        worker.drain()
        assertTrue("conversations" in source.calls)
        assertEquals("conv_5521", chat.conversationId)
        assertTrue("load conv_5521" in source.calls)
        assertEquals(listOf("Gedişim bitmədi, pul çıxılmağa davam edir"), bubbleTexts(chat))

        // "Yeni söhbət başlat" in a closed one: the list again; it names another one, which opens.
        source.set(listOf(ChatFixture.message("02-text-operator-markdown.json")), id = "conv_other")
        source.serverResume = "conv_other"
        chat.startNewConversation()
        worker.drain()
        assertEquals("conv_other", chat.conversationId)
    }

    /** §5.4: the server names none (only closed ones, or a bot one gone idle), or the switch is off: a new one, as before. */
    @Test
    fun aNewConversationStaysNewWhenTheServerNamesNoneOrTheSwitchIsOff() {
        source.cachedConfig = Fixture.exampleConfig.copy(singleConversation = true)
        source.resumeConversationId = "conv_5521"
        val none = controller(id = "draft_new")
        none.load()
        assertTrue("the list was asked for", "conversations" in source.calls)
        assertEquals("the remembered answer is stale: the server now names none", "draft_new", none.conversationId)

        source.calls.clear()
        source.cachedConfig = Fixture.exampleConfig
        source.serverResume = "conv_5521"
        val off = controller(id = "draft_new")
        off.load()
        assertEquals("draft_new", off.conversationId)
        assertFalse("the list is not asked for", "conversations" in source.calls)
    }

    /** DESIGN-PASS-3 C5: from the first screen to the last, a conversation waiting for a choice has no composer. */
    @Test
    fun aFlowConversationNeverShowsTheComposer() {
        val step = ChatFixture.message("10-example-level2-S-chips.json")
        val modes = mutableListOf<ChatComposer.Mode>()

        // Cached: right from the first frame.
        source.set(listOf(step), answerable = setOf(step.id), flow = menu)
        val cached = controller()
        modes += cached.screen.composer.mode
        cached.onChange = { modes += cached.screen.composer.mode }
        cached.load()
        assertEquals(HomeScreen.Phase.READY, cached.screen.phase)

        // Not cached: nothing until the server answered, then the step.
        source.set(emptyList())
        source.conversations.clear()
        val fresh = controller(id = "conv_9")
        modes += fresh.screen.composer.mode
        assertEquals(HomeScreen.Phase.LOADING, fresh.screen.phase)
        fresh.onChange = { modes += fresh.screen.composer.mode }
        source.set(listOf(step), id = "conv_9", answerable = setOf(step.id), flow = menu)
        fresh.load()
        assertEquals(HomeScreen.Phase.READY, fresh.screen.phase)

        assertTrue(modes.size >= 5)
        assertTrue("never shown: $modes", modes.all { it == ChatComposer.Mode.Hidden })
    }

    /** A new conversation that starts with a flow waits for its first step; the composer only if none comes. */
    @Test
    fun aNewFlowConversationWaitsForItsFirstStep() {
        assertTrue("Example starts with a flow", source.config?.startsWithFlow == true)
        val step = ChatFixture.message("10-example-level2-S-chips.json")
        val modes = mutableListOf<ChatComposer.Mode>()
        val chat = controller(id = "draft_new")
        modes += chat.screen.composer.mode
        chat.onChange = { modes += chat.screen.composer.mode }
        chat.load()
        assertEquals(HomeScreen.Phase.LOADING, chat.screen.phase)
        assertEquals("the wait has its limit", 1, timers.pending.size)
        source.set(listOf(step), id = "conv_new", answerable = setOf(step.id), flow = menu)
        source.push(ClomniChange.Started("draft_new", "conv_new"))
        assertEquals(HomeScreen.Phase.READY, chat.screen.phase)
        timers.fire()
        assertEquals(HomeScreen.Phase.READY, chat.screen.phase)
        assertTrue("never shown: $modes", modes.all { it == ChatComposer.Mode.Hidden })

        // The step never came: after the wait, the empty conversation and its field.
        source.flow = "null"
        val late = controller(id = "draft_late")
        late.load()
        assertEquals(ChatComposer.Mode.Hidden, late.screen.composer.mode)
        timers.fire()
        assertEquals(HomeScreen.Phase.READY, late.screen.phase)
        assertEquals(ChatComposer.Mode.Open, late.screen.composer.mode)

        // Offline the user may write at once; it waits in the queue.
        val offline = controller(id = "draft_offline")
        offline.isOffline = true
        offline.load()
        assertEquals(ChatComposer.Mode.Open, offline.screen.composer.mode)
    }

    /**
     * Operator, 2026-10-05: while the flow runs the conversation there is no field, between a choice and the next step
     * too; a handover brings it.
     */
    @Test
    fun theFlowKeepsTheComposerUntilAHandover() {
        val step = ChatFixture.message("10-example-level2-S-chips.json")
        source.set(listOf(step), answerable = setOf(step.id), flow = menu)
        val chat = controller()
        val modes = mutableListOf(chat.screen.composer.mode)
        chat.onChange = { modes += chat.screen.composer.mode }
        chat.load()
        assertEquals("bot", source.conversation("conv_5521")?.status?.wire)
        chat.tap("o_t", step.id)
        // The server has the choice; the next step has not come yet.
        source.outbox.clear()
        source.stored["conv_5521"] = listOf(step, ChatFixture.message("03-text-user.json", "seq" to 1_000))
        source.push(ClomniChange.Messages("conv_5521"))
        val next = ChatFixture.message("11-example-level3-U.json", "seq" to 1_001)
        source.set(source.stored.getValue("conv_5521") + next, answerable = setOf(next.id), flow = menu)
        source.push(ClomniChange.Messages("conv_5521"))
        assertTrue("never shown: $modes", modes.all { it == ChatComposer.Mode.Hidden })

        // Handed over to the team: the field comes (fading in as it rises, ChatScreenView).
        source.set(source.stored.getValue("conv_5521"))
        source.conversations["conv_5521"] = ChatFixture.conversation("queued")
        source.push(ClomniChange.Conversations)
        assertEquals(ChatComposer.Mode.Open, chat.screen.composer.mode)
    }

    /** The socket is down (a wrong ws_url on dev, a proxy): the open conversation asks every 5 s instead. */
    @Test
    fun withoutTheSocketTheConversationAsksEveryFiveSeconds() {
        source.set(listOf(ChatFixture.message("01-text-bot.json")))
        source.isLive = false
        val chat = controller()
        chat.load()
        chat.load()
        assertEquals("one timer however often it loads", listOf(5_000L), polls.delays)
        val loads = { source.calls.count { it == "load conv_5521" } }
        val before = loads()
        polls.fire()
        assertEquals("asked once more", before + 1, loads())
        assertEquals("and again in 5 s", 1, polls.pending.size)

        // Connected: the socket brings the messages, nothing is asked.
        source.isLive = true
        polls.fire()
        assertEquals(before + 1, loads())
        assertEquals(1, polls.pending.size)

        chat.stop()
        assertTrue("gone with the screen", polls.pending.isEmpty())
    }

    @Test
    fun theEngineIsAChatSource() {
        val source: ChatDataSource? = null as ai.clomni.messenger.core.ClomniEngine?
        assertNull(source)
    }
}
