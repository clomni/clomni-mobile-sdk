import Foundation

/// The content of a message, by its `type`. The payload types are nested here rather than top level, because
/// `Button`, `Form` and `Image` would otherwise clash with SwiftUI's in every app that imports the SDK.
package enum MessageContent: Sendable, Equatable {
    case text(String)
    case quickReplies(QuickReplies)
    case image(Image)
    case file(File)
    /// A voice message, or another recording both platforms play (AAC in MP4, MP3, WAV).
    case audio(Audio)
    case form(Form)
    case system(System)
    case card([CardItem])
    case rating(Rating)
    /// A place: where the user was, sent from the app, or one an agent picked in the panel (SDK 1.0.8).
    case location(Location)
    /// The bot or the AI asks where the user is (SDK 1.0.8): a text like any other, with a button under it that opens the
    /// sheet which sends the location.
    case locationRequest(String)
    /// A message its user deleted in the app, or an operator in the panel (SDK 1.0.7): only who sent it and when are
    /// left. Nothing can be done with it.
    case deleted
    /// A type this SDK does not know, or a known type whose content is broken: shown through `fallbackText`.
    case unknown(type: String, raw: JSONValue)
}

extension MessageContent {
    /// Flow buttons. Titles arrive whole, however long; the UI wraps a long one to two lines.
    package struct QuickReplies: Sendable, Equatable {
        package let text: String?
        package let buttons: [Button]
        package let layout: QuickRepliesLayout
        /// true: the composer is hidden while this message waits for a button. false: while the flow waits on it the
        /// user may type too (the step's builder switch, SDK 1.0.4).
        package let inputDisabled: Bool
        /// A back button follows the others; it sends `ClientMessage.Content.back(replyTo:)`.
        package let allowBack: Bool
    }

    package struct Button: Sendable, Equatable, Identifiable {
        package let id: String
        package let title: String
        /// Shown before the title, e.g. a flag emoji.
        package let icon: String?
        /// Opaque: sent back as is in the button reply.
        package let payload: String
    }

    package enum QuickRepliesLayout: String, Sendable, Equatable {
        case vertical
        case chips
    }

    package struct Image: Sendable, Equatable {
        package let url: URL
        package let thumbUrl: URL?
        /// Known dimensions reserve the bubble's space before the image loads.
        package let width: Int?
        package let height: Int?
        package let caption: String?

        package init(url: URL, thumbUrl: URL? = nil, width: Int? = nil, height: Int? = nil, caption: String? = nil) {
            self.url = url
            self.thumbUrl = thumbUrl
            self.width = width
            self.height = height
            self.caption = caption
        }
    }

    package struct File: Sendable, Equatable {
        package let url: URL
        package let name: String
        /// Bytes.
        package let size: Int
        package let mime: String

        package init(url: URL, name: String, size: Int, mime: String) {
            self.url = url
            self.name = name
            self.size = size
            self.mime = mime
        }
    }

    /// Without `durationMs` the player reads the length from the file; without `waveform` plain bars stand in for it.
    package struct Audio: Sendable, Equatable {
        package let url: URL
        package let mime: String
        /// Bytes.
        package let size: Int
        package let durationMs: Int?
        /// Loudness over the recording, 0–100 each, as the app that recorded it measured it (64 from the SDKs).
        package let waveform: [Int]?
        package let caption: String?

        package init(url: URL, mime: String, size: Int, durationMs: Int? = nil, waveform: [Int]? = nil, caption: String? = nil) {
            self.url = url
            self.mime = mime
            self.size = size
            self.durationMs = durationMs
            self.waveform = waveform
            self.caption = caption
        }

        /// protocol/schema/message.json audio.waveform.
        static let maxWaveform = 128
    }

    package struct Form: Sendable, Equatable {
        package let text: String?
        package let formId: String
        package let fields: [FormField]
        package let submitTitle: String
        /// The values once sent; the form is then read-only.
        package let submitted: [String: JSONValue]?
    }

    package struct FormField: Sendable, Equatable {
        package let key: String
        package let type: FormFieldType
        package let label: String
        package let required: Bool
        package let maxLength: Int?
        /// ISO 3166 code for a phone field, e.g. "AZ".
        package let defaultCountry: String?
        package let placeholder: String?
        /// The choices of a select field (at least one); empty for the other types.
        package let options: [Option]

        package struct Option: Sendable, Equatable {
            package let value: String
            package let label: String
        }
    }

    /// An unknown field type reads as `.text`.
    package enum FormFieldType: String, Sendable, Equatable {
        case text, textarea, phone, email, number, select, date
    }

    /// Centred grey text without a bubble.
    package struct System: Sendable, Equatable {
        package let event: SystemEvent
        package let text: String
        /// Queue position, for `.waitingInQueue`.
        package let position: Int?
    }

    /// An unknown event is shown by its text alone.
    package enum SystemEvent: Sendable, Equatable {
        case operatorJoined
        case assignedToTeam
        case conversationClosed
        case conversationReopened
        case waitingInQueue
        case unknown(String)

        init(_ raw: String) {
            switch raw {
            case "operator_joined": self = .operatorJoined
            case "assigned_to_team": self = .assignedToTeam
            case "conversation_closed": self = .conversationClosed
            case "conversation_reopened": self = .conversationReopened
            case "waiting_in_queue": self = .waitingInQueue
            default: self = .unknown(raw)
            }
        }
    }

    package struct CardItem: Sendable, Equatable {
        package let imageUrl: URL?
        package let title: String
        package let subtitle: String?
        package let buttons: [CardButton]
    }

    /// Either sends `payload` back as a button reply or opens `url`.
    package struct CardButton: Sendable, Equatable, Identifiable {
        package let id: String
        package let title: String
        package let payload: String?
        package let url: URL?
    }

    package struct Rating: Sendable, Equatable {
        package let text: String
        package let scale: RatingScale
        package let comment: RatingComment
        package let submitted: [String: JSONValue]?
    }

    /// The map is the server's picture with the place exactly in its middle (`MapGeometry`); it has no pin on it.
    package struct Location: Sendable, Equatable {
        /// -90 to 90.
        package let lat: Double
        /// -180 to 180.
        package let lng: Double
        /// The radius the phone was sure of, in metres; nil for a place that was picked.
        package let accuracyM: Double?
        /// The name of the place an agent picked.
        package let label: String?
        /// Public: it loads without the session. nil when the server has no map of it.
        package let mapUrl: URL?

        package init(lat: Double, lng: Double, accuracyM: Double? = nil, label: String? = nil, mapUrl: URL? = nil) {
            self.lat = lat
            self.lng = lng
            self.accuracyM = accuracyM
            self.label = label
            self.mapUrl = mapUrl
        }
    }

    /// An unknown scale cannot be drawn, so it turns the whole message into `.unknown`.
    package enum RatingScale: String, Sendable, Equatable {
        case emoji5 = "emoji_5"
        case star5 = "star_5"
    }

    /// Whether the rating asks for a comment. An unknown value reads as `.optional`.
    package enum RatingComment: String, Sendable, Equatable {
        case hidden = "none"
        case optional
        case required
    }
}

// MARK: - Parsing

extension MessageContent {
    /// Reads `json` as the content of a message of `type`. Never fails: an unknown type or broken content gives
    /// `.unknown`, with a line to `ClomniLog`.
    package init(type: String, json: JSONValue) {
        self.init(type: type, json: json, messageId: nil)
    }

    init(type: String, json: JSONValue, messageId: String?) {
        let prefix = messageId.map { "\($0): " } ?? ""
        do {
            let f = try JSONFields(json, path: type)
            switch type {
            case "text": self = .text(try f.string("text"))
            case "quick_replies": self = .quickReplies(try QuickReplies(f))
            case "image": self = .image(try Image(f))
            case "file": self = .file(try File(f))
            case "audio": self = .audio(try Audio(f, prefix: prefix))
            case "form": self = .form(try Form(f))
            case "system": self = .system(try System(f))
            case "card": self = .card(try f.nonEmptyArray("cards") { try CardItem($0) })
            case "rating": self = .rating(try Rating(f))
            case "location": self = .location(try Location(f))
            case "location_request": self = .locationRequest(try f.string("text"))
            // Whatever else such a content carries (it should carry nothing) is not shown.
            case "deleted": self = .deleted
            default:
                ClomniLog.info("\(prefix)unknown type \"\(type)\", shown as fallback_text")
                self = .unknown(type: type, raw: json)
            }
        } catch {
            ClomniLog.warning("\(prefix)\(error); shown as fallback_text")
            self = .unknown(type: type, raw: json)
        }
    }
}

extension MessageContent.QuickReplies {
    init(_ f: JSONFields) throws {
        text = f.optionalString("text")
        // A message that locks the composer with no button to press would leave the user stuck.
        buttons = try f.nonEmptyArray("buttons") { try MessageContent.Button($0) }
        layout = f.optionalString("layout").flatMap(MessageContent.QuickRepliesLayout.init(rawValue:)) ?? .vertical
        inputDisabled = f.optionalBool("input_disabled") ?? false
        allowBack = f.optionalBool("allow_back") ?? false
    }
}

extension MessageContent.Button {
    init(_ f: JSONFields) throws {
        id = try f.string("id")
        title = try f.string("title")
        icon = f.optionalString("icon")
        payload = try f.string("payload")
    }
}

extension MessageContent.Image {
    init(_ f: JSONFields) throws {
        // A zero size would divide by zero when the UI reserves the aspect ratio.
        self.init(url: try f.url("url"), thumbUrl: f.optionalURL("thumb_url"),
                  width: f.optionalInt("width").flatMap { $0 > 0 ? $0 : nil },
                  height: f.optionalInt("height").flatMap { $0 > 0 ? $0 : nil }, caption: f.optionalString("caption"))
    }
}

extension MessageContent.File {
    init(_ f: JSONFields) throws {
        self.init(url: try f.url("url"), name: try f.string("name"), size: try f.int("size"), mime: try f.string("mime"))
    }
}

extension MessageContent.Audio {
    init(_ f: JSONFields, prefix: String) throws {
        var waveform: [Int]?
        if let raw = f["waveform"] {
            waveform = Self.levels(raw)
            if waveform == nil { ClomniLog.warning("\(prefix)audio.waveform: expected 1–128 levels of 0–100; drawn as plain bars") }
        }
        self.init(url: try f.url("url"), mime: try f.string("mime"), size: try f.int("size"),
                  durationMs: f.optionalInt("duration_ms").flatMap { $0 >= 0 ? $0 : nil }, waveform: waveform,
                  caption: f.optionalString("caption"))
    }

    /// 1–128 whole numbers of 0–100, or nil: a waveform that breaks the rule is dropped, not the message.
    static func levels(_ value: JSONValue) -> [Int]? {
        guard let items = value.arrayValue, (1...maxWaveform).contains(items.count) else { return nil }
        var levels: [Int] = []
        for item in items {
            guard case .number(let number) = item, number.rounded() == number, (0...100).contains(number) else { return nil }
            levels.append(Int(number))
        }
        return levels
    }
}

extension MessageContent.Location {
    init(_ f: JSONFields) throws {
        let lat = try f.double("lat"), lng = try f.double("lng")
        guard (-90...90).contains(lat), (-180...180).contains(lng) else { throw ParseError("\(f.path): no such place") }
        let label = f.optionalString("label")?.trimmingCharacters(in: .whitespacesAndNewlines)
        self.init(lat: lat, lng: lng, accuracyM: f.optionalDouble("accuracy_m").flatMap { $0 >= 0 ? $0 : nil },
                  label: label?.isEmpty == false ? label : nil, mapUrl: f.optionalURL("map_url"))
    }
}

extension MessageContent.Form {
    init(_ f: JSONFields) throws {
        text = f.optionalString("text")
        formId = try f.string("form_id")
        fields = try f.nonEmptyArray("fields") { try MessageContent.FormField($0) }
        submitTitle = try f.string("submit_title")
        submitted = f["submitted"]?.objectValue
    }
}

extension MessageContent.FormField {
    init(_ f: JSONFields) throws {
        key = try f.string("key")
        type = MessageContent.FormFieldType(rawValue: try f.string("type")) ?? .text
        label = try f.string("label")
        required = f.optionalBool("required") ?? false
        maxLength = f.optionalInt("max_length")
        defaultCountry = f.optionalString("default_country")
        placeholder = f.optionalString("placeholder")
        options = try type == .select ? f.nonEmptyArray("options") { try Option($0) } : []
    }
}

extension MessageContent.FormField.Option {
    init(_ f: JSONFields) throws {
        value = try f.string("value")
        label = try f.string("label")
    }
}

extension MessageContent.System {
    init(_ f: JSONFields) throws {
        event = MessageContent.SystemEvent(try f.string("event"))
        text = try f.string("text")
        position = f.optionalInt("position")
    }
}

extension MessageContent.CardItem {
    init(_ f: JSONFields) throws {
        imageUrl = f.optionalURL("image_url")
        title = try f.string("title")
        subtitle = f.optionalString("subtitle")
        buttons = try f.contains("buttons") ? f.array("buttons") { try MessageContent.CardButton($0) } : []
    }
}

extension MessageContent.CardButton {
    init(_ f: JSONFields) throws {
        id = try f.string("id")
        title = try f.string("title")
        payload = f.optionalString("payload")
        url = f.optionalURL("url")
        if payload == nil && url == nil { throw ParseError("\(f.path): expected a payload or a url") }
    }
}

extension MessageContent.Rating {
    init(_ f: JSONFields) throws {
        text = try f.string("text")
        let scale = try f.string("scale")
        guard let known = MessageContent.RatingScale(rawValue: scale) else {
            throw ParseError("\(f.path).scale: unknown scale \"\(scale)\"")
        }
        self.scale = known
        comment = f.optionalString("comment").map { MessageContent.RatingComment(rawValue: $0) ?? .optional } ?? .hidden
        submitted = f["submitted"]?.objectValue
    }
}
