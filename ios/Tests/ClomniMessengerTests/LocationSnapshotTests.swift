// Snapshots need UIKit: they run on the iOS Simulator (CI's xcodebuild test step), as ChatSnapshotTests does.
#if canImport(UIKit) && canImport(SwiftUI)
import CoreLocation
import Foundation
import SwiftUI
import UIKit
import XCTest
import ClomniProtocol
import ClomniPresentation
@testable import ClomniMessenger

/// The user's location as the iOS SDK draws it (SDK 1.0.8): the sheet that asks before it goes, and a location in the
/// conversation; light and dark.
@MainActor
final class LocationSnapshotTests: XCTestCase {
    private let az = ClomniStrings(language: "az")

    private func fix(_ accuracy: Double) throws -> PositionFix {
        try XCTUnwrap(PositionFix(lat: 40.37215, lng: 49.8432, accuracyM: accuracy,
                                  takenAt: Date(timeIntervalSince1970: 1_797_505_385)))
    }

    /// What the server sends, 720 x 432: two roads that cross exactly where the pin's tip has to be.
    private var map: UIImage {
        let format = UIGraphicsImageRendererFormat()
        format.scale = 1
        return UIGraphicsImageRenderer(size: CGSize(width: 720, height: 432), format: format).image { context in
            UIColor(white: 0.93, alpha: 1).setFill()
            context.fill(CGRect(x: 0, y: 0, width: 720, height: 432))
            UIColor.white.setFill()
            context.fill(CGRect(x: 0, y: 208, width: 720, height: 16))
            context.fill(CGRect(x: 352, y: 0, width: 16, height: 432))
        }
    }

    private func render<V: View>(_ name: String, _ view: (ClomniTheme) -> V) throws {
        let config = try XCTUnwrap(ProtocolJSON.parseConfig(Data(
            ##"{"brand":{"name":"Example","primary_color":"#1F9D63"}}"##.utf8)))
        for dark in [false, true] {
            let theme = ClomniTheme.make(brand: config.brand, dark: dark)
            let scene = view(theme)
                .background(theme.colors.background.color)
                .environment(\.clomniLoadsRemoteImages, false)
                .environment(\.colorScheme, dark ? .dark : .light)
                .dynamicTypeSize(.large)
            try Snapshot.assert(Snapshot.render(scene, width: 390, dark: dark),
                                named: name + (dark ? "-dark" : "-light"))
        }
    }

    // MARK: - The sheet

    func testTheSheet() throws {
        let states: [(String, LocationPicker.State, UIImage?)] = [
            ("finding", .finding, nil),
            ("found", .found(try fix(24), searching: false), map),
            ("found-without-a-map", .found(try fix(24), searching: false), nil),
            ("rough", .found(try fix(1_400), searching: false), map),
            ("failed", .failed, nil),
            ("denied", .denied, nil),
            ("off", .off, nil),
        ]
        for (name, state, map) in states {
            try render("location-sheet-\(name)") { theme in
                LocationSheet(state: state, map: map, strings: az, theme: theme, again: {}, settings: {}, send: {})
            }
        }
    }

    /// What the sheet says in each state. A rough position is told as such only once the phone has stopped looking.
    func testTheSheetsWords() throws {
        func words(_ state: LocationPicker.State) -> String { LocationSheet.words(state, az) }
        XCTAssertEqual(words(.finding), "Məkan müəyyən edilir…")
        XCTAssertEqual(words(.found(try fix(12), searching: true)), "Dəqiqlik təxminən 12 metr")
        XCTAssertEqual(words(.found(try fix(100), searching: false)), "Dəqiqlik təxminən 100 metr")
        XCTAssertEqual(words(.found(try fix(100.5), searching: true)), "Məkan müəyyən edilir…")
        XCTAssertEqual(words(.found(try fix(100.5), searching: false)), "Məkan təxminidir. Açıq yerdə yenidən yoxlayın.")
        XCTAssertEqual(words(.failed), "Məkan müəyyən olunmadı. Yenidən yoxlayın.")
        XCTAssertEqual(words(.denied), "Məkana icazə verilməyib. Telefonun ayarlarından icazə verin.")
        XCTAssertEqual(words(.off), "Telefonda məkan söndürülüb. Ayarlardan açın.")
        XCTAssertFalse(LocationSheet.isRough(.found(try fix(100), searching: false)))
        XCTAssertFalse(LocationSheet.isRough(.found(try fix(400), searching: true)))
        XCTAssertTrue(LocationSheet.isRough(.found(try fix(400), searching: false)))
    }

    /// CoreLocation's answers as the picker takes them.
    func testCoreLocationsAnswer() {
        func location(_ accuracy: Double) -> CLLocation {
            CLLocation(coordinate: CLLocationCoordinate2D(latitude: 40.37215, longitude: 49.8432), altitude: 0,
                       horizontalAccuracy: accuracy, verticalAccuracy: -1, timestamp: Date(timeIntervalSince1970: 1_797_505_385))
        }
        let fix = LocationSource.fix(location(8))
        XCTAssertEqual(fix?.lat, 40.37215)
        XCTAssertEqual(fix?.lng, 49.8432)
        XCTAssertEqual(fix?.accuracyM, 8)
        XCTAssertEqual(fix?.takenAt, Date(timeIntervalSince1970: 1_797_505_385))
        XCTAssertNil(LocationSource.fix(location(-1)), "no position")
    }

    /// The pin's tip is the middle of its bottom edge, and nothing of it is outside its box.
    func testThePin() {
        let box = CGRect(origin: .zero, size: MapPin.size)
        let pin = MapPinShape().path(in: box)
        let bounds = pin.boundingRect
        XCTAssertEqual(bounds.minX, 0, accuracy: 0.1)
        XCTAssertEqual(bounds.minY, 0, accuracy: 0.1)
        XCTAssertEqual(bounds.maxX, box.width, accuracy: 0.1)
        XCTAssertEqual(bounds.maxY, box.height, accuracy: 0.1)
        XCTAssertTrue(pin.contains(CGPoint(x: box.midX, y: box.maxY - 1)))
        XCTAssertFalse(pin.contains(CGPoint(x: box.midX + 6, y: box.maxY - 1)), "a point at the bottom, not an edge")
    }

    // MARK: - In the conversation

    /// The user's own with the map they confirmed, an agent's place whose map is still on its way, and an answer to it.
    func testInTheConversation() throws {
        let fixture = URL(fileURLWithPath: #filePath).deletingLastPathComponent().deletingLastPathComponent()
            .deletingLastPathComponent().deletingLastPathComponent()
            .appendingPathComponent("protocol/fixtures/01-text-bot.json")
        func message(_ seq: Int, from sender: JSONValue, _ content: JSONValue, answering quote: JSONValue? = nil) throws -> Message {
            guard case .object(var fields)? = ProtocolJSON.decode(try Data(contentsOf: fixture)) else { throw XCTSkip("fixture") }
            fields["id"] = .string("msg_\(seq)")
            fields["seq"] = .number(Double(seq))
            fields["type"] = "location"
            fields["sender"] = sender
            fields["content"] = content
            fields["reply_to"] = quote
            return try XCTUnwrap(ProtocolJSON.parseMessage(.object(fields)))
        }
        let leyla: JSONValue = ["type": "operator", "name": "Leyla"]
        SeenMap.keep(map, lat: 40.37215, lng: 49.8432)
        var snapshot = ChatSnapshot(messages: [
            try message(1, from: ["type": "user"], ["lat": 40.37215, "lng": 49.8432, "accuracy_m": 24]),
            try message(2, from: leyla, ["lat": 40.3601, "lng": 49.8331, "label": "Sahil bağı"]),
            try message(3, from: ["type": "user"], ["lat": 40.37215, "lng": 49.8432, "accuracy_m": 4],
                        answering: ["id": "msg_2", "sender": leyla, "kind": "location", "excerpt": "Məkan"]),
        ])
        snapshot.load = .loaded
        snapshot.readUpTo = 1
        let screen = ChatPresenter(strings: az, timeZone: TimeZone(identifier: "UTC")!,
                                   now: Date(timeIntervalSince1970: 1_790_850_720)).screen(snapshot)
        let places = screen.items.filter { item in
            if case .bubble(let bubble) = item, case .location = bubble.body { return true }
            return false
        }
        XCTAssertEqual(places.count, 3)
        try render("location-bubbles") { theme in
            ChatTranscript(items: screen.items, theme: theme, actions: ChatActions())
        }
    }

    /// The bot asks for it (contract 108B R): "Məkanımı göndər" as a quick reply with the pin; in an app that cannot ask
    /// where the user is, the words alone.
    func testTheQuestion() throws {
        let fixture = URL(fileURLWithPath: #filePath).deletingLastPathComponent().deletingLastPathComponent()
            .deletingLastPathComponent().deletingLastPathComponent()
            .appendingPathComponent("protocol/fixtures/145-location-request.json")
        let asks = try XCTUnwrap(ProtocolJSON.parseMessage(try Data(contentsOf: fixture)))
        let config = try XCTUnwrap(ProtocolJSON.parseConfig(Data(#"{"composer":{"location":true}}"#.utf8)))
        var snapshot = ChatSnapshot(config: config, messages: [asks])
        snapshot.load = .loaded
        func screen(_ language: String) -> ChatScreen {
            ChatPresenter(strings: ClomniStrings(language: language), timeZone: TimeZone(identifier: "UTC")!,
                          now: Date(timeIntervalSince1970: 1_797_505_385)).screen(snapshot)
        }
        XCTAssertTrue(screen("az").asksForLocation)
        for (name, screen) in [("", screen("az")), ("-ru", screen("ru")), ("-undeclared", screen("az").withoutLocationAsk())] {
            try render("location-ask\(name)") { theme in
                ChatTranscript(items: screen.items, theme: theme, actions: ChatActions())
            }
        }
    }
}
#endif
