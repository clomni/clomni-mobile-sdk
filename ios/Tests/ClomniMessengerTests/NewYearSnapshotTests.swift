// Snapshots need UIKit: they run on the iOS Simulator (CI's xcodebuild test step), as ChatSnapshotTests does.
#if canImport(UIKit) && canImport(SwiftUI)
import Foundation
import SwiftUI
import UIKit
import XCTest
import ClomniProtocol
import ClomniPresentation
@testable import ClomniMessenger

/// Home at New Year as the iOS SDK draws it (SDK 1.0.8): the garland under the status bar, the snow behind the words.
@MainActor
final class NewYearSnapshotTests: XCTestCase {
    /// On the brand's own colour, and on a light one with dark words, where the flakes have an edge. Standing still, as
    /// with Reduce Motion.
    func testHomeAtNewYear() throws {
        for (name, color) in [("", "#1F9D63"), ("-light-header", "#FFD84D")] {
            let config = try XCTUnwrap(ProtocolJSON.parseConfig(Data(
                ##"{"brand":{"name":"Example","primary_color":"\##(color)"},"season":"new_year"}"##.utf8)))
            var snapshot = MessengerSnapshot(config: config, userName: "Aysel")
            snapshot.configLoad = .loaded
            snapshot.conversationsLoad = .loaded
            let screen = HomePresenter(strings: ClomniStrings(language: "az"), timeZone: TimeZone(identifier: "UTC")!,
                                       now: Date(timeIntervalSince1970: 1_797_505_385)).home(snapshot)
            XCTAssertTrue(screen.header.newYear)
            for dark in [false, true] {
                let view = HomeView(screen: screen, theme: ClomniTheme.make(brand: config.brand, dark: dark), actions: MessengerActions())
                    .environment(\.clomniLoadsRemoteImages, false)
                    .environment(\.colorScheme, dark ? .dark : .light)
                    .dynamicTypeSize(.large)
                try Snapshot.assert(Snapshot.render(view, width: 390, height: 844, dark: dark),
                                    named: "new-year\(name)" + (dark ? "-dark" : "-light"))
            }
        }
    }

    /// The garland and the snow themselves, drawn at moments of the same breath and fall.
    func testTheDrawing() throws {
        let box = CGRect(x: 0, y: 0, width: 390, height: 260)
        for (name, seconds, onLight) in [("start", 0.0, false), ("later", 2.5, false), ("on-light", 0.0, true)] {
            let picture = Canvas { context, _ in
                NewYearDrawing.snow(NewYear.flakes(width: 390), at: seconds, in: box, onLight: onLight, context)
                NewYearDrawing.garland(NewYear.bulbs(width: 390), at: seconds, in: box, context)
            }
            .frame(width: box.width, height: box.height)
            .background(onLight ? Color.yellow : Color.green)
            let image = Snapshot.render(picture, width: 390, height: 260, dark: false)
            try Snapshot.assert(image, named: "new-year-drawing-\(name)")
        }
    }
}
#endif
