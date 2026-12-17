package ai.clomni.messenger.presentation

import ai.clomni.messenger.presentation.RichText.Block
import ai.clomni.messenger.presentation.RichText.Placed
import ai.clomni.messenger.presentation.VoiceRecording.Permission
import ai.clomni.messenger.protocol.ClientMessage
import ai.clomni.messenger.protocol.FaqItem
import ai.clomni.messenger.protocol.Message
import ai.clomni.messenger.protocol.MessageContent
import ai.clomni.messenger.protocol.ProtocolFiles
import ai.clomni.messenger.protocol.ProtocolJson
import ai.clomni.messenger.store.PendingMessage
import ai.clomni.messenger.store.PendingUpload
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.TimeZone

/** SDK 1.0.8 (contracts A, B, L): the voice switch, the rich text of news and answers, and the location in a conversation. The same cases as iOS. */
class Release108Test {
    @get:Rule
    val folder = TemporaryFolder()

    private val now = 1_790_850_720_000L

    private fun text(vararg runs: String) = runs.map { TextRun(it) }

    // B: rich text

    @Test
    fun aLineIsABlock() {
        val markdown = """
            ## Yeni **zonalar**
            Bu həftədən 40 yeni zona işləyir.
            - Yasamal
            - Nərimanov

            1. Tətbiqi açın
            12. Zonanı seçin
            ![Xəritə](https://sdk.clomni.ai/v1/images/img_7Kq2?w=360)
            Sonra *ödəyin*.
        """.trimIndent()
        assertEquals(
            listOf(
                Placed(Block.Heading(listOf(TextRun("Yeni "), TextRun("zonalar", bold = true))), 0),
                Placed(Block.Paragraph(text("Bu həftədən 40 yeni zona işləyir.")), RichText.LINE),
                Placed(Block.Bullet(text("Yasamal")), RichText.LINE),
                Placed(Block.Bullet(text("Nərimanov")), RichText.LIST),
                Placed(Block.Numbered("1.", text("Tətbiqi açın")), RichText.GAP),
                Placed(Block.Numbered("12.", text("Zonanı seçin")), RichText.LIST),
                Placed(Block.Picture("https://sdk.clomni.ai/v1/images/img_7Kq2?w=1080", "Xəritə"), RichText.LINE),
                Placed(Block.Paragraph(listOf(TextRun("Sonra "), TextRun("ödəyin", italic = true), TextRun("."))), RichText.LINE),
            ),
            RichText.parse(markdown),
        )
    }

    @Test
    fun aHeadingHasTheGapAboveItAndEmptyLinesAreOneGap() {
        val blocks = RichText.parse("\n\nBir\n## İki\n\n\n\nÜç\n\n")
        assertEquals(listOf(0, RichText.GAP, RichText.GAP), blocks.map { it.spaceAbove })
        assertEquals(3, blocks.size)
    }

    @Test
    fun unknownSyntaxIsPlainText() {
        for (line in listOf("### Üç", "#Bir", "##İki", "1.Bir", "1) Bir", "-Bir", "![](https://x.az/a.png) sonra", "a ![b](https://x.az/a.png)")) {
            assertEquals(line, listOf(Placed(Block.Paragraph(LimitedMarkdown.parse(line)), 0)), RichText.parse(line))
        }
        assertEquals(
            "a marker with nothing after it is plain text",
            listOf(Placed(Block.Paragraph(text("##")), 0), Placed(Block.Paragraph(text("-")), RichText.LINE)),
            RichText.parse("## \n- "),
        )
    }

    @Test
    fun picturesAreHttpsOnlyAndOursAre1080Wide() {
        assertEquals("https://sdk.clomni.ai/v1/images/img_1?w=1080", RichText.pictureUrl("https://sdk.clomni.ai/v1/images/img_1"))
        assertEquals(
            "https://sdk.clomni.ai/v1/images/img_1?format=webp&w=1080",
            RichText.pictureUrl("https://sdk.clomni.ai/v1/images/img_1?w=48&format=webp"),
        )
        assertEquals("another site's, as it is", "https://cdn.example.com/a.gif?w=10", RichText.pictureUrl("https://cdn.example.com/a.gif?w=10"))
        assertEquals("not our picture", "https://example.com/images/logo.png", RichText.pictureUrl("https://example.com/images/logo.png"))
        assertNull(RichText.pictureUrl("http://sdk.clomni.ai/v1/images/img_1"))
        assertNull(RichText.pictureUrl("javascript:alert(1)"))
        assertNull(RichText.pictureUrl("img_1"))
        assertEquals("non-https is ignored", emptyList<Placed>(), RichText.parse("![a](http://example.com/a.png)"))
        assertEquals(Block.Picture("https://example.com/a.png", ""), RichText.parse("  ![](https://example.com/a.png)  ").single().block)
    }

    @Test
    fun aPictureTakesItsOwnRatioUpToOneAndAHalfItsWidth() {
        assertEquals(16f / 9f, RichText.pictureRatio(null, null), 0.001f)
        assertEquals(16f / 9f, RichText.pictureRatio(0f, 280f), 0.001f)
        assertEquals("the GIF of the report", 498f / 280f, RichText.pictureRatio(498f, 280f), 0.001f)
        assertEquals(1f, RichText.pictureRatio(500f, 500f), 0.001f)
        assertEquals("a tall one is cut at 1.5", 1f / 1.5f, RichText.pictureRatio(100f, 400f), 0.001f)
        assertEquals(16f / 9f, RichText.pictureRatio(Float.POSITIVE_INFINITY, 10f), 0.001f)
    }

    @Test
    fun theFaqSearchReadsThePlainText() {
        val answer = "## Kartla **ödəniş**\n![Terminal](https://sdk.clomni.ai/v1/images/img_9)\n1. Kartı seçin\n- [Qaydalar](https://example.com)"
        assertEquals("Kartla ödəniş\nKartı seçin\nQaydalar", RichText.plainText(answer))
        val item = FaqItem("faq_1", "Necə ödəyim?", answer, null)
        assertTrue(HomePresenter.matches(item, "kartla"))
        assertTrue(HomePresenter.matches(item, "qaydalar seçin"))
        assertFalse("a picture's description is not text", HomePresenter.matches(item, "terminal"))
        assertFalse("nor its address", HomePresenter.matches(item, "img_9"))
        assertFalse("nor a marker", HomePresenter.matches(item, "##"))
    }

    @Test
    fun aNewsItemAndAnAnswerCarryTheBlocksAndThePictureWord() {
        val faq = FaqItem("faq_1", "Necə?", "## Addımlar\n![](https://sdk.clomni.ai/v1/images/img_2)", null)
        val screen = HomePresenter(ClomniStrings("az"), TimeZone.getTimeZone("UTC"), now)
            .faqItem(MessengerSnapshot(faq = listOf(faq)), "faq_1")!!
        assertEquals(listOf(Block.Heading(text("Addımlar")), Block.Picture("https://sdk.clomni.ai/v1/images/img_2?w=1080", "")), screen.blocks.map { it.block })
        assertEquals("Şəkil", screen.pictureLabel)
        assertEquals("Image", HomePresenter(ClomniStrings("en"), TimeZone.getTimeZone("UTC"), now).faqItem(MessengerSnapshot(faq = listOf(faq)), "faq_1")!!.pictureLabel)
    }

    /** Fixture 120: the server's own example of every block, an ignored http picture and two lookalikes. */
    @Test
    fun theFaqFixtureReadsAsBlocks() {
        val faq = ProtocolJson().parseFaq(ProtocolFiles.read("fixtures/120-faq-rich-text.json"))!!
        assertEquals(
            listOf(
                Placed(Block.Heading(text("Park qaydası")), 0),
                Placed(Block.Paragraph(text("Skuteri səkidə, keçidə mane olmadan saxlayın.")), RichText.LINE),
                Placed(Block.Numbered("1.", text("Tətbiqdə «Gedişi bitir» düyməsinə basın")), RichText.GAP),
                Placed(Block.Numbered("2.", text("Skuterin şəklini çəkin")), RichText.LIST),
                Placed(Block.Numbered("3.", listOf(TextRun("Kilidin", bold = true), TextRun(" bağlandığını yoxlayın"))), RichText.LIST),
                Placed(Block.Picture("https://app.clomni.ai/v1/images/img_Park2026Example0001?w=1080", "Park nümunəsi"), RichText.GAP),
                Placed(Block.Paragraph(listOf(TextRun("Ətraflı: "), TextRun("qaydalar", link = "https://example.com/parking"))), RichText.GAP),
            ),
            RichText.parse(faq[0].answer),
        )
        assertEquals(
            listOf(Block.Paragraph::class, Block.Picture::class, Block.Bullet::class, Block.Bullet::class),
            RichText.parse(faq[1].answer).map { it.block::class },
        )
        assertEquals(
            "another site's picture as it is, the http one left out, 10. a number, ### plain text",
            listOf(
                Block.Picture("https://cdn.example.com/map.png", "Xəritə"),
                Block.Numbered("10.", text("Nömrə yazıldığı kimi göstərilir")),
                Block.Paragraph(text("### Bu başlıq deyil, adi mətndir")),
            ),
            RichText.parse(faq[2].answer).map { it.block },
        )
        assertEquals(
            "Park qaydası\nSkuteri səkidə, keçidə mane olmadan saxlayın.\nTətbiqdə «Gedişi bitir» düyməsinə basın\n" +
                "Skuterin şəklini çəkin\nKilidin bağlandığını yoxlayın\nƏtraflı: qaydalar",
            RichText.plainText(faq[0].answer),
        )
        // What a server gives an SDK before 1.0.8 (fixture 121) is plain text and links to this one: no pictures.
        val before = ProtocolJson().parseFaq(ProtocolFiles.read("fixtures/121-faq-rich-text-before-1.0.8.json"))!!
        assertTrue(before.flatMap { RichText.parse(it.answer) }.none { it.block is Block.Picture || it.block is Block.Heading })
    }

    /** Fixture 122: a news item's body, its picture ours at 1080 wide. */
    @Test
    fun theNewsFixtureReadsAsBlocks() {
        val news = ProtocolJson().parseNews(ProtocolFiles.read("fixtures/122-news-rich-text.json"))!!.single()
        val blocks = RichText.parse(news.bodyMarkdown!!).map { it.block }
        assertEquals(
            listOf(
                Block.Heading::class, Block.Paragraph::class, Block.Numbered::class, Block.Numbered::class, Block.Picture::class,
                Block.Bullet::class, Block.Bullet::class, Block.Paragraph::class,
            ),
            blocks.map { it::class },
        )
        assertEquals(Block.Picture("https://app.clomni.ai/v1/images/img_WinterZones2026x0003?w=1080", "Yeni zonalar"), blocks[4])
        assertEquals(listOf(TextRun("Abunəçilərə", italic = true), TextRun(" əlavə 10%")), (blocks[6] as Block.Bullet).runs)
    }

    // A: the voice switch

    @Test
    fun composerVoiceOffTakesTheMicrophoneAway() {
        fun composer(voice: Boolean?) = ChatPresenter(ClomniStrings("az"), TimeZone.getTimeZone("UTC"), now).screen(
            ChatSnapshot(
                config = Fixture.exampleConfig.let { config -> voice?.let { config.copy(composer = config.composer.copy(voice = it)) } ?: config },
                load = MessengerSnapshot.Load.LOADED,
            ),
        ).composer
        assertFalse(composer(false).voice)
        assertTrue(composer(true).voice)
        assertTrue("the example config says nothing: on, as before 1.0.8", composer(null).voice)
        assertTrue("no config yet", ChatPresenter(ClomniStrings("az"), TimeZone.getTimeZone("UTC"), now).screen(ChatSnapshot()).composer.voice)
        assertTrue("the attachments stay", composer(false).showsAttach)
    }

    @Test
    fun aVoiceMessageRefusedAsDisabledSaysWhyAndOffersNoRetry() {
        val voice = PendingMessage(
            "conv_5521",
            ClientMessage.Attachment(uploadId = "", caption = null, durationMs = 3_000, waveform = listOf(1, 2)),
            null,
            now,
            upload = PendingUpload("voice.m4a", "audio/mp4", 4_000, "voice.m4a"),
        )
        val recording = folder.newFile("voice.m4a")
        fun status(failed: PendingMessage, language: String = "az") = ChatPresenter(ClomniStrings(language), TimeZone.getTimeZone("UTC"), now)
            .screen(
                ChatSnapshot(
                    config = Fixture.exampleConfig,
                    conversation = ChatFixture.conversation("open"),
                    pending = listOf(failed),
                    localFiles = mapOf(failed.id to recording),
                    load = MessengerSnapshot.Load.LOADED,
                ),
            )
            .items.filterIsInstance<ChatItem.BubbleItem>().single().bubble.also { assertTrue(it.body is Bubble.VoiceBody) }.status
        val refused = voice.copy(state = PendingMessage.State.FAILED, errorCode = "validation_failed", fields = mapOf("voice" to "disabled"))
        assertEquals(Bubble.Status("Səsli mesaj göndərmək bu tətbiqdə bağlıdır", isFailure = true, retryId = null), status(refused))
        assertEquals("Voice messages are turned off in this app", status(refused, "en")?.text)
        assertEquals("Голосовые сообщения в этом приложении отключены", status(refused, "ru")?.text)
        val other = voice.copy(state = PendingMessage.State.FAILED, errorCode = "validation_failed", fields = mapOf("file" to "too_large"))
        assertEquals("another refusal: sent again on a tap", voice.id, status(other)?.retryId)
    }

    // L: the location

    private fun presenter(language: String = "az") = ChatPresenter(ClomniStrings(language), TimeZone.getTimeZone("UTC"), now)

    private fun bubbles(messages: List<Message> = emptyList(), pending: List<PendingMessage> = emptyList(), language: String = "az") =
        presenter(language).screen(
            ChatSnapshot(
                config = Fixture.exampleConfig,
                conversation = ChatFixture.conversation("open"),
                messages = messages,
                pending = pending,
                load = MessengerSnapshot.Load.LOADED,
            ),
        ).items.filterIsInstance<ChatItem.BubbleItem>().map { it.bubble }

    @Test
    fun onlyThePanelOffersTheLocation() {
        fun composer(location: Boolean) = presenter().screen(
            ChatSnapshot(config = Fixture.exampleConfig.let { it.copy(composer = it.composer.copy(location = location)) }, load = MessengerSnapshot.Load.LOADED),
        ).composer
        assertTrue(composer(true).location)
        assertFalse(composer(false).location)
        assertFalse("no config yet", presenter().screen(ChatSnapshot()).composer.location)
    }

    @Test
    fun aLocationInTheConversation() {
        val own = ChatFixture.message("126-location-user.json")
        val theirs = ChatFixture.message("127-location-operator.json")
        val (mine, place) = bubbles(listOf(own, theirs))
        assertEquals(Bubble.LocationBody(40.37215, 49.8432, 12, "Məkanım", (own.content as MessageContent.Location).mapUrl), mine.body)
        assertEquals(Bubble.LocationBody(40.3777, 49.892, null, "Mərkəz ofis", (theirs.content as MessageContent.Location).mapUrl), place.body)
        assertEquals("«Kopyala» gives the numbers a map's search takes", "40.37215, 49.8432", mine.copyText)
        assertTrue("like any message: reply and, the user's own, delete", mine.deletable && mine.replyable && place.replyable && !place.deletable)
        assertTrue(mine.accessibilityLabel, "Məkanım, Dəqiqlik təxminən 12 metr" in mine.accessibilityLabel)
        assertTrue(place.accessibilityLabel, "Mərkəz ofis" in place.accessibilityLabel)
        assertEquals("the place an operator sends can answer the user's", "Məkan", place.quote?.excerpt)
        assertEquals("Моё местоположение", (bubbles(listOf(own), language = "ru").single().body as Bubble.LocationBody).word)
        val unnamed = own.copy(sender = theirs.sender)
        assertEquals("an operator's place without a name", "Location", (bubbles(listOf(unnamed), language = "en").single().body as Bubble.LocationBody).word)
    }

    @Test
    fun aLocationOnItsWayAndRefused() {
        val entry = PendingMessage("conv_5521", ClientMessage.Location(40.37215, 49.8432, 12, "2026-12-17T11:03:05Z", false), null, now)
        val waiting = bubbles(pending = listOf(entry)).single()
        assertEquals(Bubble.LocationBody(40.37215, 49.8432, 12, "Məkanım", null), waiting.body)
        assertTrue(waiting.deletable)
        val refused = entry.copy(state = PendingMessage.State.FAILED, errorCode = "validation_failed", fields = mapOf("location" to "disabled"))
        assertEquals(
            Bubble.Status("Məkan göndərmək bu tətbiqdə bağlıdır", isFailure = true, retryId = null),
            bubbles(pending = listOf(refused)).single().status,
        )
        assertEquals("Sending a location is turned off in this app", bubbles(pending = listOf(refused), language = "en").single().status?.text)
        val other = entry.copy(state = PendingMessage.State.FAILED, errorCode = "validation_failed", fields = mapOf("location" to "invalid"))
        assertEquals("another refusal: sent again on a tap", entry.id, bubbles(pending = listOf(other)).single().status?.retryId)
    }

    // R: the bot or the AI asks for the location

    private val asks = ChatFixture.message(
        "01-text-bot.json",
        "id" to "msg_ask",
        "seq" to 40,
        "type" to "location_request",
        "content" to mapOf("text" to "Skuteri tapmaq üçün olduğunuz yeri göndərin."),
        "fallback_text" to "Skuteri tapmaq üçün olduğunuz yeri göndərin.",
    )

    private fun asked(
        vararg after: Message,
        pending: List<PendingMessage> = emptyList(),
        location: Boolean = true,
        status: String = "bot",
        flow: String = "null",
        language: String = "az",
    ) = presenter(language).screen(
        ChatSnapshot(
            config = Fixture.exampleConfig.let { it.copy(composer = it.composer.copy(location = location)) },
            conversation = ChatFixture.conversation(status, flow = flow),
            messages = listOf(asks) + after,
            pending = pending,
            load = MessengerSnapshot.Load.LOADED,
        ),
    )

    private fun ChatScreen.ask() = items.filterIsInstance<ChatItem.LocationAskItem>().singleOrNull()

    @Test
    fun theQuestionIsATextWithAButton() {
        val screen = asked()
        val at = screen.items.indexOfFirst { it is ChatItem.LocationAskItem }
        val bubble = (screen.items[at - 1] as ChatItem.BubbleItem).bubble
        assertEquals("Skuteri tapmaq üçün olduğunuz yeri göndərin.", (bubble.body as Bubble.TextBody).runs.joinToString("") { it.text })
        assertTrue(bubble.accessibilityLabel, bubble.accessibilityLabel.endsWith("Skuteri tapmaq üçün olduğunuz yeri göndərin."))
        assertEquals("Skuteri tapmaq üçün olduğunuz yeri göndərin.", bubble.copyText)
        assertEquals(ChatItem.LocationAskItem("msg_ask", "Məkanımı göndər"), screen.ask())
        assertEquals("Send my location", asked(language = "en").ask()?.title)
        assertEquals("Отправить моё местоположение", asked(language = "ru").ask()?.title)
    }

    @Test
    fun theButtonGoesOnceTheUserHasSentAnything() {
        val operator = ChatFixture.message("02-text-operator-markdown.json", "seq" to 41)
        assertEquals("an answer from our side leaves it", "msg_ask", asked(operator).ask()?.messageId)
        assertEquals("only the newest question has one", "msg_again", asked(asks.copy(id = "msg_again", seq = 42)).ask()?.messageId)
        assertEquals("a text will do", null, asked(ChatFixture.message("03-text-user.json", "seq" to 41)).ask())
        assertEquals(null, asked(ChatFixture.message("126-location-user.json", "seq" to 41)).ask())
        fun waiting(at: Long, state: PendingMessage.State) =
            listOf(PendingMessage("conv_5521", ClientMessage.Location(40.37, 49.84, 12, null, false), null, at, state = state))
        assertEquals("on its way", null, asked(pending = waiting(asks.createdAt + 1, PendingMessage.State.SENDING)).ask())
        assertEquals("sent and failed", null, asked(pending = waiting(asks.createdAt + 1, PendingMessage.State.FAILED)).ask())
        assertEquals("failed before the question", "msg_ask", asked(pending = waiting(asks.createdAt - 1, PendingMessage.State.FAILED)).ask()?.messageId)
    }

    @Test
    fun withoutAWayToSendThereIsNoButton() {
        assertEquals("the panel has it off", null, asked(location = false).ask())
        assertEquals("closed", null, asked(status = "closed").ask())
        val over = """{"active":false,"awaiting":null,"input_disabled":true}"""
        assertEquals("the flow took the field away for good", null, asked(flow = over).ask())
        val waits = """{"active":true,"awaiting":"text","input_disabled":false}"""
        assertEquals("a flow waits for it", "msg_ask", asked(flow = waits).ask()?.messageId)
        val undeclared = asked().withoutLocationAsk()
        assertEquals("the app declares no permission: the words alone", null, undeclared.ask())
        assertEquals(asked().items.size - 1, undeclared.items.size)
        val off = asked(location = false)
        assertTrue("nothing to leave out: the same screen", off === off.withoutLocationAsk())
    }

    /** The list says what it is, not the web address in the fallback text. */
    @Test
    fun theListNamesALocation() {
        fun preview(fixture: String) = HomePresenter(ClomniStrings("az"), TimeZone.getTimeZone("UTC"), now).messages(
            MessengerSnapshot(
                config = Fixture.exampleConfig,
                conversations = listOf(Fixture.conversation("conv_1", fixture)),
                conversationsLoad = MessengerSnapshot.Load.LOADED,
            ),
        ).rows.single().preview
        assertEquals("Məkanım", preview("126-location-user.json"))
        assertEquals("Mərkəz ofis", preview("127-location-operator.json"))
    }

    /** The SDK carries every text of protocol/strings.json that 1.0.8 brought, letter for letter. */
    @Test
    fun theTextsAreTheProtocols() {
        val table = ProtocolFiles.json("strings.json").jsonObject
        for (language in listOf("az", "en", "ru")) {
            val texts = table.getValue(language).jsonObject
            val strings = ClomniStrings(language)
            for (key in ClomniStrings.Key.entries.filter { it.wire.startsWith("location_") || it.wire == "voice_disabled" }) {
                if (key.wire !in texts && key == ClomniStrings.Key.LOCATION_ASK) continue
                assertEquals("$language ${key.wire}", texts.getValue(key.wire).jsonPrimitive.content, strings[key])
            }
        }
        assertEquals(13, ClomniStrings.Key.entries.count { it.wire.startsWith("location_") })
        assertEquals("Точность примерно 12 м", ClomniStrings("ru").format(ClomniStrings.Key.LOCATION_ACCURACY, 12))
    }

    /**
     * A recording under way when the config turns voice off: the recorder is closed (the screen drops it) before the
     * finger comes up, so lifting it sends nothing.
     */
    @Test
    fun aRecordingUnderWayWhenVoiceGoesOffIsNotSent() {
        val time = FakeTime()
        val mic = FakeMic(time)
        val sent = mutableListOf<VoiceClip>()
        var files = 0
        val recorder = VoiceRecorderController(
            mic = mic,
            permission = { Permission.GRANTED },
            askPermission = {},
            newFile = { File(folder.root, "voice-${files++}.m4a") },
            scheduler = time,
            now = { time.now },
            maxMs = 300_000,
            send = { sent += it },
        )
        recorder.press()
        time.advance(2_000)
        recorder.close()
        recorder.release()
        recorder.send()
        time.advance(1_000)
        assertEquals(emptyList<VoiceClip>(), sent)
        assertEquals(VoiceRecording.State.Idle, recorder.state)
        assertEquals(1, mic.cancels)
    }
}
