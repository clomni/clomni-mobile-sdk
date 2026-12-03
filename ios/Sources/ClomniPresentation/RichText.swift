import Foundation

/// A news item's text and an FAQ answer (contract 1.0.8 B): the light markdown of messages (`LimitedMarkdown`), one
/// line a block. `## text` is a heading, `- text` (or `* text`) a bullet, `1. text` (any number, a dot, a space) a
/// numbered item with its number as written, `![alt](https://…)` alone on its line a picture, anything else a
/// paragraph. An empty line is a gap. Unknown syntax is plain text. The same rules as the Android SDK.
package enum RichText {
    package enum Block: Sendable, Equatable {
        case paragraph([TextRun])
        /// Bold, 18; a heading for VoiceOver.
        case heading([TextRun])
        case bullet([TextRun])
        /// The number as written, with its dot: "1.", "12.".
        case numbered(String, [TextRun])
        /// The address as it is loaded (`pictureURL`); `alt` is what VoiceOver reads, empty when the panel gave none.
        case picture(URL, alt: String)

        var isHeading: Bool {
            if case .heading = self { return true }
            return false
        }

        var isListItem: Bool {
            switch self {
            case .bullet, .numbered: return true
            default: return false
            }
        }

        /// The text's runs; nil for a picture.
        var runs: [TextRun]? {
            switch self {
            case .paragraph(let runs), .heading(let runs), .bullet(let runs), .numbered(_, let runs): return runs
            case .picture: return nil
            }
        }
    }

    /// A block and the room above it, points.
    package struct Placed: Sendable, Equatable {
        package let block: Block
        package let spaceAbove: Double

        package init(_ block: Block, spaceAbove: Double) {
            self.block = block
            self.spaceAbove = spaceAbove
        }
    }

    /// Between two blocks, as between paragraphs before 1.0.8.
    package static let line: Double = 12
    /// Between two items of a list.
    package static let list: Double = 6
    /// After an empty line, and above a heading.
    package static let gap: Double = 20
    /// A picture is at most this many times as high as it is wide.
    package static let maxPictureRatio: Double = 1.5
    /// Until a picture is here: 16:9, as the news cover.
    package static let placeholderRatio: Double = 16.0 / 9.0
    /// The width our images endpoint is asked for.
    package static let pictureWidth = 1080

    package static func parse(_ markdown: String) -> [Placed] {
        var placed: [Placed] = []
        var gap = false
        for raw in markdown.components(separatedBy: "\n") {
            guard let block = block(raw.trimmingCharacters(in: .whitespacesAndNewlines)) else {
                gap = true
                continue
            }
            let space: Double
            if let previous = placed.last?.block {
                if gap || block.isHeading {
                    space = Self.gap
                } else if previous.isListItem && block.isListItem {
                    space = list
                } else {
                    space = line
                }
            } else {
                space = 0
            }
            placed.append(Placed(block, spaceAbove: space))
            gap = false
        }
        return placed
    }

    /// The text as the FAQ's search reads it: no pictures, no markers, a line each.
    package static func plainText(_ markdown: String) -> String {
        parse(markdown).compactMap { $0.block.runs?.map(\.text).joined() }.joined(separator: "\n")
    }

    /// The address a picture is loaded from: an https one only; ours (`…/images/img_…`, the panel's uploads) at
    /// `pictureWidth` wide, any other as it is. nil for anything else.
    package static func pictureURL(_ target: String) -> URL? {
        guard let url = URL(string: target), url.scheme?.lowercased() == "https", url.host?.isEmpty == false,
              var components = URLComponents(url: url, resolvingAgainstBaseURL: false) else { return nil }
        let segments = url.pathComponents.filter { $0 != "/" }
        guard segments.count >= 2, segments[segments.count - 2] == "images", segments[segments.count - 1].hasPrefix("img_") else {
            return url
        }
        var items = (components.queryItems ?? []).filter { $0.name != "w" }
        items.append(URLQueryItem(name: "w", value: String(pictureWidth)))
        components.queryItems = items
        return components.url ?? url
    }

    /// Width over height for a picture of `width` x `height`: its own, no higher than `maxPictureRatio`.
    package static func pictureRatio(width: Double?, height: Double?) -> Double {
        guard let width, let height, width.isFinite, height.isFinite, width > 0, height > 0 else { return placeholderRatio }
        return max(width / height, 1 / maxPictureRatio)
    }

    /// A line's block; nil for an empty line, or one that leaves nothing to show.
    private static func block(_ line: String) -> Block? {
        guard !line.isEmpty else { return nil }
        if let picture = picture(line) {
            guard let url = pictureURL(picture.target) else { return nil }
            return .picture(url, alt: picture.alt.trimmingCharacters(in: .whitespaces))
        }
        let block: Block
        if line.hasPrefix("## ") {
            block = .heading(LimitedMarkdown.parse(String(line.dropFirst(3)).trimmingCharacters(in: .whitespaces)))
        } else if line.hasPrefix("- ") || line.hasPrefix("* ") {
            block = .bullet(LimitedMarkdown.parse(String(line.dropFirst(2)).trimmingCharacters(in: .whitespaces)))
        } else if let (number, rest) = numbered(line) {
            block = .numbered(number, LimitedMarkdown.parse(rest.trimmingCharacters(in: .whitespaces)))
        } else {
            block = .paragraph(LimitedMarkdown.parse(line))
        }
        guard let runs = block.runs, runs.contains(where: { !$0.text.trimmingCharacters(in: .whitespaces).isEmpty }) else {
            return nil
        }
        return block
    }

    /// `![alt](target)` and nothing else on the line: no `]` or line break in alt, no space in target.
    private static func picture(_ line: String) -> (alt: String, target: String)? {
        guard line.hasPrefix("!["), line.hasSuffix(")"), let close = line.range(of: "](") else { return nil }
        let alt = String(line[line.index(line.startIndex, offsetBy: 2)..<close.lowerBound])
        let target = String(line[close.upperBound..<line.index(before: line.endIndex)])
        guard !alt.contains("]"), !target.isEmpty, !target.contains(where: { $0.isWhitespace }) else { return nil }
        return (alt, target)
    }

    /// "12. text": the digits with their dot, and the rest.
    private static func numbered(_ line: String) -> (String, String)? {
        let digits = line.prefix(while: { $0.isASCII && $0.isNumber })
        guard !digits.isEmpty else { return nil }
        let after = line.dropFirst(digits.count)
        guard after.hasPrefix(". ") else { return nil }
        return ("\(digits).", String(after.dropFirst(2)))
    }
}
