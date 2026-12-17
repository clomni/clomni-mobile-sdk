// Snapshots need UIKit: they run on the iOS Simulator (CI's xcodebuild test step), as ChatSnapshotTests does.
#if canImport(UIKit) && canImport(SwiftUI)
import Foundation
import SwiftUI
import UIKit
import XCTest
import ClomniProtocol
import ClomniPresentation
@testable import ClomniMessenger

/// The news on Home and in the news list (SDK 1.0.8): every item a card of its own, as on Android, light and dark. The
/// covers do not load in tests: their primary_soft placeholders show where they go.
@MainActor
final class NewsCardsSnapshotTests: XCTestCase {
    private func news() throws -> [NewsItem] {
        try XCTUnwrap(ProtocolJSON.parseNews(Data(#"""
            {"items":[
              {"id":"news_1","title":"Yeni zonalar açıldı","summary":"Yasamal və Nərimanovda 40 yeni parklanma zonası var.",
               "image_url":"https://app.clomni.ai/v1/images/img_1","published_at":"2026-10-01T09:00:00Z"},
              {"id":"news_2","title":"Bayram iş saatları","summary":"Bayram günü dəstək 10:00-dan 16:00-dək işləyir.",
               "published_at":"2026-09-30T09:00:00Z"},
              {"id":"news_3","title":"Üzvlük nədir?","published_at":"2026-09-29T09:00:00Z"},
              {"id":"news_4","title":"Payız tarifi","published_at":"2026-09-20T09:00:00Z"}
            ]}
            """#.utf8)))
    }

    private func presenter() -> HomePresenter {
        HomePresenter(strings: ClomniStrings(language: "az"), timeZone: TimeZone(identifier: "UTC")!,
                      now: Date(timeIntervalSince1970: 1_790_850_720))
    }

    private func snapshot(_ news: [NewsItem]) throws -> MessengerSnapshot {
        let config = try XCTUnwrap(ProtocolJSON.parseConfig(Data(
            ##"{"brand":{"name":"Example","primary_color":"#1F9D63"},"home":{"cards":["messages","news","send"],"news_on_home":3}}"##.utf8)))
        var snapshot = MessengerSnapshot(config: config, userName: "Aysel")
        snapshot.configLoad = .loaded
        snapshot.conversationsLoad = .loaded
        snapshot.news = news
        return snapshot
    }

    private func render<V: View>(_ name: String, height: CGFloat, _ view: (ClomniTheme) -> V) throws {
        for dark in [false, true] {
            let scene = view(ClomniTheme.make(brand: nil, dark: dark))
                .environment(\.clomniLoadsRemoteImages, false)
                .environment(\.colorScheme, dark ? .dark : .light)
                .dynamicTypeSize(.large)
            try Snapshot.assert(Snapshot.render(scene, width: 390, height: height, dark: dark),
                                named: name + (dark ? "-dark" : "-light"))
        }
    }

    /// One item with its picture, one without, and three with "Hamısı" under them.
    func testOnHome() throws {
        let all = try news()
        let cases: [(String, [NewsItem])] = [("one", [all[0]]), ("one-without-picture", [all[1]]), ("three-and-more", all)]
        for (name, items) in cases {
            let screen = presenter().home(try snapshot(items))
            try render("news-home-\(name)", height: 1100) { theme in
                HomeView(screen: screen, theme: theme, actions: MessengerActions())
            }
        }
    }

    func testTheList() throws {
        let list = presenter().newsList(try snapshot(news()))
        try render("news-list", height: 900) { theme in
            NewsListView(screen: list, theme: theme, actions: MessengerActions())
        }
    }
}
#endif
