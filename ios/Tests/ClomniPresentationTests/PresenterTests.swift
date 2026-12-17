import Foundation
import XCTest
import ClomniProtocol
@testable import ClomniPresentation

/// Reads protocol/fixtures from the repository, like the protocol tests.
enum Fixture {
    static let directory = URL(fileURLWithPath: #filePath).deletingLastPathComponent().deletingLastPathComponent()
        .deletingLastPathComponent().deletingLastPathComponent().appendingPathComponent("protocol/fixtures")

    static func data(_ name: String) -> Data {
        (try? Data(contentsOf: directory.appendingPathComponent(name))) ?? Data()
    }

    static var exampleConfig: MessengerConfig { ProtocolJSON.parseConfig(data("42-config-example.json"))! }
    static var minimalConfig: MessengerConfig { ProtocolJSON.parseConfig(data("43-config-minimal.json"))! }

    /// A conversation whose last message is the fixture `message` (created at 2026-10-01T10:30Z, or `at`), its JSON
    /// changed by `edit`.
    static func conversation(_ id: String, message: String?, unread: Int = 0, assignee: String? = nil,
                             at: String = "2026-10-01T10:30:00Z", edit: (String) -> String = { $0 }) -> Conversation {
        var last = "null"
        if let message {
            last = edit(String(decoding: data(message), as: UTF8.self)
                .replacingOccurrences(of: #""created_at": "[^"]*""#, with: #""created_at": "\#(at)""#, options: .regularExpression))
        }
        let person = assignee.map { #"{"name":"\#($0)","avatar_url":"https://app.clomni.ai/a/\#($0.lowercased()).png"}"# } ?? "null"
        let json = #"{"id":"\#(id)","status":"open","assignee":\#(person),"unread_count":\#(unread),"last_message":\#(last),"created_at":"2026-09-30T08:00:00Z"}"#
        return ProtocolJSON.parseConversation(Data(json.utf8))!
    }
}

final class PresenterTests: XCTestCase {
    /// 2026-10-01T10:32Z: two minutes after the fixtures' messages.
    private let now = Date(timeIntervalSince1970: 1_790_850_720)
    private let utc = TimeZone(identifier: "UTC")!

    private func presenter(_ language: String = "az", config: MessengerConfig? = Fixture.exampleConfig) -> HomePresenter {
        HomePresenter(strings: ClomniStrings(language: language, overrides: config?.strings ?? [:]), timeZone: utc, now: now)
    }

    private func snapshot(_ config: MessengerConfig? = Fixture.exampleConfig, _ conversations: [Conversation] = [],
                          user: String? = "Aysel Məmmədova") -> MessengerSnapshot {
        var snapshot = MessengerSnapshot(config: config, conversations: conversations, userName: user)
        snapshot.configLoad = .loaded
        snapshot.conversationsLoad = .loaded
        return snapshot
    }

    func testHeader() throws {
        let header = presenter().home(snapshot()).header
        XCTAssertEqual(header.brandName, "Example")
        XCTAssertEqual(header.brandInitial, "E")
        XCTAssertEqual(header.logoUrl?.absoluteString, "https://app.clomni.ai/v1/images/img_Lq3T8vXw2KpA9mZc4RbN")
        XCTAssertNil(header.logoDarkUrl, "dark mode keeps the logo")
        XCTAssertEqual(header.style, .gradient)
        XCTAssertFalse(header.glow)
        XCTAssertNil(header.wordmark, "fixture 42 has no wordmark: the logo and the name")
        XCTAssertEqual(header.titleSize, HomeScreen.TitleSize(scale: 100))
        XCTAssertEqual(header.logoHeight, 32)
        XCTAssertEqual(header.teamAvatars.count, 3)
        // The default greets by the first name; the panel can choose {name}, the whole name.
        XCTAssertEqual(header.greeting, "Salam, Aysel")
        let whole = try XCTUnwrap(ProtocolJSON.parseConfig(Data(#"{"strings":{"greeting_line1":"Salam, {name}!"}}"#.utf8)))
        XCTAssertEqual(presenter(config: whole).home(snapshot(whole)).header.greeting, "Salam, Aysel Məmmədova!")
        XCTAssertEqual(header.title, "Bizdən nəsə soruşun", "the panel's text")
        XCTAssertEqual(header.closeLabel, "Bağla")

        XCTAssertEqual(presenter().home(snapshot(user: nil)).header.greeting, "Salam")
        XCTAssertEqual(presenter().home(snapshot(user: "   ")).header.greeting, "Salam")
        // The server sends strings in one language (fixture 42: az); with none, the SDK's own in the user's.
        let none = Fixture.minimalConfig
        // The SDK's own texts have no emoji (DESIGN-PASS 3).
        XCTAssertEqual(presenter("en", config: none).home(snapshot(none, user: "Aysel")).header.greeting, "Hi, Aysel")
        XCTAssertEqual(presenter("ru", config: none).home(snapshot(none, user: nil)).header.greeting, "Здравствуйте")
        XCTAssertEqual(presenter(config: none).home(snapshot(none, user: nil)).header.greeting, "Salam")
        for language in ["az", "en", "ru"] {
            let strings = ClomniStrings(language: language)
            for key in ClomniStrings.Key.allCases {
                XCTAssertFalse(strings[key].unicodeScalars.contains { $0.properties.isEmojiPresentation }, "\(language) \(key)")
                XCTAssertFalse(strings[key].contains("—"), "\(language) \(key): no long dash")
            }
        }

        let minimal = presenter(config: Fixture.minimalConfig).home(snapshot(Fixture.minimalConfig)).header
        XCTAssertEqual(minimal.title, "Necə kömək edə bilərik?", "the SDK's text when the config has none")
        XCTAssertNil(minimal.logoUrl)
        XCTAssertEqual(minimal.brandInitial, "C")
    }

    func testCardsFollowTheConfig() {
        let operatorReply = Fixture.conversation("conv_1", message: "02-text-operator-markdown.json", unread: 1)
        let example = presenter().home(snapshot(Fixture.exampleConfig, [operatorReply]))
        XCTAssertEqual(example.phase, .ready)
        XCTAssertEqual(example.newConversation?.title, "Bizə mesaj göndərin")
        XCTAssertEqual(example.newConversation?.subtitle, "Adətən bir neçə dəqiqəyə cavab veririk")
        XCTAssertEqual(example.newConversation?.accessibilityLabel,
                       "Bizə mesaj göndərin. Adətən bir neçə dəqiqəyə cavab veririk")
        XCTAssertEqual(example.recent?.label, "Ən son mesaj")
        XCTAssertEqual(example.channels?.label, "Bizi izləyin")
        XCTAssertEqual(example.channels?.items.map(\.accessibilityLabel), ["Instagram", "WhatsApp", "LinkedIn", "E-poçt"])
        XCTAssertNil(example.offline)
        XCTAssertNil(example.failure)

        // Minimal config: only "new conversation"; no channels, so no "Bizi izləyin"; the team hidden.
        let minimal = presenter(config: Fixture.minimalConfig).home(snapshot(Fixture.minimalConfig, [operatorReply]))
        XCTAssertEqual(minimal.newConversation?.subtitle, "Adətən bir neçə dəqiqəyə cavab veririk")
        XCTAssertNil(minimal.recent, "the config does not list recent_conversation")
        XCTAssertNil(minimal.channels)
        XCTAssertTrue(minimal.header.teamAvatars.isEmpty)
        // No reply time at all: the card has no second line.
        let silent = ProtocolJSON.parseConfig(Data(#"{"brand":{"name":"Example"}}"#.utf8))
        XCTAssertNil(presenter(config: silent).home(snapshot(silent)).newConversation?.subtitle)
    }

    /// home.title_size and the full logo (DESIGN-PASS; APPEARANCE-CONTRACT § 4a).
    func testTitleSizeAndWordmark() throws {
        XCTAssertEqual([85, 100, 120].map { HomeScreen.TitleSize(scale: $0) }.map { [$0.greeting, $0.title] },
                       [[23.8, 23.8], [28, 28], [33.6, 33.6]])
        XCTAssertEqual(HomeScreen.TitleSize(scale: 50).title, 19.6, accuracy: 0.001, "70% at least")
        XCTAssertEqual(HomeScreen.TitleSize(scale: 200).title, 39.2, accuracy: 0.001, "140% at most")
        XCTAssertEqual(HomeScreen.TitleSize.lineHeight, 1.2)
        let large = try XCTUnwrap(ProtocolJSON.parseConfig(Data(##"""
            {"brand":{"name":"Clomni","logo_style":"wordmark","wordmark_url":"https://app.clomni.ai/v1/images/img_w"},
             "home":{"title_scale":120}}
            """##.utf8)))
        let header = presenter(config: large).home(snapshot(large)).header
        XCTAssertEqual(header.titleSize, HomeScreen.TitleSize(scale: 120))
        let wordmark = try XCTUnwrap(ProtocolJSON.parseConfig(try Fixture.data("59-config-wordmark.json").isEmpty ? Data()
            : Fixture.data("59-config-wordmark.json")))
        XCTAssertEqual(presenter(config: wordmark).home(snapshot(wordmark)).header.logoHeight, 44.8, accuracy: 0.001,
                       "32 at 140%")
        XCTAssertEqual(header.wordmark, HomeScreen.Wordmark(url: URL(string: "https://app.clomni.ai/v1/images/img_w")!,
                                                            darkUrl: nil))
        XCTAssertEqual(header.brandName, "Clomni", "for the fallback and VoiceOver")
        XCTAssertNil(presenter(config: nil).home(snapshot(nil)).header.wordmark)
    }

    /// More channels than fit a row continue on the next one instead of running past the card.
    func testChannelRows() throws {
        let types = ["instagram", "whatsapp", "telegram", "facebook", "messenger", "linkedin", "youtube", "tiktok", "x"]
        let channels = types.map { #"{"type":"\#($0)","url":"https://\#($0).com/example"}"# }.joined(separator: ",")
        let config = try XCTUnwrap(ProtocolJSON.parseConfig(Data(##"""
            {"brand":{"name":"Example","primary_color":"#1F9D63"},"home":{"channels":[\##(channels)]}}
            """##.utf8)))
        let card = try XCTUnwrap(presenter(config: config).home(snapshot(config)).channels)
        XCTAssertEqual(card.items.map(\.url.host), ["instagram.com", "whatsapp.com", "telegram.com", "facebook.com", "messenger.com"],
                       "at most five, in the panel's order")
        XCTAssertEqual(card.rows().map(\.count), [4, 1], "five circles do not fit the narrowest card")
        XCTAssertEqual(card.rows(of: 5).map(\.count), [5])
        XCTAssertEqual(card.rows().flatMap { $0 }, card.items, "in their order")
        XCTAssertEqual(card.rows(of: 0).count, 5, "never zero per row")
        XCTAssertEqual(HomeScreen.ChannelsCard(label: "x", items: []).rows(), [])
    }

    /// Config v2: what the panel publishes reaches Home (APPEARANCE-CONTRACT § 1, § 4).
    func testAppearanceFromThePanel() throws {
        let example = presenter().home(snapshot(Fixture.exampleConfig, [Fixture.conversation("conv_1", message: "02-text-operator-markdown.json")]))
        XCTAssertEqual(example.order, [.messages, .recent, .send, .channels])
        XCTAssertEqual(example.poweredBy, "Powered by", "the wordmark follows it")

        let json = ##"""
            {"brand":{"name":"Example","primary_color":"#1F9D63","logo_url":"https://app.clomni.ai/v1/images/logo",
                      "header_style":"image","header_image_url":"https://app.clomni.ai/v1/images/head","glow":true},
             "team":{"show":false,"avatars":["https://app.clomni.ai/a/leyla.png"],"reply_time":"Tez",
                     "reply_time_offline":"Səhər cavab veririk","office_hours":{"open_now":false}},
             "bot":{"name":"Clomni","avatar_url":null},
             "home":{"cards":["channels","recent","send"],"channels":[{"type":"instagram","url":"https://instagram.com/example"}]},
             "strings":{"greeting_line1":"Xoş gəldin, {first_name}!","greeting_line2":"Sualınız var?",
                        "send_card_title":"Yazın"},
             "powered_by":false}
            """##
        let config = try XCTUnwrap(ProtocolJSON.parseConfig(Data(json.utf8)))
        let home = presenter(config: config).home(snapshot(config, [Fixture.conversation("conv_1", message: "02-text-operator-markdown.json")]))
        XCTAssertEqual(home.order, [.messages, .channels, .recent, .send], "the panel's order")
        XCTAssertNil(home.poweredBy, "the plan turned it off")
        XCTAssertEqual(home.header.style, .image(URL(string: "https://app.clomni.ai/v1/images/head")!))
        XCTAssertTrue(home.header.glow)
        XCTAssertEqual(home.header.teamAvatars, [], "team.show false")
        XCTAssertEqual(home.header.greeting, "Xoş gəldin, Aysel!")
        XCTAssertEqual(home.header.title, "Sualınız var?")
        XCTAssertEqual(home.newConversation?.title, "Yazın")
        XCTAssertEqual(home.newConversation?.subtitle, "Səhər cavab veririk", "the office is closed")

        // Without a recent conversation or channels, those cards are not in the order at all.
        let bare = presenter(config: config).home(snapshot(config))
        XCTAssertEqual(presenter(config: config).home(snapshot(config, [])).order, [.messages, .channels, .send])
        XCTAssertNil(bare.recent)
        // An image style without its picture is the gradient.
        let noPicture = try XCTUnwrap(ProtocolJSON.parseConfig(Data(#"{"brand":{"header_style":"image"}}"#.utf8)))
        XCTAssertEqual(presenter(config: noPicture).home(snapshot(noPicture)).header.style, .gradient)
        let solid = try XCTUnwrap(ProtocolJSON.parseConfig(Data(#"{"brand":{"header_style":"solid"}}"#.utf8)))
        XCTAssertEqual(presenter(config: solid).home(snapshot(solid)).header.style, .solid)
    }

    func testRecentMessageIsHiddenWithoutAConversation() {
        XCTAssertNil(presenter().home(snapshot(Fixture.exampleConfig, [])).recent)
        let empty = Fixture.conversation("conv_new", message: nil)
        XCTAssertNil(presenter().home(snapshot(Fixture.exampleConfig, [empty])).recent, "nothing written in it yet")
    }

    func testRecentMessageRow() throws {
        let fromOperator = Fixture.conversation("conv_1", message: "02-text-operator-markdown.json", unread: 2)
        let row = try XCTUnwrap(presenter().home(snapshot(Fixture.exampleConfig, [fromOperator])).recent?.row)
        XCTAssertEqual(row.id, "conv_1")
        XCTAssertEqual(row.preview, "Gedişinizi yoxladıq. Balansınıza 2 AZN qaytarıldı. Ətraflı: şərtlər")
        XCTAssertEqual(row.detail, "Leyla · 2 dəq")
        XCTAssertEqual(row.initial, "L")
        XCTAssertEqual(row.avatarUrl?.absoluteString, "https://app.clomni.ai/a/leyla.png")
        XCTAssertTrue(row.unread)
        XCTAssertEqual(row.accessibilityLabel,
                       "Leyla, 2 dəq: Gedişinizi yoxladıq. Balansınıza 2 AZN qaytarıldı. Ətraflı: şərtlər. Oxunmamış")

        // The user wrote last: "Siz", next to the company's logo, never the operator's face (CM-087: it read as if
        // Rauf had written it).
        let fromUser = Fixture.conversation("conv_2", message: "03-text-user.json", assignee: "Rauf",
                                            at: "2026-10-01T10:31:50Z")
        let mine = try XCTUnwrap(presenter().row(fromUser, config: Fixture.exampleConfig))
        XCTAssertEqual(mine.detail, "Siz · indi")
        XCTAssertEqual(mine.initial, "E")
        XCTAssertEqual(mine.avatarUrl?.absoluteString, "https://app.clomni.ai/v1/images/img_Lq3T8vXw2KpA9mZc4RbN")
        XCTAssertFalse(mine.unread)
        XCTAssertFalse(mine.accessibilityLabel.contains("Oxunmamış"))
        let noLogo = try XCTUnwrap(presenter(config: Fixture.minimalConfig).row(fromUser, config: Fixture.minimalConfig))
        XCTAssertNil(noLogo.avatarUrl, "no logo: the company's initial, still not Rauf's picture")
        XCTAssertEqual(noLogo.initial, "C")

        // A bot's quick replies: its fallback text on one line; the bot by the name and picture it came with (CM-346).
        let fromBot = Fixture.conversation("conv_3", message: "10-example-level2-S-chips.json")
        let bot = try XCTUnwrap(presenter().row(fromBot, config: Fixture.exampleConfig))
        XCTAssertEqual(bot.preview,
                       "Probleminiz nə ilə bağlıdır? Parking zona / Velosiped dayandı / Texniki nasazlıq / Kilidləmə / Əşyamı itirdim")
        XCTAssertEqual(bot.detail, "Clomni · 2 dəq")
        XCTAssertEqual(bot.avatarUrl?.absoluteString, "https://app.clomni.ai/a/bot.png")

        // A system message: the brand speaks.
        let system = try XCTUnwrap(presenter(config: Fixture.minimalConfig)
            .row(Fixture.conversation("conv_4", message: "23-system-operator-joined.json"), config: Fixture.minimalConfig))
        XCTAssertEqual(system.detail, "Clomni, Inc. · 2 dəq")
        XCTAssertEqual(system.preview, "Leyla söhbətə qoşuldu")
    }

    /// A bot's last message shows the bot as the conversation does (CM-346, `BotIdentity`): the picture it came with,
    /// else the panel's bot picture, else the brand's logo, else the initial. An operator's keeps the operator's own
    /// picture, whatever the bot's.
    func testRecentRowAvatarOfTheBot() throws {
        func config(bot: String?, logo: String?) throws -> MessengerConfig {
            let picture = bot.map { #","avatar_url":"\#($0)""# } ?? ""
            let logoUrl = logo.map { #","logo_url":"\#($0)""# } ?? ""
            return try XCTUnwrap(ProtocolJSON.parseConfig(Data(
                #"{"brand":{"name":"Example"\#(logoUrl)},"bot":{"name":"Clomni"\#(picture)}}"#.utf8)))
        }
        func row(_ conversation: Conversation, _ config: MessengerConfig) throws -> ConversationRow {
            try XCTUnwrap(presenter(config: config).row(conversation, config: config))
        }
        let panelBot = "https://app.clomni.ai/v1/images/bot", logo = "https://app.clomni.ai/v1/images/logo"
        let fromBot = Fixture.conversation("conv_1", message: "01-text-bot.json")
        let faceless = Fixture.conversation("conv_1", message: "01-text-bot.json") {
            $0.replacingOccurrences(of: #""avatar_url": "https://app.clomni.ai/a/bot.png""#, with: #""avatar_url": null"#)
        }
        XCTAssertNil(faceless.lastMessage?.sender.avatarUrl)

        XCTAssertEqual(try row(fromBot, config(bot: panelBot, logo: logo)).avatarUrl?.absoluteString,
                       "https://app.clomni.ai/a/bot.png", "the picture the bot came with first, as in the conversation")
        XCTAssertEqual(try row(faceless, config(bot: panelBot, logo: logo)).avatarUrl?.absoluteString, panelBot,
                       "none: the panel's bot picture before the logo")
        XCTAssertEqual(try row(faceless, config(bot: nil, logo: logo)).avatarUrl?.absoluteString, logo,
                       "nor that: the brand's logo")
        let neither = try row(faceless, config(bot: nil, logo: nil))
        XCTAssertNil(neither.avatarUrl)
        XCTAssertEqual(neither.initial, "C", "nothing: the bot's initial")
        XCTAssertEqual(neither.detail, "Clomni · 2 dəq", "the bot's own name")

        let fromOperator = Fixture.conversation("conv_1", message: "02-text-operator-markdown.json")
        XCTAssertEqual(try row(fromOperator, config(bot: panelBot, logo: logo)).avatarUrl?.absoluteString,
                       "https://app.clomni.ai/a/leyla.png")
    }

    func testMarkdownIsRemovedFromPreviews() {
        func preview(_ text: String) -> String {
            let message = Message(id: "msg_1", conversationId: "conv_1", type: "text", sender: Sender(type: .bot),
                                  createdAt: now, seq: 1, lang: "az", content: .text(text), fallbackText: text)
            return HomePresenter.plainText(message)
        }
        XCTAssertEqual(preview("**Salam!** *Xoş* gəldiniz\n\n[şərtlər](https://example.com) 2*3"), "Salam! Xoş gəldiniz şərtlər 2*3")
        XCTAssertEqual(preview("👍🙏"), "👍🙏")
    }

    /// The news card: the first two (news_on_home absent) and "Hamısı", in the panel's order; none, no card; off in the
    /// panel, no card.
    func testNewsCard() throws {
        let news = try XCTUnwrap(ProtocolJSON.parseNews(Fixture.data("61-news.json")))
        var withNews = snapshot(Fixture.exampleConfig)
        withNews.news = news + news.map { item in
            ProtocolJSON.parseNews(Data(#"{"items":[{"id":"\#(item.id)_b","title":"\#(item.title)","published_at":"2026-10-01T00:00:00Z"}]}"#.utf8))![0]
        }
        let home = presenter().home(withNews)
        XCTAssertEqual(home.news?.items.map(\.id), ["news_12", "news_9"], "two unless the panel says")
        XCTAssertEqual(home.news?.seeAll, "Hamısı")
        XCTAssertEqual(home.news?.items.first?.accessibilityLabel,
                       "Yeni zonalar açıldı. Yasamal və Nərimanovda 40 yeni parklanma zonası var.")
        XCTAssertEqual(home.order, [.messages, .send, .news, .channels], "fixture 42's order, recent has no conversation")
        // Each item is a card of its own (SDK 1.0.8): in one card two items read as one. "Hamısı" under the last.
        XCTAssertEqual(home.blocks.map(\.id), ["card-messages", "card-send", "news-news_12", "news-news_9", "news-all", "card-channels"])
        XCTAssertEqual(home.blocks[4], .allNews("Hamısı"))
        var one = withNews
        one.news = [news[0]]
        XCTAssertEqual(presenter().home(one).blocks.map(\.id), ["card-messages", "card-send", "news-news_12", "card-channels"],
                       "a single item, nothing more to see")
        XCTAssertNil(presenter().home(snapshot(Fixture.exampleConfig)).news, "no news, no card")
        XCTAssertEqual(presenter().home(snapshot(Fixture.exampleConfig)).blocks.map(\.id), ["card-messages", "card-send", "card-channels"])
        XCTAssertFalse(presenter().home(snapshot(Fixture.exampleConfig)).order.contains(.news))
        var off = withNews
        off.config = Fixture.minimalConfig
        XCTAssertNil(presenter().home(off).news, "the panel did not list it")

        let article = NewsArticle(news[0], strings: ClomniStrings(language: "az"), time: TimeText(strings: ClomniStrings(language: "az"),
                                  timeZone: TimeZone(identifier: "UTC")!), now: Date(timeIntervalSince1970: 1_790_850_720))
        XCTAssertEqual(article.title, "Yeni zonalar açıldı")
        XCTAssertEqual(article.blocks.map(\.block), [
            .paragraph([TextRun("Bu həftədən "), TextRun("40 yeni zona", bold: true), TextRun(" işləyir.")]),
            .bullet([TextRun("Yasamal: 22 zona")]), .bullet([TextRun("Nərimanov: 18 zona")]),
            .paragraph([TextRun("Xəritəyə "), TextRun("buradan", link: URL(string: "https://example.com/zones")), TextRun(" baxın.")]),
        ])
        XCTAssertEqual(article.blocks.map(\.spaceAbove), [0, 20, 6, 20], "an empty line is a gap, a list's items close")
        XCTAssertEqual(article.button?.url.absoluteString, "myapp://map/zones")
        XCTAssertFalse(article.date.isEmpty)
    }

    func testMessagesCardDot() {
        var quiet = snapshot(Fixture.exampleConfig, [Fixture.conversation("conv_1", message: "02-text-operator-markdown.json")])
        XCTAssertFalse(presenter().home(quiet).messagesCard.unread)
        XCTAssertEqual(presenter().home(quiet).messagesCard.accessibilityLabel, "Mesajlar")
        quiet.unreadTotal = 1
        let card = presenter().home(quiet).messagesCard
        XCTAssertTrue(card.unread)
        XCTAssertEqual(card.title, "Mesajlar")
        XCTAssertEqual(card.accessibilityLabel, "Mesajlar, Oxunmamış mesaj var")
        let unreadInList = snapshot(Fixture.exampleConfig,
                                    [Fixture.conversation("conv_1", message: "02-text-operator-markdown.json", unread: 1)])
        XCTAssertTrue(presenter().home(unreadInList).messagesCard.unread, "before the first unread.changed")
    }

    func testLoadingFailureAndOffline() {
        var nothing = MessengerSnapshot()
        XCTAssertEqual(presenter(config: nil).home(nothing).phase, .loading)
        XCTAssertEqual(presenter(config: nil).messages(nothing).phase, .loading)
        // The open messenger while the SDK gets ready, and when that failed.
        XCTAssertEqual(presenter(config: nil).preparing(failed: false).phase, .loading)
        let notReached = presenter(config: nil).preparing(failed: true)
        XCTAssertEqual(notReached.phase, .failed)
        XCTAssertEqual(notReached.failure, HomeScreen.Failure(message: "Nəsə səhv getdi", retry: "Yenidən cəhd et"))
        // VoiceOver hears this over the skeleton blocks.
        XCTAssertEqual(presenter(config: nil).home(nothing).loadingLabel, "Yüklənir")
        XCTAssertEqual(presenter("en", config: nil).messages(nothing).loadingLabel, "Loading")
        nothing.configLoad = .failed
        nothing.conversationsLoad = .failed
        let failed = presenter(config: nil).home(nothing)
        XCTAssertEqual(failed.phase, .failed)
        XCTAssertEqual(failed.failure, HomeScreen.Failure(message: "Nəsə səhv getdi", retry: "Yenidən cəhd et"))
        XCTAssertEqual(presenter(config: nil).messages(nothing).phase, .failed)

        // A cached config is shown even when the refresh failed.
        var cached = snapshot()
        cached.configLoad = .failed
        cached.isOffline = true
        let home = presenter().home(cached)
        XCTAssertEqual(home.phase, .ready)
        XCTAssertNil(home.failure)
        XCTAssertEqual(home.offline, "İnternet yoxdur")
        XCTAssertEqual(presenter().messages(cached).offline, home.offline)
        XCTAssertEqual(home.connected, "Qoşuldu", "the capsule's word once it is back")
        XCTAssertEqual(presenter().messages(cached).connected, home.connected)
    }

    /// CM-077: the capsule says "İnternet yoxdur", then "Qoşuldu" for a second once it is back, then goes.
    func testTheOfflineCapsulesStates() {
        XCTAssertEqual(OfflineNotice.hidden.next(offline: false), .hidden)
        let offline = OfflineNotice.hidden.next(offline: true)
        XCTAssertEqual(offline, .offline)
        let back = offline.next(offline: false)
        XCTAssertEqual(back, .back)
        XCTAssertEqual(back.expired(), .hidden, "gone after its second")
        XCTAssertEqual(back.next(offline: true), .offline, "offline again before the second is up")
        XCTAssertEqual(back.next(offline: true).expired(), .offline, "the second does not close it then")
        XCTAssertEqual(OfflineNotice.backSeconds, 1)
    }

    func testMessagesTab() {
        let list = [Fixture.conversation("conv_2", message: "03-text-user.json"),
                    Fixture.conversation("conv_new", message: nil),
                    Fixture.conversation("conv_1", message: "02-text-operator-markdown.json")]
        let messages = presenter().messages(snapshot(Fixture.exampleConfig, list))
        XCTAssertEqual(messages.title, "Mesajlar")
        XCTAssertEqual(messages.phase, .ready)
        XCTAssertEqual(messages.rows.map(\.id), ["conv_2", "conv_1"])
        XCTAssertNil(messages.empty)
        XCTAssertEqual(messages.newConversation.title, "Bizə mesaj göndərin")

        let empty = presenter().messages(snapshot(Fixture.exampleConfig, []))
        XCTAssertEqual(empty.empty, "Hələ söhbət yoxdur")
        XCTAssertEqual(empty.phase, .ready)
        XCTAssertNil(empty.failure)

        var stale = snapshot(Fixture.exampleConfig, list)
        stale.conversationsLoad = .failed
        XCTAssertEqual(presenter().messages(stale).phase, .ready, "the cached list stays")
        XCTAssertEqual(presenter("ru", config: Fixture.minimalConfig).messages(snapshot(Fixture.minimalConfig, [])).empty,
                       "Пока нет переписки")
    }
}
