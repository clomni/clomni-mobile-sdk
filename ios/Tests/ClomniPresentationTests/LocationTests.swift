import Foundation
import XCTest
import ClomniProtocol
@testable import ClomniCore
@testable import ClomniPresentation

/// SDK 1.0.8 (contract 108B L): the row in the attachment sheet, the message in the conversation, the map's numbers.
final class LocationTests: XCTestCase {
    private let now = Date(timeIntervalSince1970: 1_790_850_720)
    private let utc = TimeZone(identifier: "UTC")!

    override func tearDown() {
        ClomniLog.reset()
        super.tearDown()
    }

    private func config(_ json: String) -> MessengerConfig { ProtocolJSON.parseConfig(Data(json.utf8))! }

    private func presenter(_ language: String = "az") -> ChatPresenter {
        ChatPresenter(strings: ClomniStrings(language: language), timeZone: utc, now: now)
    }

    private func bubbles(_ snapshot: ChatSnapshot, _ language: String = "az") -> [Bubble] {
        presenter(language).screen(snapshot).items.compactMap { if case .bubble(let bubble) = $0 { return bubble }; return nil }
    }

    /// A location message: the user's, or an operator's.
    private func message(_ content: JSONValue, from sender: String = "user") -> Message {
        Fixture.message("01-text-bot.json", [
            "id": "msg_loc", "type": "location", "content": content, "sender": ["type": .string(sender), "name": "Leyla"],
            "fallback_text": "Məkan: https://www.google.com/maps?q=40.37215,49.8432",
        ])
    }

    private func pending(_ state: PendingMessage.State = .sending, fields: [String: String] = [:]) -> PendingMessage {
        var entry = PendingMessage(
            conversationId: "conv_5521",
            message: ClientMessage(content: .location(ClientMessage.Position(lat: 40.37215, lng: 49.8432, accuracyM: 12)!)),
            preview: nil, createdAt: now)
        entry.state = state
        entry.fields = fields
        return entry
    }

    // MARK: - The row

    func testTheRowNeedsTheSwitchAndTheUsageDescription() {
        let lines = Locked<[String]>([])
        ClomniLog.handler = { level, line in lines.write { $0.append(ClomniLog.format(level, line)) } }
        XCTAssertFalse(LocationOption.offered(turnedOn: false, usageDescription: nil), "off: nothing to say about the app")
        XCTAssertFalse(LocationOption.offered(turnedOn: false, usageDescription: "Məkan"))
        XCTAssertTrue(LocationOption.offered(turnedOn: true, usageDescription: "Söhbətdə olduğunuz yeri göndərmək üçün."))
        XCTAssertEqual(lines.read { $0 }, [])
        XCTAssertFalse(LocationOption.offered(turnedOn: true, usageDescription: nil))
        XCTAssertFalse(LocationOption.offered(turnedOn: true, usageDescription: " "), "an empty text is none")
        XCTAssertEqual(lines.read { $0 }, ["[Clomni] warning: sending a location is not offered: the app's Info.plist has no "
                                           + "NSLocationWhenInUseUsageDescription"], "said once")
    }

    func testTheComposerFollowsTheSwitch() {
        func composer(_ config: MessengerConfig?) -> ChatComposer {
            var snapshot = ChatSnapshot(config: config)
            snapshot.load = .loaded
            return presenter().screen(snapshot).composer
        }
        XCTAssertTrue(composer(config(#"{"composer": {"location": true}}"#)).location)
        XCTAssertFalse(composer(config(#"{"composer": {"location": false}}"#)).location)
        XCTAssertFalse(composer(config(#"{"composer": {}}"#)).location, "absent: off")
        XCTAssertFalse(composer(nil).location, "no config yet")
    }

    // MARK: - The message

    func testTheUsersOwnLocation() throws {
        var snapshot = ChatSnapshot(config: Fixture.exampleConfig, conversation: Fixture.conversation(status: "open"), messages: [
            message(["lat": 40.37215, "lng": 49.8432, "accuracy_m": 12.4, "label": nil, "map_url": "https://app.clomni.ai/v1/maps/t"]),
        ])
        snapshot.load = .loaded
        let bubble = try XCTUnwrap(bubbles(snapshot).first)
        XCTAssertEqual(bubble.body, .location(Bubble.LocationBody(
            lat: 40.37215, lng: 49.8432, accuracyM: 12.4, title: "Məkanım", mapUrl: URL(string: "https://app.clomni.ai/v1/maps/t"),
            openUrl: URL(string: "https://maps.apple.com/?ll=40.37215,49.8432&q=M%C9%99kan%C4%B1m"))))
        XCTAssertEqual(bubble.accessibilityLabel, "Siz, 10:30: Məkanım. Dəqiqlik təxminən 12 metr. Göndərildi")
        XCTAssertEqual(bubble.copyText, "40.37215, 49.8432")
        XCTAssertEqual(bubble.deleteId, "msg_loc")
        XCTAssertTrue(bubble.replyable)
        XCTAssertEqual(bubbles(snapshot, "en").first?.accessibilityLabel, "You, 10:30: My location. Accurate to about 12 metres. Sent")
        XCTAssertEqual(bubbles(snapshot, "ru").first?.copyText, "40.37215, 49.8432")
    }

    func testAnAgentsPlace() {
        func title(_ content: JSONValue, _ language: String = "az") -> (String?, String?) {
            var snapshot = ChatSnapshot(messages: [message(content, from: "operator")])
            snapshot.load = .loaded
            let bubble = bubbles(snapshot, language).first
            guard case .location(let body)? = bubble?.body else { return (nil, nil) }
            XCTAssertNil(bubble?.deleteId, "not the user's")
            return (body.title, bubble?.accessibilityLabel)
        }
        XCTAssertEqual(title(["lat": 40, "lng": 49, "label": "Sahil bağı"]).0, "Sahil bağı")
        XCTAssertEqual(title(["lat": 40, "lng": 49, "label": "Sahil bağı"]).1, "Leyla, 10:30: Sahil bağı", "no accuracy to read")
        XCTAssertEqual(title(["lat": 40, "lng": 49]).0, "Məkan")
        XCTAssertEqual(title(["lat": 40, "lng": 49], "en").0, "Location")
        XCTAssertEqual(title(["lat": 40, "lng": 49], "ru").0, "Местоположение")
    }

    func testOnItsWay() throws {
        var snapshot = ChatSnapshot(config: Fixture.exampleConfig, conversation: Fixture.conversation(status: "open"))
        snapshot.load = .loaded
        snapshot.pending = [pending()]
        let bubble = try XCTUnwrap(bubbles(snapshot).first)
        guard case .location(let body) = bubble.body else { return XCTFail("\(bubble.body)") }
        XCTAssertEqual(body.title, "Məkanım")
        XCTAssertNil(body.mapUrl, "the server has not answered yet")
        XCTAssertEqual(bubble.status?.mark, .sending)
        XCTAssertTrue(bubble.accessibilityLabel.contains("Məkanım. Dəqiqlik təxminən 12 metr"), bubble.accessibilityLabel)
        XCTAssertEqual(bubble.copyText, "40.37215, 49.8432")
        XCTAssertEqual(bubble.deleteId, snapshot.pending[0].id)
    }

    /// The panel turned it off: the reason in words, and no retry, as it would be refused again.
    func testRefusedAsDisabled() {
        func status(_ entry: PendingMessage, _ language: String = "az") -> Bubble.Status? {
            var snapshot = ChatSnapshot(config: Fixture.exampleConfig, conversation: Fixture.conversation(status: "open"))
            snapshot.load = .loaded
            snapshot.pending = [entry]
            return bubbles(snapshot, language).first?.status
        }
        let refused = pending(.failed, fields: ["location": "disabled"])
        XCTAssertEqual(status(refused), Bubble.Status(text: "Məkan göndərmək bu tətbiqdə bağlıdır", isFailure: true, retryId: nil))
        XCTAssertEqual(status(refused, "en")?.text, "Sending a location is turned off in this app")
        XCTAssertEqual(status(refused, "ru")?.text, "Отправка местоположения в этом приложении отключена")
        let other = pending(.failed, fields: ["lat": "invalid"])
        XCTAssertEqual(status(other)?.retryId, other.id, "another refusal: sent again on a tap")
    }

    /// Answered: the word, as the server's own excerpt says it, not "Məkanım" and not the address.
    func testQuoted() {
        var snapshot = ChatSnapshot(config: Fixture.exampleConfig, conversation: Fixture.conversation(status: "open"),
                                    messages: [message(["lat": 40, "lng": 49])])
        snapshot.load = .loaded
        snapshot.replyingTo = "msg_loc"
        XCTAssertEqual(presenter().screen(snapshot).composer.quote?.excerpt, "Məkan")
        XCTAssertEqual(presenter("ru").screen(snapshot).composer.quote?.excerpt, "Местоположение")
    }

    /// In the list of conversations: the word, not the web address of the fallback text.
    func testTheListsPreview() {
        func preview(_ sender: String, _ content: JSONValue, _ language: String = "az") -> String? {
            var conversation = Fixture.conversation("conv_1", message: "01-text-bot.json")
            conversation.lastMessage = message(content, from: sender)
            return HomePresenter(strings: ClomniStrings(language: language), timeZone: utc, now: now)
                .row(conversation, config: nil)?.preview
        }
        XCTAssertEqual(preview("user", ["lat": 40, "lng": 49]), "Məkanım")
        XCTAssertEqual(preview("operator", ["lat": 40, "lng": 49]), "Məkan")
        XCTAssertEqual(preview("operator", ["lat": 40, "lng": 49, "label": "Sahil bağı"]), "Sahil bağı")
        XCTAssertEqual(preview("user", ["lat": 40, "lng": 49], "en"), "My location")
    }

    // MARK: - The map

    /// The contract's formula, at the equator, in Baku and near the poles.
    func testMetresPerPoint() {
        XCTAssertEqual(MapGeometry.metresPerPoint(latitude: 0), 1.194_329, accuracy: 0.000_01)
        XCTAssertEqual(MapGeometry.metresPerPoint(latitude: 40.37215), 0.909_903, accuracy: 0.000_01)
        XCTAssertEqual(MapGeometry.metresPerPoint(latitude: -40.37215), MapGeometry.metresPerPoint(latitude: 40.37215), accuracy: 1e-12)
        XCTAssertEqual(MapGeometry.metresPerPoint(latitude: 60), 1.194_329 / 2, accuracy: 0.000_01)
    }

    /// The whole picture is 720 pixels of zoom 18, the size the server's 2x drawing has: at the equator 430 m across.
    func testThePicturesSizeOnTheGround() {
        let world = 2 * Double.pi * 6_378_137
        XCTAssertEqual(MapGeometry.width * MapGeometry.metresPerPoint(latitude: 0), world * 720 / (256 * 262_144), accuracy: 0.001)
    }

    func testThePictureFillsItsBox() {
        XCTAssertEqual(MapGeometry.scale(width: 360, height: 216), 1)
        XCTAssertEqual(MapGeometry.scale(width: 236, height: 138), 236.0 / 360, accuracy: 1e-12, "the bubble: as wide as it is")
        XCTAssertEqual(MapGeometry.scale(width: 353, height: 230), 230.0 / 216, accuracy: 1e-12, "the sheet: as high as it is")
    }

    func testTheAccuracyCircle() {
        func radius(_ accuracy: Double?, _ latitude: Double = 0) -> Double? {
            MapGeometry.circleRadius(accuracyM: accuracy, latitude: latitude, width: 360, height: 216)
        }
        let metre = 1 / MapGeometry.metresPerPoint(latitude: 0)
        XCTAssertEqual(radius(50)!, 50 * metre, accuracy: 1e-9)
        XCTAssertNil(radius(12 / metre - 0.01), "under 12 points it hides under the pin")
        XCTAssertEqual(radius(12 / metre + 0.01)!, 12, accuracy: 0.01)
        XCTAssertNil(radius(nil))
        XCTAssertNil(radius(0))
        XCTAssertEqual(radius(5_000_000), MapGeometry.largestCircle, "a whole country: the box is covered, no more")
        XCTAssertEqual(radius(50, 90), MapGeometry.largestCircle, "at the pole a metre is no size at all")
        // In the bubble the picture is smaller, and so is the circle.
        XCTAssertEqual(MapGeometry.circleRadius(accuracyM: 50, latitude: 0, width: 236, height: 138)!, 50 * metre * 236 / 360,
                       accuracy: 1e-9)
    }

    func testTheDistanceBetweenTwoPlaces() {
        func fix(_ lat: Double, _ lng: Double) -> PositionFix { PositionFix(lat: lat, lng: lng, accuracyM: 5, takenAt: now)! }
        XCTAssertEqual(MapGeometry.metres(from: fix(40, 49), to: fix(40, 49)), 0)
        XCTAssertEqual(MapGeometry.metres(from: fix(40, 49), to: fix(40.001, 49)), 111.3, accuracy: 0.1)
        XCTAssertEqual(MapGeometry.metres(from: fix(60, 49), to: fix(60, 49.001)), 55.7, accuracy: 0.1)
    }

    func testAppleMapsLink() {
        XCTAssertEqual(MapLink.appleMaps(lat: -0.00001, lng: 49.8432, label: "Ev + iş & bağ")?.absoluteString,
                       "https://maps.apple.com/?ll=-0.00001,49.8432&q=Ev%20%2B%20i%C5%9F%20%26%20ba%C4%9F")
    }

    func testAccuracyInWords() {
        XCTAssertEqual(ClomniStrings(language: "az").accuracy(12.4), "Dəqiqlik təxminən 12 metr")
        XCTAssertEqual(ClomniStrings(language: "ru").accuracy(0.2), "Точность примерно 1 м")
        XCTAssertEqual(ClomniStrings(language: "en").accuracy(64.6), "Accurate to about 65 metres")
    }

    /// The contract's table, letter for letter (TextTests reads protocol/strings.json's).
    func testTheContractsTexts() {
        let table: [(ClomniStrings.Key, String, String, String)] = [
            (.locationRow, "Məkanım", "My location", "Моё местоположение"),
            (.locationTitle, "Məkanınız", "Your location", "Ваше местоположение"),
            (.locationFinding, "Məkan müəyyən edilir…", "Finding your location…", "Определяем местоположение…"),
            (.locationAccuracy, "Dəqiqlik təxminən %d metr", "Accurate to about %d metres", "Точность примерно %d м"),
            (.locationRough, "Məkan təxminidir. Açıq yerdə yenidən yoxlayın.",
             "The location is approximate. Try again outdoors.", "Местоположение приблизительное. Попробуйте ещё раз на улице."),
            (.locationAgain, "Yenidən yoxla", "Try again", "Проверить ещё раз"),
            (.locationSend, "Məkanı göndər", "Send location", "Отправить местоположение"),
            (.locationDenied, "Məkana icazə verilməyib. Telefonun ayarlarından icazə verin.",
             "Location access is off for this app. Allow it in Settings.", "Нет доступа к местоположению. Разрешите его в настройках."),
            (.locationOff, "Telefonda məkan söndürülüb. Ayarlardan açın.",
             "Location is turned off on the phone. Turn it on in Settings.",
             "Геолокация на телефоне выключена. Включите её в настройках."),
            (.locationFailed, "Məkan müəyyən olunmadı. Yenidən yoxlayın.", "Your location was not found. Try again.",
             "Не удалось определить местоположение. Попробуйте ещё раз."),
            (.locationDisabled, "Məkan göndərmək bu tətbiqdə bağlıdır", "Sending a location is turned off in this app",
             "Отправка местоположения в этом приложении отключена"),
            (.locationMessage, "Məkan", "Location", "Местоположение"),
            (.locationAsk, "Məkanımı göndər", "Send my location", "Отправить моё местоположение"),
        ]
        for (key, az, en, ru) in table {
            XCTAssertEqual(ClomniStrings(language: "az")[key], az)
            XCTAssertEqual(ClomniStrings(language: "en")[key], en)
            XCTAssertEqual(ClomniStrings(language: "ru")[key], ru)
        }
    }

    // MARK: - Sending

    @MainActor
    func testTheControllerSendsIt() async {
        let source = FakeChat()
        let chat = ChatController(source: source, conversationId: "conv_5521", language: "az", timeZone: utc, now: { [now] in now })
        var sounds: [ChatSound] = []
        chat.playSound = { sounds.append($0) }
        await chat.load()
        let fix = PositionFix(lat: 40.37215, lng: 49.8432, accuracyM: 12, takenAt: now, simulated: true)!
        let picture = await chat.mapPicture(fix)
        XCTAssertEqual(picture, Data("png".utf8))
        let refused = await chat.sendLocation(fix)
        XCTAssertNil(refused)
        let calls = await source.calls
        XCTAssertEqual(calls.suffix(2), ["map 40.37215 49.8432", "location 40.37215 49.8432 12.0"])
        let queued = await source.outbox.last?.message.content
        XCTAssertEqual(queued, .location(ClientMessage.Position(lat: 40.37215, lng: 49.8432, accuracyM: 12, capturedAt: now,
                                                                simulated: true)!))
        XCTAssertEqual(sounds, [.sent])
    }

    /// From the button under a question it answers no message, and the quote over the field waits for the next.
    @MainActor
    func testAnAnswerToTheQuestionQuotesNothing() async {
        let source = FakeChat()
        let fromLeyla = Fixture.message("02-text-operator-markdown.json")
        await source.set([fromLeyla])
        let chat = ChatController(source: source, conversationId: "conv_5521", language: "az", timeZone: utc, now: { [now] in now })
        await chat.load()
        chat.reply(to: fromLeyla.id)
        let fix = PositionFix(lat: 40.37215, lng: 49.8432, accuracyM: 12, takenAt: now)!
        let refused = await chat.sendLocation(fix, answering: true)
        XCTAssertNil(refused)
        XCTAssertEqual(chat.screen.composer.quote?.messageId, fromLeyla.id)
        _ = await chat.sendLocation(fix)
        XCTAssertNil(chat.screen.composer.quote)
        let calls = await source.calls
        XCTAssertEqual(calls.filter { $0.hasPrefix("location") },
                       ["location 40.37215 49.8432 12.0", "location 40.37215 49.8432 12.0 ↩ \(fromLeyla.id)"])
    }
}

/// Which of the phone's answers is sent.
final class PositionSearchTests: XCTestCase {
    private let start = Date(timeIntervalSince1970: 1_797_505_385)

    private func fix(_ accuracy: Double, at seconds: Double, lat: Double = 40) -> PositionFix {
        PositionFix(lat: lat, lng: 49, accuracyM: accuracy, takenAt: start.addingTimeInterval(seconds))!
    }

    /// Offers `fixes` a moment after each was taken (from before the search: as it starts).
    private func search(_ fixes: PositionFix...) -> PositionSearch {
        var search = PositionSearch(startedAt: start)
        for fix in fixes { _ = search.offer(fix, now: max(start, fix.takenAt)) }
        return search
    }

    func testAnAnswerThatIsNone() {
        XCTAssertNil(PositionFix(lat: 40, lng: 49, accuracyM: -1, takenAt: start), "CoreLocation's \"no position\"")
        XCTAssertNil(PositionFix(lat: 91, lng: 49, accuracyM: 5, takenAt: start))
        XCTAssertNil(PositionFix(lat: 40, lng: -181, accuracyM: 5, takenAt: start))
        XCTAssertNil(PositionFix(lat: .nan, lng: 49, accuracyM: 5, takenAt: start))
        XCTAssertNil(PositionFix(lat: 40, lng: 49, accuracyM: .infinity, takenAt: start))
        XCTAssertNotNil(PositionFix(lat: 90, lng: 180, accuracyM: 0, takenAt: start))
    }

    func testTheMostAccurateWins() {
        XCTAssertNil(search().best)
        XCTAssertEqual(search(fix(65, at: 1), fix(30, at: 3), fix(48, at: 5)).best, fix(30, at: 3))
        XCTAssertEqual(search(fix(30, at: 3), fix(30, at: 5)).best, fix(30, at: 5), "equally sure: the newer")
        XCTAssertEqual(search(fix(30, at: 5), fix(30, at: 3)).best, fix(30, at: 5))
        XCTAssertEqual(search(fix(1_500, at: 1)).best, fix(1_500, at: 1), "an approximate permission's answer is one")
    }

    /// The last known position: under 30 s old and within 50 m, both.
    func testAnOldPosition() {
        XCTAssertEqual(search(fix(50, at: -29.9)).best, fix(50, at: -29.9))
        XCTAssertNil(search(fix(50, at: -30)).best, "30 s old")
        XCTAssertNil(search(fix(50.1, at: -1)).best, "over 50 m")
        XCTAssertNil(search(fix(5, at: -3_600)).best, "an hour old, however sure")
        // It ages while the search goes on.
        var late = PositionSearch(startedAt: start)
        XCTAssertFalse(late.offer(fix(10, at: -20), now: start.addingTimeInterval(12)))
    }

    /// A good new answer takes an old one's place though the old one was surer: the user may have walked on.
    func testANewAnswerTakesAnOldOnesPlace() {
        XCTAssertEqual(search(fix(5, at: -20), fix(20, at: 2)).best, fix(20, at: 2))
        XCTAssertEqual(search(fix(5, at: -20), fix(65, at: 2)).best, fix(5, at: -20), "a poor one does not")
    }

    func testGoodEnoughEndsIt() {
        XCTAssertTrue(search(fix(20, at: 1)).isGoodEnough)
        XCTAssertFalse(search(fix(20.1, at: 1)).isGoodEnough)
        XCTAssertFalse(search(fix(5, at: -2)).isGoodEnough, "an old one shows at once, the phone looks on")
        XCTAssertFalse(search().isGoodEnough)
    }

    /// "Precise Location" off for the app: iOS says the area only, worked out some minutes ago perhaps. It is taken, and
    /// it is the end of the search; one older than 20 minutes is not where the user is.
    func testOnlyTheArea() {
        var search = PositionSearch(startedAt: start, areaOnly: true)
        XCTAssertFalse(search.offer(fix(5_000, at: -1_200), now: start))
        XCTAssertFalse(search.isGoodEnough)
        XCTAssertTrue(search.offer(fix(5_000, at: -1_199), now: start))
        XCTAssertTrue(search.isGoodEnough)
        XCTAssertEqual(search.best, fix(5_000, at: -1_199))
    }
}

/// The phone's location service, the test's hand on it.
@MainActor
final class FakePosition: PositionSource {
    var onAccessChanged: (() -> Void)?
    var onFix: ((PositionFix) -> Void)?
    var answer = PositionAccess.granted
    var areaOnly = false
    private(set) var log: [String] = []

    func access() async -> PositionAccess { answer }
    func ask() { log.append("ask") }
    func start() { log.append("start") }
    func stop() { log.append("stop") }
}

/// From the tap on "Məkanım" to the position that is sent.
@MainActor
final class LocationPickerTests: XCTestCase {
    private let start = Date(timeIntervalSince1970: 1_797_505_385)
    private let phone = FakePosition()
    /// The search's 15 s, and the map's pause.
    private let limit = ManualTimer()
    private let pause = ManualTimer()
    private let maps = Maps()
    private var made = 0

    /// The server's maps: asked for which places, and what it answers.
    private actor Maps {
        private(set) var asked: [Double] = []
        private var answer: Data? = Data("png".utf8)

        func set(_ answer: Data?) { self.answer = answer }

        func picture(_ fix: PositionFix) -> Data? {
            asked.append(fix.lat)
            return answer.map { $0 + Data(String(fix.lat).utf8) }
        }
    }

    private func picker() -> LocationPicker {
        let (limit, pause, maps, start) = (limit, pause, maps, start)
        return LocationPicker(
            makeSource: { [weak self] in
                self?.made += 1
                return self?.phone ?? FakePosition()
            },
            loadMap: { await maps.picture($0) }, now: { start },
            sleep: { seconds in
                if seconds == PositionSearch.limit { try await limit.sleep(seconds) } else { try await pause.sleep(seconds) }
            })
    }

    private func fix(_ accuracy: Double, lat: Double = 40, at seconds: Double = 1) -> PositionFix {
        PositionFix(lat: lat, lng: 49, accuracyM: accuracy, takenAt: start.addingTimeInterval(seconds))!
    }

    private func picture(_ lat: Double) -> Data { Data("png".utf8) + Data(String(lat).utf8) }

    func testNothingHappensBeforeTheTap() {
        let picker = picker()
        XCTAssertEqual(made, 0, "the phone's service is made on the tap")
        XCTAssertEqual(picker.state, .closed)
        picker.again()
        picker.returned()
        XCTAssertNil(picker.confirm())
        picker.close()
        XCTAssertEqual(made, 0)
        XCTAssertEqual(phone.log, [])
    }

    func testFromTheTapToAGoodPosition() async {
        let picker = picker()
        var states: [LocationPicker.State] = []
        picker.onChange = { [weak picker] in if let state = picker?.state { states.append(state) } }
        picker.begin()
        XCTAssertFalse(picker.isOpen, "the sheet comes after the permission")
        await picker.checking?.value
        XCTAssertEqual(picker.state, .finding)
        XCTAssertTrue(picker.isOpen)
        XCTAssertNil(picker.confirm(), "nothing to send yet")

        phone.onFix?(fix(65))
        XCTAssertEqual(picker.state, .found(fix(65), searching: true), "shown and sendable at once")
        phone.onFix?(fix(80))
        XCTAssertEqual(picker.state, .found(fix(65), searching: true), "a worse one changes nothing")
        phone.onFix?(fix(12, lat: 40.001))
        XCTAssertEqual(picker.state, .found(fix(12, lat: 40.001), searching: false), "good enough: the phone stops looking")
        XCTAssertEqual(phone.log, ["start", "stop"])
        await picker.mapping?.value
        XCTAssertEqual(picker.map, picture(40.001))
        let asked = await maps.asked
        XCTAssertEqual(asked, [40.001], "the first place was passed before its map was asked for")

        phone.onFix?(fix(3, lat: 41))
        XCTAssertEqual(picker.state, .found(fix(12, lat: 40.001), searching: false), "what the user sees is what they send")
        XCTAssertEqual(picker.confirm(), fix(12, lat: 40.001))
        XCTAssertEqual(picker.state, .closed)
        XCTAssertNil(picker.map)
        XCTAssertNil(phone.onFix)
        XCTAssertEqual(states.map(\.name), ["asking", "finding", "found", "found", "found", "closed"], "the map is a change too")
    }

    /// What opened the sheet is known until it opens again: the position is sent after it has closed.
    func testWhatOpenedIt() async {
        let picker = picker()
        picker.begin(answering: true)
        await picker.checking?.value
        picker.begin()
        XCTAssertTrue(picker.answersQuestion, "already open: nothing changes")
        phone.onFix?(fix(10))
        XCTAssertNotNil(picker.confirm())
        XCTAssertTrue(picker.answersQuestion)
        picker.begin()
        XCTAssertFalse(picker.answersQuestion)
        picker.close()
    }

    /// The system's question, once, though the phone says "undecided" again while it is on the screen.
    func testTheQuestion() async {
        phone.answer = .undecided
        let picker = picker()
        picker.begin()
        await picker.checking?.value
        XCTAssertEqual(phone.log, ["ask"])
        phone.onAccessChanged?()
        await picker.checking?.value
        XCTAssertEqual(phone.log, ["ask"])
        XCTAssertEqual(picker.state, .asking)
        phone.answer = .granted
        phone.onAccessChanged?()
        await picker.checking?.value
        XCTAssertEqual(picker.state, .finding)
        XCTAssertEqual(phone.log, ["ask", "start"])
        // Told again while it looks: it looks on.
        phone.onAccessChanged?()
        await picker.checking?.value
        XCTAssertEqual(phone.log, ["ask", "start"])
    }

    func testRefusedThenAllowedInSettings() async {
        phone.answer = .undecided
        let picker = picker()
        picker.begin()
        await picker.checking?.value
        phone.answer = .denied
        phone.onAccessChanged?()
        await picker.checking?.value
        XCTAssertEqual(picker.state, .denied)
        XCTAssertTrue(picker.isOpen, "the sheet says so")
        XCTAssertFalse(phone.log.contains("start"), "nothing is read")
        picker.returned()
        await picker.checking?.value
        XCTAssertEqual(picker.state, .denied, "back without allowing it")
        phone.answer = .granted
        picker.returned()
        await picker.checking?.value
        XCTAssertEqual(picker.state, .finding)
    }

    func testLocationSwitchedOffOnThePhone() async {
        phone.answer = .off
        let picker = picker()
        picker.begin()
        await picker.checking?.value
        XCTAssertEqual(picker.state, .off)
        XCTAssertFalse(phone.log.contains("ask"), "no question can be asked then")
        phone.answer = .undecided
        picker.returned()
        await picker.checking?.value
        XCTAssertTrue(phone.log.contains("ask"), "switched on: now the question")
    }

    func testNotFoundInTimeThenAgain() async {
        let picker = picker()
        picker.begin()
        await picker.checking?.value
        await limit.waitForSleepers(1)
        let asked = await limit.durations
        XCTAssertEqual(asked, [15])
        await limit.fire()
        await picker.limit?.value
        XCTAssertEqual(picker.state, .failed)
        XCTAssertEqual(phone.log, ["start", "stop"])
        picker.again()
        XCTAssertEqual(picker.state, .finding)
        XCTAssertEqual(phone.log, ["start", "stop", "start"])
        phone.onFix?(fix(10))
        XCTAssertEqual(picker.state, .found(fix(10), searching: false))
    }

    /// 15 s with only a rough answer: that is it, and the user may look again or send it.
    func testARoughPositionAtTheEnd() async {
        let picker = picker()
        picker.begin()
        await picker.checking?.value
        phone.onFix?(fix(1_200))
        await limit.waitForSleepers(1)
        await limit.fire()
        await picker.limit?.value
        XCTAssertEqual(picker.state, .found(fix(1_200), searching: false))
        picker.again()
        XCTAssertEqual(picker.state, .finding, "the rough one is dropped")
        XCTAssertNil(picker.map)
    }

    /// "Precise Location" off for the app: the phone's first answer is all there will be, so nobody waits 15 s for it.
    func testOnlyTheArea() async {
        phone.areaOnly = true
        let picker = picker()
        picker.begin()
        await picker.checking?.value
        phone.onFix?(fix(4_000))
        XCTAssertEqual(picker.state, .found(fix(4_000), searching: false))
        XCTAssertEqual(phone.log, ["start", "stop"])
    }

    /// The sheet closed in the middle: the phone stops looking, and what still comes is not taken.
    func testClosingStopsEverything() async {
        let picker = picker()
        picker.begin()
        await picker.checking?.value
        phone.onFix?(fix(65))
        let late = phone.onFix
        let (limitTask, map) = (picker.limit, picker.mapping)
        picker.close()
        XCTAssertEqual(phone.log, ["start", "stop"])
        XCTAssertEqual(picker.state, .closed)
        late?(fix(5))
        XCTAssertEqual(picker.state, .closed)
        await limit.waitForSleepers(1)
        await limit.fire()
        await limitTask?.value
        await pause.waitForSleepers(1)
        await pause.fire()
        await map?.value
        XCTAssertEqual(picker.state, .closed)
        XCTAssertNil(picker.map)
        let asked = await maps.asked
        XCTAssertEqual(asked, [], "no map of a place the user did not go on with")
        XCTAssertNil(picker.confirm())
    }

    func testClosedWhileTheQuestionIsOnTheScreen() async {
        phone.answer = .undecided
        let picker = picker()
        picker.begin()
        picker.close()
        await picker.checking?.value
        XCTAssertEqual(picker.state, .closed)
        XCTAssertEqual(phone.log.filter { $0 != "stop" }, [], "not asked after all")
    }

    /// While the phone looks on, a map only for a place that moved, half a second after the last better answer.
    func testTheMapWaitsForThePlaceToSettle() async {
        let picker = picker()
        picker.begin()
        await picker.checking?.value
        phone.onFix?(fix(90))
        await pause.waitForSleepers(1)
        let durations = await pause.durations
        XCTAssertEqual(durations, [0.5])
        await pause.fire()
        await picker.mapping?.value
        XCTAssertEqual(picker.map, picture(40))
        phone.onFix?(fix(60, lat: 40.000_05))
        XCTAssertEqual(picker.state, .found(fix(60, lat: 40.000_05), searching: true))
        await picker.mapping?.value
        var asked = await maps.asked
        XCTAssertEqual(asked, [40], "5 m away: the same map")
        XCTAssertEqual(picker.mapCenter, fix(90))
        phone.onFix?(fix(15, lat: 40.000_08))
        await picker.mapping?.value
        asked = await maps.asked
        XCTAssertEqual(asked, [40, 40.000_08], "the position that is sent has its own")
        XCTAssertEqual(picker.map, picture(40.000_08))
        XCTAssertEqual(picker.mapCenter, fix(15, lat: 40.000_08))
        picker.close()
        XCTAssertNil(picker.mapCenter)
    }

    func testNoMapIsNoObstacle() async {
        await maps.set(nil)
        let picker = picker()
        picker.begin()
        await picker.checking?.value
        phone.onFix?(fix(10))
        await picker.mapping?.value
        XCTAssertNil(picker.map)
        XCTAssertEqual(picker.confirm(), fix(10))
    }
}

private extension LocationPicker.State {
    var name: String {
        switch self {
        case .closed: return "closed"
        case .asking: return "asking"
        case .finding: return "finding"
        case .found: return "found"
        case .failed: return "failed"
        case .denied: return "denied"
        case .off: return "off"
        }
    }
}
