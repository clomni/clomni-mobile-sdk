import Foundation
#if canImport(ClomniProtocol)
import ClomniProtocol
#endif

/// Whether the attachment sheet offers "Məkanım" (SDK 1.0.8): the panel turned it on (config composer.location), and
/// the app says why it asks where the user is (NSLocationWhenInUseUsageDescription). Without that text iOS never asks
/// and never answers, so the row is not there and the log says what the app is missing, once. With the switch off there
/// is nothing to say: most apps never use it.
package enum LocationOption {
    private static let told = Locked(false)

    package static func offered(turnedOn: Bool, usageDescription: Any?) -> Bool {
        guard turnedOn else { return false }
        if let text = usageDescription as? String, !text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            return true
        }
        let first = told.write { told -> Bool in
            defer { told = true }
            return !told
        }
        if first {
            ClomniLog.warning("sending a location is not offered: the app's Info.plist has no "
                              + "NSLocationWhenInUseUsageDescription")
        }
        return false
    }
}
