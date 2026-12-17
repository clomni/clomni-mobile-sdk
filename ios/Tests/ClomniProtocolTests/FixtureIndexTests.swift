import Foundation
import XCTest
@testable import ClomniProtocol

/// Every file of protocol/fixtures and protocol/examples/brief goes through the parser its index names, the way the
/// server's validator (protocol/scripts/validate.mjs) checks them against the schemas.
final class FixtureIndexTests: ProtocolTestCase {
    private static let contentTypes: Set = ["text", "quick_replies", "image", "file", "audio", "form", "system", "card", "rating",
                                            "location", "location_request", "deleted"]
    private static let events: Set = ["ready", "message.created", "message.updated", "typing", "read",
                                      "conversation.updated", "unread.changed", "config.changed"]

    func testEveryFileIsListedInItsIndex() throws {
        for folder in Fixtures.folders {
            let directory = Fixtures.protocolDir.appendingPathComponent(folder)
            let files = Set(try FileManager.default.contentsOfDirectory(atPath: directory.path)
                .filter { $0.hasSuffix(".json") && $0 != "index.json" })
            let listed = Set(try Fixtures.entries(folder).map(\.file))
            XCTAssertFalse(files.isEmpty, "\(folder) has no files")
            for file in files.subtracting(listed).sorted() {
                XCTFail("\(folder)/\(file) is not listed in index.json, so nothing would check it")
            }
            for file in listed.subtracting(files).sorted() {
                XCTFail("\(folder)/index.json lists \(file), which does not exist")
            }
        }
    }

    func testEveryEntryParsesByItsSchema() throws {
        var checked = 0
        for folder in Fixtures.folders {
            for entry in try Fixtures.entries(folder) {
                let data = try Fixtures.data(entry.file, in: folder)
                let raw = try Fixtures.json(entry.file, in: folder)
                try check(entry, data: data, raw: raw, label: "\(folder)/\(entry.file)")
                checked += 1
            }
        }
        XCTAssertGreaterThan(checked, 0)
    }

    /// A valid entry must come out as the type its JSON names; an invalid one only has to be survived (what each one
    /// turns into is pinned in InvalidFixtureTests).
    private func check(_ entry: Fixtures.Entry, data: Data, raw: JSONValue, label: String) throws {
        let parts = entry.schema.components(separatedBy: "#/$defs/")
        switch (parts[0], parts.count == 2 ? parts[1] : nil) {
        case ("message.json", nil):
            let message = ProtocolJSON.parseMessage(data)
            guard entry.isValid else { return }
            let parsed = try XCTUnwrap(message, label)
            let type = try XCTUnwrap(raw["type"]?.stringValue)
            XCTAssertEqual(parsed.type, type, label)
            XCTAssertEqual(parsed.content.kind, Self.contentTypes.contains(type) ? type : "unknown", label)
            XCTAssertEqual(parsed.id, raw["id"]?.stringValue, label)
            XCTAssertEqual(parsed.seq, raw["seq"]?.intValue, label)
            XCTAssertEqual(parsed.fallbackText, raw["fallback_text"]?.stringValue, label)
        case ("message.json", let definition?):
            // A content object on its own (brief 8 · 5.2), parsed as the type its definition is named after.
            let content = MessageContent(type: definition, json: raw)
            if entry.isValid { XCTAssertEqual(content.kind, definition, label) }
        case ("event.json", nil):
            let event = ProtocolJSON.parseEvent(data)
            guard entry.isValid else { return }
            let parsed = try XCTUnwrap(event, label)
            let name = try XCTUnwrap(raw["event"]?.stringValue)
            XCTAssertEqual(parsed.event, name, label)
            XCTAssertEqual(parsed.data.kind, Self.events.contains(name) ? name : "unknown", label)
        case ("config.json", nil):
            let config = ProtocolJSON.parseConfig(data)
            if entry.isValid { XCTAssertNotNil(config, label) }
        case ("conversation-start.json", nil):
            // A body the SDK sends (ApiClient.createConversation, tested there): opened_from and a client_id of 1 to
            // 64 characters, as the SDK builds it.
            let body = ProtocolJSON.decode(data)?.objectValue
            XCTAssertNotNil(body, label)
            let clientId = body?["client_id"]?.stringValue
            let fits = Set(body?.keys.map { $0 } ?? []).isSubset(of: ["opened_from", "client_id"])
                && (body?["client_id"] == nil || clientId.map { (1...64).contains($0.count) } == true)
            XCTAssertEqual(fits, entry.isValid, label)
        case ("realtime-client.json", nil):
            // What the app may send on the socket: pong (RealtimeClient answers every ping, RealtimeTests), and
            // typing, which this SDK sends over REST instead. Anything else is not the app's to send.
            let frame = ProtocolJSON.decode(data)?.objectValue
            let event = frame?["event"]?.stringValue
            let typing = frame?["data"]?.objectValue
            let fits = event == "pong"
                || event == "typing" && typing?["conversation_id"]?.stringValue?.hasPrefix("conv_") == true
                && ["on", "off"].contains(typing?["state"]?.stringValue ?? "")
            XCTAssertEqual(fits, entry.isValid, label)
        case ("news.json", nil):
            let news = ProtocolJSON.parseNews(data)
            XCTAssertNotNil(news, label)
            if entry.isValid { XCTAssertEqual(news?.count, ProtocolJSON.decode(data)?["items"]?.arrayValue?.count, label) }
        case ("faq.json", nil):
            // An invalid question is left out, the rest stay.
            let faq = ProtocolJSON.parseFaq(data)
            XCTAssertNotNil(faq, label)
            if entry.isValid { XCTAssertEqual(faq?.count, ProtocolJSON.decode(data)?["items"]?.arrayValue?.count, label) }
        case ("conversation-list.json", nil):
            // GET /conversations (1.0.7b § 5.4): the conversation to resume only when it is a conversation's id.
            let page = ProtocolJSON.parseConversationPage(data)
            XCTAssertNotNil(page, label)
            XCTAssertEqual(page?.resumeConversationId != nil, entry.isValid, label)
        case ("appearance.json", nil):
            // The panel's document; the SDK reads only what the server makes of it, config.json.
            XCTAssertNotNil(ProtocolJSON.decode(data), label)
        case ("push.json", nil):
            let push = ProtocolJSON.parsePush(data)
            if entry.isValid { XCTAssertNotNil(push, label) }
        case ("client-message.json", nil):
            let message = ProtocolJSON.parseClientMessage(data)
            guard entry.isValid else { return }
            let parsed = try XCTUnwrap(message, label)
            // A null is the same as nothing there: the SDK leaves out what it does not know.
            XCTAssertEqual(ProtocolJSON.decode(ProtocolJSON.encode(parsed))?.withoutNulls, raw.withoutNulls,
                           "\(label) changes on a round trip")
        default:
            XCTFail("\(label): no parser for schema \(entry.schema)")
        }
    }
}

/// What each `"valid": false` fixture turns into: never a crash, and never a silently wrong message.
final class InvalidFixtureTests: ProtocolTestCase {
    func testQuickRepliesWithoutButtonsFallsBackToItsText() throws {
        let message = try Fixtures.message("90-invalid-quick-replies-empty.json")
        guard case .unknown(type: "quick_replies", raw: _) = message.content else {
            return XCTFail("expected unknown content, got \(message.content)")
        }
        XCTAssertEqual(message.fallbackText, "Seçin")
        XCTAssertTrue(log.contains("msg_x90: quick_replies.buttons: expected at least one item"), "\(log.lines)")
    }

    func testMessageWithoutSeqIsDropped() throws {
        XCTAssertNil(ProtocolJSON.parseMessage(try Fixtures.data("91-invalid-missing-seq.json")))
        XCTAssertTrue(log.contains("message.seq: expected an integer"), "\(log.lines)")
    }

    func testOverlongPushBodyIsKeptForTheNotificationToCut() throws {
        let push = try XCTUnwrap(ProtocolJSON.parsePush(try Fixtures.data("92-invalid-push-body-too-long.json")))
        XCTAssertEqual(push.body.count, 181)
    }

    func testEmptyClientTextReadsBack() throws {
        // The composer never sends one; reading it back must still not fail.
        let message = try XCTUnwrap(ProtocolJSON.parseClientMessage(try Fixtures.data("93-invalid-client-text-empty.json")))
        XCTAssertEqual(message.content, .text(""))
    }

    func testSelectWithoutOptionsFallsBack() throws {
        let content = MessageContent(type: "form", json: try Fixtures.json("94-invalid-select-without-options.json"))
        XCTAssertEqual(content.kind, "unknown")
        XCTAssertTrue(log.contains("form.fields[0].options: expected an array"), "\(log.lines)")
    }

    func testUnsupportedLanguageStillShows() throws {
        XCTAssertEqual(try Fixtures.message("95-invalid-lang.json").lang, "de")
    }

    func testInvalidBrandColorTakesTheDefault() throws {
        let config = try XCTUnwrap(ProtocolJSON.parseConfig(try Fixtures.data("96-invalid-config-color.json")))
        XCTAssertEqual(config.brand.primaryColor, MessengerConfig.Brand.defaultPrimaryColor)
    }

    func testReadyWithoutDataIsIgnored() throws {
        let event = try Fixtures.event("97-invalid-event-ready-without-data.json")
        XCTAssertEqual(event.data, .unknown(name: "ready"))
        XCTAssertTrue(log.contains("ready: ready.data: expected an object; event ignored"), "\(log.lines)")
    }

    func testVoiceWithAWaveformOutOfRangePlaysWithPlainBars() throws {
        let message = try Fixtures.message("103-invalid-audio-waveform-level.json")
        guard case .audio(let audio) = message.content else { return XCTFail("expected audio, got \(message.content)") }
        XCTAssertNil(audio.waveform)
        XCTAssertEqual(audio.durationMs, 8_000)
        XCTAssertTrue(log.contains("msg_f103: audio.waveform: expected 1–128 levels of 0–100"), "\(log.lines)")
    }

    func testAnFaqQuestionWithAnEmptyAnswerIsLeftOut() throws {
        XCTAssertEqual(ProtocolJSON.parseFaq(try Fixtures.data("112-invalid-faq-empty-answer.json")), [])
        XCTAssertTrue(log.contains("faq item left out: faq.items[0]: an empty question or answer"), "\(log.lines)")
    }

    func testNewsOnHomeOutOfRangeTakesTheDefault() throws {
        let config = try XCTUnwrap(ProtocolJSON.parseConfig(try Fixtures.data("113-invalid-config-news-on-home.json")))
        XCTAssertEqual(config.home.newsOnHome, 2)
        XCTAssertTrue(config.home.tabBar)
    }

    func testADeletedMessageShowsNothingOfWhatCameWithIt() throws {
        let withText = try Fixtures.message("114-invalid-deleted-with-text.json")
        XCTAssertEqual(withText.content, .deleted, "the text is not shown")
        let withQuote = try Fixtures.message("115-invalid-deleted-with-reply-to.json")
        XCTAssertEqual(withQuote.content, .deleted)
        XCTAssertNil(withQuote.replyTo, "nor the quote")
    }

    func testALocationOffTheGlobeIsNotSent() throws {
        XCTAssertNil(ProtocolJSON.parseClientMessage(try Fixtures.data("128-invalid-client-location-latitude.json")))
    }

    func testALocationWithoutLongitudeFallsBack() throws {
        let message = try Fixtures.message("129-invalid-location-without-lng.json")
        guard case .unknown(type: "location", raw: _) = message.content else {
            return XCTFail("expected unknown content, got \(message.content)")
        }
        XCTAssertEqual(message.fallbackText, "Məkan")
        XCTAssertTrue(log.contains("msg_l129: location.lng: "), "\(log.lines)")
    }

    func testAQuestionForTheLocationWithoutWordsFallsBack() throws {
        let message = try Fixtures.message("146-invalid-location-request-without-text.json")
        guard case .unknown(type: "location_request", raw: _) = message.content else {
            return XCTFail("expected unknown content, got \(message.content)")
        }
        XCTAssertEqual(message.fallbackText, "Kuryer üçün olduğunuz yeri göndərin.")
        XCTAssertTrue(log.contains("msg_l146: location_request.text: "), "\(log.lines)")
    }

    func testCardButtonWithPayloadAndUrlKeepsBoth() throws {
        let content = MessageContent(type: "card", json: try Fixtures.json("98-invalid-card-button-both.json"))
        let button = try XCTUnwrap(content.cards?.first?.buttons.first)
        XCTAssertEqual(button.payload, "node:T")
        XCTAssertEqual(button.url?.absoluteString, "https://example.com")
    }
}
