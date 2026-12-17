import Foundation
import XCTest
@testable import ClomniProtocol

/// SDK 1.0.8's second part (contract 108B L): the location message both ways, composer.location.
final class LocationTests: ProtocolTestCase {
    private func sent(_ message: ClientMessage) -> String {
        String(decoding: ProtocolJSON.encode(message), as: UTF8.self)
    }

    private func location(_ content: String) -> MessageContent {
        MessageContent(type: "location", json: ProtocolJSON.decode(Data(content.utf8))!)
    }

    /// The contract's own example, letter for letter.
    func testTheClientMessage() throws {
        let taken = try XCTUnwrap(ISOTime.parse("2026-12-17T11:03:05Z"))
        let position = try XCTUnwrap(ClientMessage.Position(lat: 40.37215, lng: 49.8432, accuracyM: 12, capturedAt: taken,
                                                            simulated: false))
        let message = ClientMessage(clientId: "c1", content: .location(position), replyTo: "msg_1")
        XCTAssertEqual(message.type, "location")
        let json = #"{"client_id":"c1","content":{"accuracy_m":12,"captured_at":"2026-12-17T11:03:05Z","lat":40.37215,"lng":49.8432,"reply_to":"msg_1","simulated":false},"type":"location"}"#
        XCTAssertEqual(sent(message), json)
        // The outbox keeps it on disk and reads the same one back.
        XCTAssertEqual(ProtocolJSON.parseClientMessage(Data(json.utf8)), message)
    }

    func testWhatThePhoneDoesNotKnowStaysOut() throws {
        let position = try XCTUnwrap(ClientMessage.Position(lat: 0, lng: 0))
        let message = ClientMessage(clientId: "c2", content: .location(position))
        XCTAssertEqual(sent(message), #"{"client_id":"c2","content":{"lat":0,"lng":0},"type":"location"}"#)
        let nulls = #"{"client_id":"c2","type":"location","content":{"lat":0,"lng":0,"accuracy_m":null,"captured_at":null,"simulated":null,"reply_to":null}}"#
        XCTAssertEqual(ProtocolJSON.parseClientMessage(Data(nulls.utf8)), message, "null is absent")
    }

    func testTheBordersOfTheWorld() {
        for (lat, lng) in [(90.0, 180.0), (-90, -180), (0, 0)] {
            XCTAssertNotNil(ClientMessage.Position(lat: lat, lng: lng), "\(lat) \(lng)")
        }
        for (lat, lng) in [(90.001, 0.0), (-90.001, 0), (0, 180.001), (0, -180.001), (.nan, 0), (0, .infinity)] {
            XCTAssertNil(ClientMessage.Position(lat: lat, lng: lng), "\(lat) \(lng)")
        }
        for content in [#"{"lat":91,"lng":0}"#, #"{"lat":0}"#, #"{"lat":"40","lng":49}"#] {
            let json = #"{"client_id":"c","type":"location","content":\#(content)}"#
            XCTAssertNil(ProtocolJSON.parseClientMessage(Data(json.utf8)), content)
        }
    }

    /// Six digits after the point, whole seconds, a tenth of a metre: what is sent is what is read back.
    func testAPositionIsRoundedAsItIsMade() throws {
        let position = try XCTUnwrap(ClientMessage.Position(lat: 40.372_151_234_567, lng: -49.843_219_876, accuracyM: 12.345_6,
                                                            capturedAt: Date(timeIntervalSince1970: 1_797_505_385.987)))
        XCTAssertEqual(position.lat, 40.372151)
        XCTAssertEqual(position.lng, -49.84322)
        XCTAssertEqual(position.accuracyM, 12.3)
        XCTAssertEqual(position.capturedAt, Date(timeIntervalSince1970: 1_797_505_385))
        let message = ClientMessage(content: .location(position))
        XCTAssertEqual(ProtocolJSON.parseClientMessage(ProtocolJSON.encode(message)), message)
        XCTAssertNil(ClientMessage.Position(lat: 1, lng: 1, accuracyM: -1)?.accuracyM, "no accuracy")
        XCTAssertNil(ClientMessage.Position(lat: 1, lng: 1, accuracyM: .infinity)?.accuracyM)
    }

    func testTheServersLocation() {
        let content = location(#"{"lat":40.37215,"lng":49.8432,"accuracy_m":12,"label":null,"map_url":"https://app.clomni.ai/v1/maps/abc"}"#)
        XCTAssertEqual(content, .location(MessageContent.Location(lat: 40.37215, lng: 49.8432, accuracyM: 12,
                                                                  mapUrl: URL(string: "https://app.clomni.ai/v1/maps/abc"))))
        // An agent's place: a name, no accuracy; the rest may be absent.
        XCTAssertEqual(location(#"{"lat":40,"lng":49,"label":" Sahil bağı "}"#),
                       .location(MessageContent.Location(lat: 40, lng: 49, label: "Sahil bağı")))
        XCTAssertEqual(location(#"{"lat":40,"lng":49,"label":"  ","accuracy_m":-5}"#),
                       .location(MessageContent.Location(lat: 40, lng: 49)), "an empty name and a negative accuracy are none")
        XCTAssertEqual(log.lines, [])
    }

    func testABrokenLocationShowsItsText() {
        for content in [#"{"lng":49}"#, #"{"lat":"40","lng":49}"#, #"{"lat":40,"lng":181}"#] {
            XCTAssertEqual(location(content).kind, "unknown", content)
        }
        XCTAssertEqual(log.lines.count, 3)
    }

    /// The message on disk reads back the same.
    func testTheCacheKeepsIt() throws {
        for content in [#"{"lat":40.37215,"lng":49.8432,"accuracy_m":12.5,"label":"Ev","map_url":"https://app.clomni.ai/v1/maps/abc"}"#,
                        #"{"lat":40,"lng":49}"#] {
            let json = #"{"id":"msg_1","conversation_id":"conv_1","type":"location","sender":{"type":"operator","name":"Leyla"},"created_at":"2026-12-17T11:03:05Z","seq":4,"lang":"az","content":\#(content),"fallback_text":"Məkan: https://www.google.com/maps?q=40,49"}"#
            let message = try XCTUnwrap(ProtocolJSON.parseMessage(Data(json.utf8)))
            XCTAssertEqual(message.content.kind, "location")
            XCTAssertEqual(try JSONDecoder().decode(Message.self, from: JSONEncoder().encode(message)), message)
        }
    }

    func testCoordinatesAreWrittenPlainly() {
        XCTAssertEqual(Coordinates.text(40.37215), "40.37215")
        XCTAssertEqual(Coordinates.text(49), "49")
        XCTAssertEqual(Coordinates.text(-0.00001), "-0.00001", "no exponent")
        XCTAssertEqual(Coordinates.text(-0.0000001), "0")
        XCTAssertEqual(Coordinates.text(100), "100")
        XCTAssertEqual(Coordinates.pair(lat: 40.37215, lng: 49.8432), "40.37215, 49.8432")
    }

    /// The server's own messages, fixtures 125 to 127.
    func testTheServersFixtures() throws {
        let sent = try XCTUnwrap(ProtocolJSON.parseClientMessage(try Fixtures.data("125-client-location.json")))
        let position = try XCTUnwrap(ClientMessage.Position(
            lat: 40.37215, lng: 49.8432, accuracyM: 12, capturedAt: ISOTime.parse("2026-12-17T11:03:05Z"), simulated: false))
        XCTAssertEqual(sent.content, .location(position))
        XCTAssertNil(sent.replyTo)

        let mine = try Fixtures.message("126-location-user.json")
        XCTAssertEqual(mine.content, .location(MessageContent.Location(
            lat: 40.37215, lng: 49.8432, accuracyM: 12,
            mapUrl: URL(string: "https://app.clomni.ai/v1/maps/eyJfcmFpbHMiOnsiZGF0YSI6ODEsInB1ciI6Im1hcCJ9fQ--0f3c9d"))))
        XCTAssertEqual(mine.clientId, sent.clientId, "the server's copy of what was sent")

        let place = try Fixtures.message("127-location-operator.json")
        XCTAssertEqual(place.content, .location(MessageContent.Location(
            lat: 40.3777, lng: 49.892, label: "Mərkəz ofis",
            mapUrl: URL(string: "https://app.clomni.ai/v1/maps/eyJfcmFpbHMiOnsiZGF0YSI6ODIsInB1ciI6Im1hcCJ9fQ--7ab41e"))))
        XCTAssertEqual(place.replyTo?.kind, "location")
        XCTAssertEqual(place.replyTo?.excerpt, "Məkan")
    }

    /// The bot or the AI asks for it (contract 108B R, fixture 145), and it is the same message out of the store.
    func testTheQuestion() throws {
        let asks = try Fixtures.message("145-location-request.json")
        XCTAssertEqual(asks.content, .locationRequest("Kuryer üçün olduğunuz yeri göndərin."))
        XCTAssertEqual(log.lines, [])
        XCTAssertEqual(try JSONDecoder().decode(Message.self, from: JSONEncoder().encode(asks)), asks)
    }

    // MARK: - Config

    private func config(_ change: (inout [String: JSONValue]) -> Void) throws -> MessengerConfig {
        guard case .object(var fields) = try Fixtures.json("43-config-minimal.json") else { throw XCTSkip("fixture") }
        change(&fields)
        return try XCTUnwrap(ProtocolJSON.parseConfig(ProtocolJSON.encode(.object(fields))))
    }

    /// The other way round from voice: absent is off.
    func testComposerLocationIsOffUnlessTheServerSaysOn() throws {
        XCTAssertFalse(try config { _ in }.composer.location)
        XCTAssertFalse(try config { $0["composer"] = nil }.composer.location)
        XCTAssertFalse(try config { $0["composer"] = ["location": false] }.composer.location)
        XCTAssertFalse(try config { $0["composer"] = ["location": "yes"] }.composer.location, "not a boolean: off")
        let on = try config { $0["composer"] = ["location": true] }.composer
        XCTAssertEqual(on, MessengerConfig.Composer(attachments: true, emoji: true, voice: true, location: true))
        let server = try XCTUnwrap(ProtocolJSON.parseConfig(try Fixtures.data("124-config-location.json")))
        XCTAssertTrue(server.composer.location)
    }
}
