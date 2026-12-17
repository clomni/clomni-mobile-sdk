// UIKit and ImageIO's GIF writer: on the iOS Simulator (CI's xcodebuild test step), not in swift test on Linux.
#if canImport(UIKit) && canImport(SwiftUI)
import Foundation
import ImageIO
import SwiftUI
import UIKit
import XCTest
import ClomniProtocol
import ClomniPresentation
@testable import ClomniMessenger

/// SDK 1.0.8 as the iOS SDK draws it (contract B, C): a GIF's frames and their timing, and a news item's rich text,
/// light and dark, with its pictures still loading.
@MainActor
final class Release108MessengerTests: XCTestCase {
    // MARK: - C: GIF

    /// A GIF of `delays.count` frames of 8 x 6, red and blue in turn, each shown `delays[i]` seconds.
    private func gif(_ delays: [Double]) throws -> Data {
        let data = NSMutableData()
        let destination = try XCTUnwrap(CGImageDestinationCreateWithData(data as CFMutableData, "com.compuserve.gif" as CFString, delays.count, nil))
        let format = UIGraphicsImageRendererFormat()
        format.scale = 1
        for (index, delay) in delays.enumerated() {
            let frame = UIGraphicsImageRenderer(size: CGSize(width: 8, height: 6), format: format).image { context in
                (index.isMultiple(of: 2) ? UIColor.red : UIColor.blue).setFill()
                context.fill(CGRect(x: 0, y: 0, width: 8, height: 6))
            }
            let gif: [CFString: Any] = [kCGImagePropertyGIFDelayTime: delay, kCGImagePropertyGIFUnclampedDelayTime: delay]
            CGImageDestinationAddImage(destination, try XCTUnwrap(frame.cgImage), [kCGImagePropertyGIFDictionary: gif] as CFDictionary)
        }
        XCTAssertTrue(CGImageDestinationFinalize(destination))
        return data as Data
    }

    func testAGifMovesFrameByFrameAtItsOwnPace() throws {
        let data = try gif([0.2, 0.3])
        XCTAssertTrue(ImageDecoding.isGIF(data))
        let image = try XCTUnwrap(ImageDecoding.image(data))
        XCTAssertEqual(image.images?.count, 2, "both frames")
        XCTAssertEqual(image.duration, 0.5, accuracy: 0.011)
        XCTAssertEqual(image.size, CGSize(width: 8, height: 6))
        XCTAssertEqual(ImageDecoding.cost(image), 2 * 8 * 6 * 4, "every frame in the memory cache's cost")
    }

    func testAFrameFasterThanABrowserPlaysIsShownForATenth() throws {
        let image = try XCTUnwrap(ImageDecoding.image(try gif([0.01, 0.2])))
        XCTAssertEqual(image.images?.count, 2)
        XCTAssertEqual(image.duration, 0.3, accuracy: 0.011)
    }

    func testAStillGifAndAPngAreStill() throws {
        let still = try XCTUnwrap(ImageDecoding.image(try gif([0.5])))
        XCTAssertNil(still.images, "one frame: a still picture")
        let png = try XCTUnwrap(UIGraphicsImageRenderer(size: CGSize(width: 4, height: 4)).image { _ in }.pngData())
        XCTAssertFalse(ImageDecoding.isGIF(png))
        XCTAssertNil(try XCTUnwrap(ImageDecoding.image(png)).images)
        XCTAssertNil(ImageDecoding.image(Data("GIF89a".utf8)), "a broken GIF is no picture")
    }

    /// The bubble, the viewer, the news cover and a picture in a text all draw through `Picture`: a GIF in a
    /// UIImageView, which plays an animated UIImage by itself; anything else as an Image.
    func testPictureAnimatesAGif() throws {
        let animated = try XCTUnwrap(ImageDecoding.image(try gif([0.1, 0.1])))
        let host = UIHostingController(rootView: Picture(image: animated).frame(width: 80, height: 60))
        let window = UIWindow(frame: CGRect(x: 0, y: 0, width: 80, height: 60))
        window.rootViewController = host
        window.isHidden = false
        host.view.layoutIfNeeded()
        RunLoop.main.run(until: Date().addingTimeInterval(0.05))
        let views = Self.subviews(of: host.view).compactMap { $0 as? UIImageView }
        XCTAssertTrue(views.contains { $0.image === animated && $0.image?.images?.count == 2 }, "a UIImageView with every frame")
        window.isHidden = true
    }

    private static func subviews(of view: UIView) -> [UIView] {
        view.subviews + view.subviews.flatMap { subviews(of: $0) }
    }

    // MARK: - B: rich text

    private let body = """
        ## Yeni zonalar **açıldı**
        Bu həftədən Yasamal və Nərimanovda *40 yeni* parklanma zonası işləyir.
        ![Yeni zonaların xəritəsi](https://sdk.clomni.ai/v1/images/img_Wide498)
        - Yasamal: 22 zona
        - Nərimanov: 18 zona

        ## Necə qoşulum?
        1. Tətbiqi yeniləyin
        2. Xəritədə zonanı seçin
        3. Ödənişi təsdiqləyin
        Ətraflı: [qaydalar](https://example.com/zones)
        """

    /// The same text as Android's Sdk108SnapshotTest, its picture still loading (primary_soft at 16:9).
    func testRichText() throws {
        let fixtures = URL(fileURLWithPath: #filePath).deletingLastPathComponent().deletingLastPathComponent()
            .deletingLastPathComponent().deletingLastPathComponent().appendingPathComponent("protocol/fixtures")
        let config = try XCTUnwrap(ProtocolJSON.parseConfig(Data(contentsOf: fixtures.appendingPathComponent("42-config-example.json"))))
        let blocks = RichText.parse(body)
        XCTAssertEqual(blocks.count, 10)
        for dark in [false, true] {
            let theme = ClomniTheme.make(brand: config.brand, dark: dark)
            let scene = RichTextView(blocks: blocks, pictureLabel: "Şəkil", theme: theme, openPicture: { _ in })
                .padding(16)
                .frame(width: 390)
                .background(theme.colors.background.color)
                .environment(\.clomniLoadsRemoteImages, false)
                .environment(\.colorScheme, dark ? .dark : .light)
            let image = Snapshot.render(scene, width: 390, dark: dark)
            XCTAssertGreaterThan(image.size.height, 358 * 9 / 16, "the picture's place is kept while it loads")
            try Snapshot.assert(image, named: "rich-text" + (dark ? "-dark" : "-light"))
        }
    }

    // MARK: - The address under Home

    func testPoweredByNamesTheApp() {
        let query = URLComponents(url: PoweredByView.url, resolvingAgainstBaseURL: false)?.queryItems
        XCTAssertEqual(query?.first { $0.name == "utm_source" }?.value, "mobile_sdk")
        XCTAssertEqual(query?.first { $0.name == "utm_content" }?.value, "ios")
        XCTAssertEqual(query?.first { $0.name == "utm_campaign" }?.value, Bundle.main.bundleIdentifier)
    }
}
#endif
