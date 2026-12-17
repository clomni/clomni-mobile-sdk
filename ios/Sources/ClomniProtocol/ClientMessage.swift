import Foundation

/// A client → server message: the body of POST /v1/conversations/{id}/messages (protocol/schema/client-message.json).
package struct ClientMessage: Sendable, Equatable {
    /// UUID v4. A retry sends the same one, and the server never handles one client id twice.
    package let clientId: String
    package let content: Content
    /// A text, an attachment or a location answering a message (swipe or long press): its server id.
    package let replyTo: String?
    /// An attachment that is a voice message: its length and waveform, as recorded.
    package let voice: Voice?

    package init(clientId: String = ClientMessage.newClientId(), content: Content, replyTo: String? = nil, voice: Voice? = nil) {
        self.clientId = clientId
        self.content = content
        self.replyTo = replyTo
        self.voice = voice
    }

    /// What goes with a voice message's attachment (protocol client-message.json attachment.duration_ms, .waveform).
    package struct Voice: Sendable, Equatable {
        package let durationMs: Int?
        /// 0–100 each (the SDKs send 64).
        package let waveform: [Int]?

        package init(durationMs: Int?, waveform: [Int]?) {
            self.durationMs = durationMs
            self.waveform = waveform
        }
    }

    /// Where the phone was when the user sent it (protocol client-message.json location): what the phone knew of its
    /// accuracy and when, and whether the position came from a program rather than from the phone's own sensors.
    package struct Position: Sendable, Equatable {
        /// -90 to 90, kept to six digits after the point (about 10 cm).
        package let lat: Double
        /// -180 to 180, kept as `lat`.
        package let lng: Double
        /// The radius the user is in, in metres, to a tenth.
        package let accuracyM: Double?
        /// Whole seconds, as it goes out.
        package let capturedAt: Date?
        package let simulated: Bool?

        /// nil outside the ranges: there is no such place, and the server would refuse it.
        package init?(lat: Double, lng: Double, accuracyM: Double? = nil, capturedAt: Date? = nil, simulated: Bool? = nil) {
            guard (-90...90).contains(lat), (-180...180).contains(lng) else { return nil }
            self.lat = Self.rounded(lat)
            self.lng = Self.rounded(lng)
            self.accuracyM = accuracyM.flatMap { $0.isFinite && $0 >= 0 ? ($0 * 10).rounded() / 10 : nil }
            self.capturedAt = capturedAt.map { Date(timeIntervalSince1970: $0.timeIntervalSince1970.rounded(.down)) }
            self.simulated = simulated
        }

        private static func rounded(_ degrees: Double) -> Double { (degrees * 1_000_000).rounded() / 1_000_000 }
    }

    package enum Content: Sendable, Equatable {
        /// Up to 4000 characters; the composer never sends an empty one.
        case text(String)
        /// A flow button. `payload` goes back exactly as the server sent it.
        case buttonReply(replyTo: String, buttonId: String, payload: String)
        case formSubmit(replyTo: String, formId: String, values: [String: JSONValue])
        /// `uploadId` comes from POST /v1/uploads.
        case attachment(uploadId: String, caption: String?)
        case ratingSubmit(replyTo: String, score: Int, comment: String?)
        /// Where the user is, sent by their own tap (SDK 1.0.8).
        case location(Position)

        /// The back button under quick replies with `allowBack`.
        package static func back(replyTo: String) -> Content {
            .buttonReply(replyTo: replyTo, buttonId: "back", payload: "nav:back")
        }
    }

    /// The wire `type`.
    package var type: String {
        switch content {
        case .text: return "text"
        case .buttonReply: return "button_reply"
        case .formSubmit: return "form_submit"
        case .attachment: return "attachment"
        case .ratingSubmit: return "rating_submit"
        case .location: return "location"
        }
    }

    /// The types that can answer a message: the rest name what they answer in their own content.
    private static func quotes(_ type: String) -> Bool {
        type == "text" || type == "attachment" || type == "location"
    }

    package static func newClientId() -> String {
        UUID().uuidString.lowercased()
    }
}

extension ClientMessage {
    var json: JSONValue {
        var content: [String: JSONValue]
        switch self.content {
        case .text(let text):
            content = ["text": .string(text)]
        case let .buttonReply(replyTo, buttonId, payload):
            content = ["reply_to": .string(replyTo), "button_id": .string(buttonId), "payload": .string(payload)]
        case let .formSubmit(replyTo, formId, values):
            content = ["reply_to": .string(replyTo), "form_id": .string(formId), "values": .object(values)]
        case let .attachment(uploadId, caption):
            content = ["upload_id": .string(uploadId), "caption": caption.map(JSONValue.string) ?? .null]
        case let .ratingSubmit(replyTo, score, comment):
            content = ["reply_to": .string(replyTo), "score": .number(Double(score)),
                       "comment": comment.map(JSONValue.string) ?? .null]
        case let .location(position):
            content = ["lat": .number(position.lat), "lng": .number(position.lng)]
            content["accuracy_m"] = position.accuracyM.map(JSONValue.number)
            content["captured_at"] = position.capturedAt.map { .string(ISOTime.formatSeconds($0)) }
            content["simulated"] = position.simulated.map(JSONValue.bool)
        }
        if let replyTo, Self.quotes(type) { content["reply_to"] = .string(replyTo) }
        if let voice, type == "attachment" {
            content["duration_ms"] = voice.durationMs.map(JSONValue.int)
            content["waveform"] = voice.waveform.map { .array($0.map(JSONValue.int)) }
        }
        return ["client_id": .string(clientId), "type": .string(type), "content": .object(content)]
    }

    /// Reads a message back, e.g. one the outbox kept on disk.
    init(_ f: JSONFields) throws {
        let type = try f.string("type")
        let c = try f.object("content")
        switch type {
        case "text":
            content = .text(try c.string("text"))
        case "button_reply":
            content = .buttonReply(replyTo: try c.string("reply_to"), buttonId: try c.string("button_id"),
                                   payload: try c.string("payload"))
        case "form_submit":
            content = .formSubmit(replyTo: try c.string("reply_to"), formId: try c.string("form_id"),
                                  values: try c.object("values").fields)
        case "attachment":
            content = .attachment(uploadId: try c.string("upload_id"), caption: c.optionalString("caption"))
        case "rating_submit":
            content = .ratingSubmit(replyTo: try c.string("reply_to"), score: try c.int("score"),
                                    comment: c.optionalString("comment"))
        case "location":
            guard let position = Position(lat: try c.double("lat"), lng: try c.double("lng"),
                                          accuracyM: c.optionalDouble("accuracy_m"),
                                          capturedAt: c.optionalString("captured_at").flatMap(ISOTime.parse),
                                          simulated: c.optionalBool("simulated")) else {
                throw ParseError("\(c.path): no such place")
            }
            content = .location(position)
        default:
            throw ParseError("\(f.path).type: unknown client message type \"\(type)\"")
        }
        clientId = try f.string("client_id")
        replyTo = Self.quotes(type) ? c.optionalString("reply_to") : nil
        let duration = c.optionalInt("duration_ms")
        let waveform = c["waveform"].flatMap(MessageContent.Audio.levels)
        voice = type == "attachment" && (duration != nil || waveform != nil) ? Voice(durationMs: duration, waveform: waveform) : nil
    }
}
