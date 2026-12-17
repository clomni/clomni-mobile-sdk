import Foundation
import XCTest
import ClomniProtocol
@testable import ClomniPresentation

/// SDK 1.0.8 (contract 108B N): Home's New Year look.
final class NewYearTests: XCTestCase {
    private func header(_ json: String) -> HomeScreen.Header {
        HomePresenter(strings: ClomniStrings(language: "az"), now: Date()).home(
            MessengerSnapshot(config: ProtocolJSON.parseConfig(Data(json.utf8)))).header
    }

    func testOnlyTheNewYearSeasonDecoratesHome() {
        XCTAssertTrue(header(#"{"season": "new_year"}"#).newYear)
        XCTAssertFalse(header("{}").newYear)
        XCTAssertFalse(header(#"{"season": "easter"}"#).newYear)
        XCTAssertFalse(HomePresenter(strings: ClomniStrings(language: "az"), now: Date()).preparing(failed: false).header.newYear,
                       "nothing known yet, nothing hung up")
    }

    /// Four bulbs a swag of 80, on the wire, the five colours in turn across the swags.
    func testTheGarland() {
        XCTAssertEqual(NewYear.swags(width: 390), 5)
        XCTAssertEqual(NewYear.swags(width: 400), 5)
        XCTAssertEqual(NewYear.swags(width: 0), 0)
        let bulbs = NewYear.bulbs(width: 390)
        XCTAssertEqual(bulbs.count, 20)
        XCTAssertEqual(bulbs.prefix(6).map(\.color.hex), ["#F7B538", "#E5484D", "#3DA5F4", "#37B679", "#F28C38", "#F7B538"])
        XCTAssertEqual(bulbs.map(\.x), bulbs.map(\.x).sorted())
        for (index, bulb) in bulbs.enumerated() {
            XCTAssertEqual(Int(bulb.x / NewYear.swagWidth), index / 4, "four to a swag")
            XCTAssertTrue((NewYear.wireTop...(NewYear.wireTop + NewYear.swagDepth)).contains(bulb.y), "on the wire")
            XCTAssertTrue((2...3).contains(bulb.period))
            for second in stride(from: 0.0, to: 6, by: 0.25) {
                XCTAssertTrue((0.34...1.001).contains(bulb.glow(at: second)))
            }
        }
        XCTAssertGreaterThan(Set(bulbs.map { Int($0.phase * 1_000) }).count, 15, "they do not breathe together")
        // Left of the middle they lean one way, right of it the other.
        XCTAssertGreaterThan(bulbs[0].lean, 0)
        XCTAssertEqual(bulbs[0].lean, -bulbs[3].lean, accuracy: 1e-9)
    }

    func testTheSnow() {
        XCTAssertEqual(NewYear.flakes(width: 0).count, 24)
        XCTAssertEqual(NewYear.flakes(width: 320).count, 24)
        XCTAssertEqual(NewYear.flakes(width: 390).count, 30)
        XCTAssertEqual(NewYear.flakes(width: 1_000).count, 34)
        let flakes = NewYear.flakes(width: 390)
        XCTAssertEqual(flakes, NewYear.flakes(width: 390), "the same every time: the standing picture does not change")
        for flake in flakes {
            XCTAssertTrue((0..<1).contains(flake.x))
            XCTAssertTrue((1...3.4).contains(flake.radius))
            XCTAssertTrue((0.55...0.95).contains(flake.opacity))
            XCTAssertTrue((6...12).contains(flake.fall))
            for second in [0.0, 3.3, 60, 790_000_000] {
                let place = flake.place(at: second, width: 390, height: 260)
                XCTAssertTrue((-flake.radius...260).contains(place.y), "\(place)")
                XCTAssertTrue((-10...400).contains(place.x), "\(place)")
                XCTAssertTrue((0...flake.opacity).contains(place.opacity), "\(place)")
            }
        }
        // Spread over the width: every fifth of it has some.
        for fifth in 0..<5 {
            XCTAssertGreaterThanOrEqual(flakes.filter { Int($0.x * 5) == fifth }.count, 4)
        }
    }

    /// Down at an even pace, and over the last fifth it is gone.
    func testAFlakeFallsAndFades() {
        let flake = NewYear.Flake(x: 0.5, radius: 2, opacity: 0.8, fall: 10, phase: 0, sway: 5, swayPeriod: 4)
        XCTAssertEqual(flake.place(at: 0, width: 100, height: 98), .init(x: 50, y: -2, opacity: 0.8))
        let middle = flake.place(at: 5, width: 100, height: 98)
        XCTAssertEqual(middle.y, 48, accuracy: 1e-9)
        XCTAssertEqual(middle.x, 55, accuracy: 1e-9, "swayed aside")
        XCTAssertEqual(flake.place(at: 8, width: 100, height: 98).opacity, 0.8, accuracy: 1e-9)
        XCTAssertEqual(flake.place(at: 9, width: 100, height: 98).opacity, 0.4, accuracy: 1e-9)
        XCTAssertEqual(flake.place(at: 9.999, width: 100, height: 98).opacity, 0, accuracy: 0.001)
        XCTAssertEqual(flake.place(at: 10, width: 100, height: 98).y, -2, accuracy: 1e-9, "and again from the top")
    }
}
