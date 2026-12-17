import Foundation

/// Where "Powered by Clomni" under Home leads (SDK 1.0.8): clomni.ai, saying that the visitor comes from a mobile app's
/// messenger and which app it is. Nothing about the user.
package enum PoweredByLink {
    /// `bundleId`: the app's own; without one the link does not name the app.
    package static func url(bundleId: String?) -> URL {
        var components = URLComponents()
        components.scheme = "https"
        components.host = "clomni.ai"
        components.path = "/"
        var items = [URLQueryItem(name: "utm_source", value: "mobile_sdk"), URLQueryItem(name: "utm_medium", value: "powered_by")]
        if let bundleId, !bundleId.isEmpty { items.append(URLQueryItem(name: "utm_campaign", value: bundleId)) }
        items.append(URLQueryItem(name: "utm_content", value: "ios"))
        components.queryItems = items
        return components.url ?? home
    }

    /// The page itself: what is left should the address above ever not read.
    private static let home = URL(string: "https://clomni.ai/")!
}
