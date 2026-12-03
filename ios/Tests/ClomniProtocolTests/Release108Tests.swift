import Foundation
import XCTest
@testable import ClomniProtocol

/// SDK 1.0.8's protocol (contracts A, C): the config's composer.voice, and a GIF's thumbnail (fixtures 118, 119, 123).
/// The same cases as Android's Protocol108Test.
final class Release108Tests: ProtocolTestCase {
    /// Fixture 43 (the minimal config) with its composer section replaced.
    private func composer(_ section: String) throws -> MessengerConfig.Composer {
        let minimal = String(decoding: try Fixtures.data("43-config-minimal.json"), as: UTF8.self)
        XCTAssertTrue(minimal.contains(#""composer": {}"#))
        let data = Data(minimal.replacingOccurrences(of: #""composer": {}"#, with: #""composer": "# + section).utf8)
        return try XCTUnwrap(ProtocolJSON.parseConfig(data)).composer
    }

    func testComposerVoice() throws {
        XCTAssertFalse(try composer(#"{"attachments": true, "emoji": true, "voice": false}"#).voice)
        XCTAssertTrue(try composer(#"{"attachments": true, "emoji": true, "voice": true}"#).voice)
        XCTAssertTrue(try composer("{}").voice, "absent, as from a server before 1.0.8: on")
        XCTAssertTrue(try composer(#"{"voice": "no"}"#).voice, "not a boolean: on")
        XCTAssertEqual(try composer(#"{"attachments": false, "voice": false}"#),
                       MessengerConfig.Composer(attachments: false, emoji: true, voice: false))
    }

    func testFixture118TurnsTheMicrophoneOff() throws {
        let config = try XCTUnwrap(ProtocolJSON.parseConfig(try Fixtures.data("118-config-voice-off.json")))
        XCTAssertEqual(config.composer, MessengerConfig.Composer(attachments: true, emoji: true, voice: false))
        XCTAssertEqual(log.lines, [])
    }

    /// "voice": "off" is not a boolean: the config stays, and voice stays on, as when it is absent.
    func testFixture119VoiceThatIsNotABooleanLeavesItOn() throws {
        let config = try XCTUnwrap(ProtocolJSON.parseConfig(try Fixtures.data("119-invalid-config-voice-not-boolean.json")))
        XCTAssertTrue(config.composer.voice)
        XCTAssertTrue(config.composer.attachments)
    }

    /// A GIF's thumbnail is the file itself (a resized variant keeps one frame), so the bubble moves too.
    func testFixture123AGifIsItsOwnThumbnail() throws {
        let message = try Fixtures.message("123-image-gif.json")
        guard case .image(let image) = message.content else { return XCTFail("\(message.content)") }
        let gif = URL(string: "https://app.clomni.ai/f/salam.gif")
        XCTAssertEqual(image.url, gif)
        XCTAssertEqual(image.thumbUrl, gif)
        XCTAssertEqual([image.width, image.height], [498, 280])
    }
}
