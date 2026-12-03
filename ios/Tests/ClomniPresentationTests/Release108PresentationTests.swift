import Foundation
import XCTest
import ClomniProtocol
@testable import ClomniCore
@testable import ClomniPresentation

/// SDK 1.0.8 (contract A, B): the voice switch, and the rich text of news and answers. The same cases as Android's
/// Release108Test.
final class Release108PresentationTests: XCTestCase {
    private let now = Date(timeIntervalSince1970: 1_790_850_720)
    private let utc = TimeZone(identifier: "UTC")!

    private func text(_ runs: String...) -> [TextRun] { runs.map { TextRun($0) } }

    // MARK: - B: rich text

    func testALineIsABlock() {
        let markdown = """
        ## Yeni **zonalar**
        Bu həftədən 40 yeni zona işləyir.
        - Yasamal
        - Nərimanov

        1. Tətbiqi açın
        12. Zonanı seçin
        ![Xəritə](https://sdk.clomni.ai/v1/images/img_7Kq2?w=360)
        Sonra *ödəyin*.
        """
        XCTAssertEqual(RichText.parse(markdown), [
            .init(.heading([TextRun("Yeni "), TextRun("zonalar", bold: true)]), spaceAbove: 0),
            .init(.paragraph(text("Bu həftədən 40 yeni zona işləyir.")), spaceAbove: RichText.line),
            .init(.bullet(text("Yasamal")), spaceAbove: RichText.line),
            .init(.bullet(text("Nərimanov")), spaceAbove: RichText.list),
            .init(.numbered("1.", text("Tətbiqi açın")), spaceAbove: RichText.gap),
            .init(.numbered("12.", text("Zonanı seçin")), spaceAbove: RichText.list),
            .init(.picture(URL(string: "https://sdk.clomni.ai/v1/images/img_7Kq2?w=1080")!, alt: "Xəritə"),
                  spaceAbove: RichText.line),
            .init(.paragraph([TextRun("Sonra "), TextRun("ödəyin", italic: true), TextRun(".")]), spaceAbove: RichText.line),
        ])
    }

    func testAHeadingHasTheGapAboveItAndEmptyLinesAreOneGap() {
        let blocks = RichText.parse("\n\nBir\n## İki\n\n\n\nÜç\n\n")
        XCTAssertEqual(blocks.map(\.spaceAbove), [0, RichText.gap, RichText.gap])
    }

    func testUnknownSyntaxIsPlainText() {
        for line in ["### Üç", "#Bir", "##İki", "1.Bir", "1) Bir", "-Bir", "![](https://x.az/a.png) sonra",
                     "a ![b](https://x.az/a.png)"] {
            XCTAssertEqual(RichText.parse(line), [.init(.paragraph(LimitedMarkdown.parse(line)), spaceAbove: 0)], line)
        }
        XCTAssertEqual(RichText.parse("## \n- "), [.init(.paragraph(text("##")), spaceAbove: 0),
                                                    .init(.paragraph(text("-")), spaceAbove: RichText.line)],
                       "a marker with nothing after it is plain text")
    }

    func testPicturesAreHttpsOnlyAndOursAre1080Wide() {
        XCTAssertEqual(RichText.pictureURL("https://sdk.clomni.ai/v1/images/img_1")?.absoluteString,
                       "https://sdk.clomni.ai/v1/images/img_1?w=1080")
        XCTAssertEqual(RichText.pictureURL("https://sdk.clomni.ai/v1/images/img_1?w=48&format=webp")?.absoluteString,
                       "https://sdk.clomni.ai/v1/images/img_1?format=webp&w=1080")
        XCTAssertEqual(RichText.pictureURL("https://cdn.example.com/a.gif?w=10")?.absoluteString,
                       "https://cdn.example.com/a.gif?w=10", "another site's, as it is")
        XCTAssertEqual(RichText.pictureURL("https://example.com/images/logo.png")?.absoluteString,
                       "https://example.com/images/logo.png", "not our picture")
        XCTAssertNil(RichText.pictureURL("http://sdk.clomni.ai/v1/images/img_1"))
        XCTAssertNil(RichText.pictureURL("javascript:alert(1)"))
        XCTAssertNil(RichText.pictureURL("img_1"))
        XCTAssertEqual(RichText.parse("![a](http://example.com/a.png)"), [], "non-https is ignored")
        XCTAssertEqual(RichText.parse("  ![](https://example.com/a.png)  ").first?.block,
                       .picture(URL(string: "https://example.com/a.png")!, alt: ""))
    }

    func testAPictureTakesItsOwnRatioUpToOneAndAHalfItsWidth() {
        XCTAssertEqual(RichText.pictureRatio(width: nil, height: nil), 16.0 / 9.0, accuracy: 0.001)
        XCTAssertEqual(RichText.pictureRatio(width: 0, height: 280), 16.0 / 9.0, accuracy: 0.001)
        XCTAssertEqual(RichText.pictureRatio(width: 498, height: 280), 498.0 / 280.0, accuracy: 0.001, "the GIF of the report")
        XCTAssertEqual(RichText.pictureRatio(width: 500, height: 500), 1, accuracy: 0.001)
        XCTAssertEqual(RichText.pictureRatio(width: 100, height: 400), 1 / 1.5, accuracy: 0.001, "a tall one is cut at 1.5")
        XCTAssertEqual(RichText.pictureRatio(width: .infinity, height: 10), 16.0 / 9.0, accuracy: 0.001)
    }

    func testTheFaqSearchReadsThePlainText() {
        let answer = "## Kartla **ödəniş**\n![Terminal](https://sdk.clomni.ai/v1/images/img_9)\n1. Kartı seçin\n"
            + "- [Qaydalar](https://example.com)"
        XCTAssertEqual(RichText.plainText(answer), "Kartla ödəniş\nKartı seçin\nQaydalar")
        let entry = FaqScreen.Entry(FaqItem(id: "faq_1", question: "Necə ödəyim?", answer: answer))
        func finds(_ query: String) -> Bool {
            FaqScreen.folded(query).split(whereSeparator: \.isWhitespace).allSatisfy { entry.searchable.contains($0) }
        }
        XCTAssertTrue(finds("kartla"))
        XCTAssertTrue(finds("qaydalar seçin"))
        XCTAssertFalse(finds("terminal"), "a picture's description is not text")
        XCTAssertFalse(finds("img_9"), "nor its address")
        XCTAssertFalse(finds("##"), "nor a marker")
    }

    func testANewsItemAndAnAnswerCarryTheBlocksAndThePictureWord() {
        let faq = FaqItem(id: "faq_1", question: "Necə?", answer: "## Addımlar\n![](https://sdk.clomni.ai/v1/images/img_2)")
        let answer = NewsArticle(faq, strings: ClomniStrings(language: "az"))
        XCTAssertEqual(answer.blocks.map(\.block), [
            .heading(text("Addımlar")), .picture(URL(string: "https://sdk.clomni.ai/v1/images/img_2?w=1080")!, alt: ""),
        ])
        XCTAssertEqual(answer.pictureLabel, "Şəkil")
        XCTAssertEqual(NewsArticle(faq, strings: ClomniStrings(language: "en")).pictureLabel, "Image")
    }

    /// Fixture 120: the server's own example of every block, an ignored http picture and two lookalikes.
    func testTheFaqFixtureReadsAsBlocks() throws {
        let faq = try XCTUnwrap(ProtocolJSON.parseFaq(Fixture.data("120-faq-rich-text.json")))
        XCTAssertEqual(RichText.parse(faq[0].answer), [
            .init(.heading(text("Park qaydası")), spaceAbove: 0),
            .init(.paragraph(text("Skuteri səkidə, keçidə mane olmadan saxlayın.")), spaceAbove: RichText.line),
            .init(.numbered("1.", text("Tətbiqdə «Gedişi bitir» düyməsinə basın")), spaceAbove: RichText.gap),
            .init(.numbered("2.", text("Skuterin şəklini çəkin")), spaceAbove: RichText.list),
            .init(.numbered("3.", [TextRun("Kilidin", bold: true), TextRun(" bağlandığını yoxlayın")]), spaceAbove: RichText.list),
            .init(.picture(URL(string: "https://app.clomni.ai/v1/images/img_Park2026Example0001?w=1080")!, alt: "Park nümunəsi"),
                  spaceAbove: RichText.gap),
            .init(.paragraph([TextRun("Ətraflı: "), TextRun("qaydalar", link: URL(string: "https://example.com/parking"))]),
                  spaceAbove: RichText.gap),
        ])
        XCTAssertEqual(RichText.parse(faq[1].answer).map(\.block.kind), ["paragraph", "picture", "bullet", "bullet"])
        XCTAssertEqual(RichText.parse(faq[2].answer).map(\.block), [
            .picture(URL(string: "https://cdn.example.com/map.png")!, alt: "Xəritə"),
            .numbered("10.", text("Nömrə yazıldığı kimi göstərilir")),
            .paragraph(text("### Bu başlıq deyil, adi mətndir")),
        ], "another site's picture as it is, the http one left out, 10. a number, ### plain text")
        XCTAssertEqual(RichText.plainText(faq[0].answer),
                       "Park qaydası\nSkuteri səkidə, keçidə mane olmadan saxlayın.\nTətbiqdə «Gedişi bitir» düyməsinə basın\n"
                       + "Skuterin şəklini çəkin\nKilidin bağlandığını yoxlayın\nƏtraflı: qaydalar")
        // What a server gives an SDK before 1.0.8 (fixture 121) is plain text and links to this one: no pictures.
        let before = try XCTUnwrap(ProtocolJSON.parseFaq(Fixture.data("121-faq-rich-text-before-1.0.8.json")))
        XCTAssertFalse(before.flatMap { RichText.parse($0.answer) }.contains { ["picture", "heading"].contains($0.block.kind) })
    }

    /// Fixture 122: a news item's body, its picture ours at 1080 wide.
    func testTheNewsFixtureReadsAsBlocks() throws {
        let news = try XCTUnwrap(ProtocolJSON.parseNews(Fixture.data("122-news-rich-text.json"))?.first)
        let blocks = RichText.parse(try XCTUnwrap(news.bodyMarkdown)).map(\.block)
        XCTAssertEqual(blocks.map(\.kind), ["heading", "paragraph", "numbered", "numbered", "picture", "bullet", "bullet", "paragraph"])
        XCTAssertEqual(blocks[4], .picture(URL(string: "https://app.clomni.ai/v1/images/img_WinterZones2026x0003?w=1080")!,
                                           alt: "Yeni zonalar"))
        XCTAssertEqual(blocks[6], .bullet([TextRun("Abunəçilərə", italic: true), TextRun(" əlavə 10%")]))
    }

    // MARK: - A: the voice switch

    func testComposerVoiceOffTakesTheMicrophoneAway() throws {
        func composer(_ json: String?) -> ChatComposer {
            var snapshot = ChatSnapshot(config: json.map { ProtocolJSON.parseConfig(Data($0.utf8))! } ?? nil)
            snapshot.load = .loaded
            return ChatPresenter(strings: ClomniStrings(language: "az"), timeZone: utc, now: now).screen(snapshot).composer
        }
        XCTAssertFalse(composer(#"{"composer": {"attachments": true, "emoji": true, "voice": false}}"#).voice)
        XCTAssertTrue(composer(#"{"composer": {"voice": true}}"#).voice)
        XCTAssertTrue(composer(#"{"composer": {}}"#).voice, "absent: on, as before 1.0.8")
        XCTAssertTrue(composer(nil).voice, "no config yet")
        XCTAssertTrue(composer(#"{"composer": {"voice": false}}"#).showsAttach, "the attachments stay")
    }

    func testAVoiceMessageRefusedAsDisabledSaysWhyAndOffersNoRetry() {
        var voice = PendingMessage(conversationId: "conv_5521",
                                   message: ClientMessage(content: .attachment(uploadId: "", caption: nil),
                                                          voice: ClientMessage.Voice(durationMs: 3_000, waveform: [1, 2])),
                                   preview: nil, createdAt: now)
        voice.upload = PendingUpload(fileName: "voice-1.m4a", mime: "audio/mp4", size: 4_000, storedAs: "upload-3")
        voice.state = .failed
        voice.errorCode = "validation_failed"
        func status(_ pending: PendingMessage, _ language: String = "az") -> Bubble.Status? {
            var snapshot = ChatSnapshot(config: Fixture.exampleConfig, conversation: Fixture.conversation(status: "open"))
            snapshot.pending = [pending]
            snapshot.localFiles = [pending.id: URL(fileURLWithPath: "/tmp/upload-3")]
            snapshot.load = .loaded
            let screen = ChatPresenter(strings: ClomniStrings(language: language), timeZone: utc, now: now).screen(snapshot)
            let bubble = screen.items.compactMap { if case .bubble(let bubble) = $0 { return bubble }; return nil }.first
            guard case .voice? = bubble?.body else { XCTFail("not a voice bubble"); return nil }
            return bubble?.status
        }
        var refused = voice
        refused.fields = ["voice": "disabled"]
        XCTAssertEqual(status(refused), Bubble.Status(text: "Səsli mesaj göndərmək bu tətbiqdə bağlıdır", isFailure: true, retryId: nil))
        XCTAssertEqual(status(refused, "en")?.text, "Voice messages are turned off in this app")
        XCTAssertEqual(status(refused, "ru")?.text, "Голосовые сообщения в этом приложении отключены")
        var other = voice
        other.fields = ["file": "too_large"]
        XCTAssertEqual(status(other)?.retryId, voice.id, "another refusal: sent again on a tap")
    }

    /// A recording under way when the config turns voice off: the screen closes the recorder before the finger comes
    /// up, so lifting it sends nothing.
    func testARecordingUnderWayWhenVoiceGoesOffIsNotSent() {
        let time = FakeTime()
        let mic = FakeMic(time: time)
        let folder = temporaryFolder()
        var sent: [VoiceClip] = []
        let recorder = VoiceRecorderController(
            mic: mic, permission: { .granted }, askPermission: {},
            newFile: { folder.appendingPathComponent("voice-1.m4a") },
            scheduler: time, now: { time.now }, maxMs: 300_000, send: { sent.append($0) })
        recorder.press()
        time.advance(2_000)
        recorder.close()
        recorder.release()
        recorder.sendNow()
        time.advance(1_000)
        XCTAssertEqual(sent, [])
        XCTAssertEqual(recorder.state, .idle)
        XCTAssertEqual(mic.cancels, 1)
    }
}

private extension RichText.Block {
    var kind: String {
        switch self {
        case .paragraph: return "paragraph"
        case .heading: return "heading"
        case .bullet: return "bullet"
        case .numbered: return "numbered"
        case .picture: return "picture"
        }
    }
}
