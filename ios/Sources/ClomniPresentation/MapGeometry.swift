import Foundation
#if canImport(ClomniProtocol)
import ClomniProtocol
#endif

/// The server's map picture (SDK 1.0.8): 720×432 pixels, the place exactly in its middle, web Mercator at zoom 17 drawn
/// at 2x, so a point is two pixels. The server draws no pin: the pin, the accuracy circle and "© OpenStreetMap" are
/// the SDK's. The picture is drawn to fill its box, the place in the box's middle.
package enum MapGeometry {
    /// The picture at its own size, in points.
    package static let width = 360.0
    package static let height = 216.0
    /// A smaller circle hides under the pin: it is not drawn.
    package static let smallestCircle = 12.0
    /// A larger one covers any box it is drawn in.
    package static let largestCircle = 2_000.0

    /// How many metres of the ground one point of the picture is, at its own size. A point of the picture is a pixel of
    /// zoom 17: the server draws it at twice the size, and a point is two pixels of that.
    package static func metresPerPoint(latitude: Double) -> Double {
        156_543.03392 * cos(latitude * .pi / 180) / 131_072
    }

    /// How far apart two places are, near enough for telling whether a map has to be asked for again.
    package static func metres(from a: PositionFix, to b: PositionFix) -> Double {
        let degree = 111_320.0
        let north = (a.lat - b.lat) * degree
        let east = (a.lng - b.lng) * degree * cos(a.lat * .pi / 180)
        return (north * north + east * east).squareRoot()
    }

    /// How much the picture grows (or shrinks) to fill a box, cut at the edges rather than squeezed.
    package static func scale(width boxWidth: Double, height boxHeight: Double) -> Double {
        max(boxWidth / width, boxHeight / height)
    }

    /// The accuracy circle's radius in points, in a box of this size; nil when there is none to draw.
    package static func circleRadius(accuracyM: Double?, latitude: Double, width: Double, height: Double) -> Double? {
        let metres = metresPerPoint(latitude: latitude)
        guard let accuracyM, accuracyM > 0, metres > 0 else { return nil }
        let radius = accuracyM / metres * scale(width: width, height: height)
        guard radius >= smallestCircle else { return nil }
        return min(radius, largestCircle)
    }
}

/// Where the phone's own maps show a place.
package enum MapLink {
    /// Apple Maps with a pin on the place: its name when it has one, else the word for a location.
    package static func appleMaps(lat: Double, lng: Double, label: String) -> URL? {
        var components = URLComponents()
        components.scheme = "https"
        components.host = "maps.apple.com"
        components.path = "/"
        components.queryItems = [
            URLQueryItem(name: "ll", value: "\(Coordinates.text(lat)),\(Coordinates.text(lng))"),
            URLQueryItem(name: "q", value: label),
        ]
        // Both read "+" as a space in a query.
        components.percentEncodedQuery = components.percentEncodedQuery?.replacingOccurrences(of: "+", with: "%2B")
        return components.url
    }
}
