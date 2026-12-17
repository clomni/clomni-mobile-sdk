import Foundation
import XCTest
import ClomniProtocol
@testable import ClomniCore

/// SDK 1.0.8 (contract 108B L): a location goes through the outbox like a text, and the map to look at before sending it.
final class LocationSendingTests: EngineTestCase {
    private let place = ClientMessage.Position(lat: 40.37215, lng: 49.8432, accuracyM: 12,
                                               capturedAt: Date(timeIntervalSince1970: 1_797_505_385), simulated: false)!

    func testALocationGoesThroughTheOutbox() async throws {
        let phone = await device()
        let (id, question) = try await conversation(on: phone)
        let pending = await phone.engine.sendLocation(place, in: id, replyTo: question.id)
        XCTAssertNil(pending.preview)
        await expect { await phone.pending(id).isEmpty }
        let sent = try XCTUnwrap(server.requests("POST", "/messages").last)
        XCTAssertEqual(body(sent), [
            "client_id": .string(pending.id), "type": "location",
            "content": ["lat": 40.37215, "lng": 49.8432, "accuracy_m": 12, "captured_at": "2026-12-17T11:03:05Z",
                        "simulated": false, "reply_to": .string(question.id)],
        ])
        let message = await phone.messages(id).last
        XCTAssertEqual(message?.clientId, pending.id)
        XCTAssertEqual(message?.content, .location(MessageContent.Location(
            lat: 40.37215, lng: 49.8432, accuracyM: 12, mapUrl: URL(string: "https://app.clomni.ai/v1/maps/token_1"))))
    }

    /// Offline it waits, through a restart too, and goes as it was: the place and the time of the tap, not of the sending.
    func testOfflineItWaitsThroughARestart() async throws {
        let frozen = TestTime()
        let phone = await device(time: frozen)
        let (id, _) = try await conversation(on: phone)
        server.inject(.offline, "POST", "/messages")
        let pending = await phone.engine.sendLocation(place, in: id)
        await expect { self.server.requests("POST", "/messages").count == 1 && frozen.sleeping == 1 }
        let waiting = await phone.pending(id)
        XCTAssertEqual(waiting.map(\.message.content), [.location(place)])
        XCTAssertEqual(waiting.first?.state, .sending)

        let relaunched = await device(cache: phone.cache, vault: phone.vault)
        await relaunched.online()
        await expect { await relaunched.pending(id).isEmpty }
        let sent = server.requests("POST", "/messages").last.flatMap(body)
        XCTAssertEqual(sent?["client_id"]?.stringValue, pending.id)
        XCTAssertEqual(sent?["content"]?["captured_at"], "2026-12-17T11:03:05Z")
        XCTAssertEqual(server.storedMessages(id).filter { $0["type"] == "location" }.count, 1, "once, however often it was tried")
    }

    func testTheServersSwitchIsKeptAsTheReason() async throws {
        let phone = await device()
        let (id, _) = try await conversation(on: phone)
        server.inject(.status(400, code: "validation_failed", fields: ["location": "disabled"]), "POST", "/messages")
        _ = await phone.engine.sendLocation(place, in: id)
        await expect { await phone.pending(id).first?.state == .failed }
        let failed = await phone.pending(id).first
        XCTAssertEqual(failed?.errorCode, "validation_failed")
        XCTAssertEqual(failed?.fields, ["location": "disabled"])
    }

    func testTheMapComesWithTheSession() async throws {
        let phone = await device()
        _ = try await conversation(on: phone)
        let picture = await phone.engine.mapPicture(lat: 40.37215, lng: -0.00001)
        XCTAssertEqual(picture, Data("png".utf8))
        let asked = try XCTUnwrap(server.requests("GET", "/mobile/map").last)
        XCTAssertEqual(asked.url.query, "lat=40.37215&lng=-0.00001")
        XCTAssertEqual(asked.headers["Accept"], "image/png")
        XCTAssertTrue(asked.headers["Authorization"]?.hasPrefix("Bearer ") == true)
        XCTAssertEqual(server.requests("GET", "/mobile/config").last?.headers["Accept"] ?? "application/json", "application/json")
    }

    func testWithoutAMapThereIsNone() async throws {
        let phone = await device()
        _ = try await conversation(on: phone)
        server.inject(.status(404, code: "not_found"), "GET", "/mobile/map")
        let missing = await phone.engine.mapPicture(lat: 40, lng: 49)
        XCTAssertNil(missing)
        server.inject(.offline, "GET", "/mobile/map")
        let offline = await phone.engine.mapPicture(lat: 40, lng: 49)
        XCTAssertNil(offline)
    }
}
