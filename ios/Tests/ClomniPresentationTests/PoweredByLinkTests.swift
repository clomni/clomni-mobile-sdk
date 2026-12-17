import XCTest
@testable import ClomniPresentation

/// SDK 1.0.8 (contract 108B U): where "Powered by Clomni" leads.
final class PoweredByLinkTests: XCTestCase {
    func testThePoweredByLinkSaysWhereTheVisitorComesFrom() {
        XCTAssertEqual(PoweredByLink.url(bundleId: "az.example.app").absoluteString,
                       "https://clomni.ai/?utm_source=mobile_sdk&utm_medium=powered_by&utm_campaign=az.example.app&utm_content=ios")
        let plain = "https://clomni.ai/?utm_source=mobile_sdk&utm_medium=powered_by&utm_content=ios"
        XCTAssertEqual(PoweredByLink.url(bundleId: nil).absoluteString, plain)
        XCTAssertEqual(PoweredByLink.url(bundleId: "").absoluteString, plain)
    }
}
