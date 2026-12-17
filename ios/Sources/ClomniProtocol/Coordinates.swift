import Foundation

/// How a place is written: in the map's address, for Apple Maps, and when the user copies it (SDK 1.0.8).
package enum Coordinates {
    /// Degrees with at most six digits after the point and no exponent: "40.37215", "-0.00001", "49".
    package static func text(_ degrees: Double) -> String {
        // No locale: the point is a point in every language.
        var text = String(format: "%.6f", degrees)
        while text.hasSuffix("0") { text.removeLast() }
        if text.hasSuffix(".") { text.removeLast() }
        return text == "-0" ? "0" : text
    }

    /// "40.37215, 49.8432".
    package static func pair(lat: Double, lng: Double) -> String {
        "\(text(lat)), \(text(lng))"
    }
}
