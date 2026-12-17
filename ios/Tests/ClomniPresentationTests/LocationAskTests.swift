import Foundation
import XCTest
import ClomniProtocol
@testable import ClomniCore
@testable import ClomniPresentation

/// SDK 1.0.8 (contract 108B R): the bot or the AI asks for the location, and "Məkanımı göndər" stands under the message.
final class LocationAskTests: XCTestCase {
    private let now = Date(timeIntervalSince1970: 1_790_850_720)
    private let utc = TimeZone(identifier: "UTC")!
    private let words = "Kuryer üçün olduğunuz yeri göndərin."

    private func asks(_ changes: [String: JSONValue] = [:]) -> Message {
        Fixture.message("145-location-request.json",
                        ["created_at": "2026-10-01T10:30:00Z", "seq": 40].merging(changes) { _, new in new })
    }

    private func screen(_ after: [Message] = [], location: Bool = true, status: String = "bot",
                        flow: Conversation.FlowState? = nil, pending: [PendingMessage] = [], language: String = "az") -> ChatScreen {
        let config = ProtocolJSON.parseConfig(Data(#"{"composer": {"location": \#(location)}}"#.utf8))!
        var conversation = Fixture.conversation(status: status)
        conversation.flow = flow
        var snapshot = ChatSnapshot(config: config, conversation: conversation, messages: [asks()] + after)
        snapshot.load = .loaded
        snapshot.pending = pending
        return ChatPresenter(strings: ClomniStrings(language: language), timeZone: utc, now: now).screen(snapshot)
    }

    /// The message whose button shows.
    private func asked(_ screen: ChatScreen) -> String? {
        let buttons = screen.items.compactMap { item -> String? in
            if case .locationAsk(let messageId, _) = item { return messageId }
            return nil
        }
        XCTAssertLessThan(buttons.count, 2, "one button at most")
        return buttons.first
    }

    func testTheQuestionIsATextWithAButton() throws {
        let screen = screen()
        XCTAssertEqual(screen.items.last, .locationAsk(messageId: "msg_l145", title: "Məkanımı göndər"))
        guard case .bubble(let bubble)? = screen.items.dropLast().last else { return XCTFail("\(screen.items)") }
        XCTAssertEqual(bubble.body, .text([TextRun(words)]))
        XCTAssertTrue(bubble.accessibilityLabel.hasSuffix(words), bubble.accessibilityLabel)
        XCTAssertEqual(bubble.copyText, words)
        XCTAssertTrue(bubble.replyable)
        XCTAssertEqual(self.screen(language: "en").items.last, .locationAsk(messageId: "msg_l145", title: "Send my location"))
        XCTAssertEqual(self.screen(language: "ru").items.last,
                       .locationAsk(messageId: "msg_l145", title: "Отправить моё местоположение"))
        XCTAssertEqual(screen.items.last?.id, "location-msg_l145")
    }

    func testTheButtonGoesOnceTheUserHasSentAnything() {
        let operatorsText = Fixture.message("02-text-operator-markdown.json", ["seq": 41])
        XCTAssertEqual(asked(screen([operatorsText])), "msg_l145", "words from our side leave it")
        XCTAssertEqual(asked(screen([asks(["id": "msg_again", "seq": 42])])), "msg_again", "only the newest question has one")
        XCTAssertNil(asked(screen([Fixture.message("03-text-user.json", ["seq": 41])])), "a text will do")
        XCTAssertNil(asked(screen([Fixture.message("126-location-user.json", ["seq": 41])])))
        XCTAssertEqual(asked(screen([Fixture.message("03-text-user.json", ["seq": 39])])), "msg_l145", "written before it")
    }

    func testWhatIsOnItsWayAnswersToo() {
        func waiting(_ seconds: TimeInterval, _ state: PendingMessage.State) -> [PendingMessage] {
            var entry = PendingMessage(
                conversationId: "conv_5521", message: ClientMessage(content: .location(ClientMessage.Position(lat: 40, lng: 49)!)),
                preview: nil, createdAt: asks().createdAt.addingTimeInterval(seconds))
            entry.state = state
            return [entry]
        }
        XCTAssertNil(asked(screen(pending: waiting(1, .sending))), "on its way")
        XCTAssertNil(asked(screen(pending: waiting(-1, .sending))), "written before it and still going: it comes after it")
        XCTAssertNil(asked(screen(pending: waiting(1, .failed))), "sent and failed: its own retry stands there")
        XCTAssertEqual(asked(screen(pending: waiting(-1, .failed))), "msg_l145", "failed before the question")
    }

    func testWithoutAWayToSendThereIsNoButton() {
        XCTAssertNil(asked(screen(location: false)), "the panel has it off")
        XCTAssertNil(asked(screen(status: "closed")))
        let over = Conversation.FlowState(active: false, awaiting: nil, inputDisabled: true)
        XCTAssertNil(asked(screen(flow: over)), "the flow took the field away for good")
        let waits = Conversation.FlowState(active: true, awaiting: "text")
        XCTAssertEqual(asked(screen(flow: waits)), "msg_l145", "a flow waits for it")
        let only = Conversation.FlowState(active: true, awaiting: "text", inputDisabled: true)
        XCTAssertEqual(asked(screen(flow: only)), "msg_l145", "no field while the flow runs: the button is the way to answer")
        for screen in [screen(location: false), screen(status: "closed"), screen(flow: over)] {
            XCTAssertFalse(screen.asksForLocation)
            XCTAssertTrue(screen.items.contains { if case .bubble = $0 { return true }; return false }, "the words stay")
        }
    }

    /// The app does not say why it asks for the location: the words alone, the rest of the screen as it was.
    func testAnAppThatCannotAsk() {
        let offered = screen()
        XCTAssertTrue(offered.asksForLocation)
        let undeclared = offered.withoutLocationAsk()
        XCTAssertFalse(undeclared.asksForLocation)
        XCTAssertEqual(undeclared.items, Array(offered.items.dropLast()))
        XCTAssertEqual(undeclared.composer, offered.composer)
    }

    /// In the list of conversations: the words, without their marks.
    func testTheListsPreview() {
        var conversation = Fixture.conversation("conv_1", message: "01-text-bot.json")
        conversation.lastMessage = asks(["content": ["text": "**Kuryer** üçün [yeri](https://example.com) göndərin."]])
        let row = HomePresenter(strings: ClomniStrings(language: "az"), timeZone: utc, now: now).row(conversation, config: nil)
        XCTAssertEqual(row?.preview, "Kuryer üçün yeri göndərin.")
    }
}
