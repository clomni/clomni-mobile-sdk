import Foundation
import XCTest
@testable import ClomniProtocol

/// SDK 1.0.8 (contract 108B N): what Home is decorated for, config `season`.
final class SeasonTests: ProtocolTestCase {
    private func config(_ change: (inout [String: JSONValue]) -> Void) throws -> MessengerConfig {
        guard case .object(var fields) = try Fixtures.json("43-config-minimal.json") else { throw XCTSkip("fixture") }
        change(&fields)
        return try XCTUnwrap(ProtocolJSON.parseConfig(ProtocolJSON.encode(.object(fields))))
    }

    func testSeason() throws {
        XCTAssertNil(try config { _ in }.season)
        XCTAssertNil(try config { $0["season"] = .null }.season)
        XCTAssertNil(try config { $0["season"] = "halloween" }.season, "one this SDK cannot draw is none")
        XCTAssertNil(try config { $0["season"] = true }.season)
        XCTAssertEqual(try config { $0["season"] = "new_year" }.season, .newYear)
    }
}
