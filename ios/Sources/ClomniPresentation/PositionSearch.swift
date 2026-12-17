import Foundation

/// One answer of the phone's about where it is (SDK 1.0.8).
package struct PositionFix: Sendable, Equatable {
    package let lat: Double
    package let lng: Double
    /// The radius the phone is in, in metres.
    package let accuracyM: Double
    package let takenAt: Date
    /// A program made it up, not the phone's sensors (iOS 15 says so); nil when the phone does not say.
    package let simulated: Bool?

    /// nil for an answer that is none: CoreLocation says "no position" with a negative accuracy.
    package init?(lat: Double, lng: Double, accuracyM: Double, takenAt: Date, simulated: Bool? = nil) {
        guard (-90...90).contains(lat), (-180...180).contains(lng), accuracyM.isFinite, accuracyM >= 0 else { return nil }
        self.lat = lat
        self.lng = lng
        self.accuracyM = accuracyM
        self.takenAt = takenAt
        self.simulated = simulated
    }
}

/// Which of the phone's answers is the user's location: the most accurate of the ones the search brought, 15 s at most.
/// The phone's first answer is often an old one: from before the tap it counts only when it is under 30 s old and within
/// 50 m, so a person who has just come out of the metro is not sent as still in it.
///
/// With "Precise Location" off for the app iOS only ever says the area, a few kilometres wide, and works it out about
/// four times an hour: its answer is the only one there is, so it is taken as it comes and nothing better is waited for.
package struct PositionSearch: Sendable, Equatable {
    /// The search ends then, with what it has.
    package static let limit: TimeInterval = 15
    package static let oldestKnown: TimeInterval = 30
    package static let knownAccuracy = 50.0
    /// Good enough: waiting longer would not help the person looking for the user.
    package static let goodAccuracy = 20.0
    /// A worse one is said to be approximate.
    package static let roughAccuracy = 100.0
    /// How old the area may be when the app is only told the area.
    package static let oldestArea: TimeInterval = 20 * 60

    private let startedAt: Date
    /// The app is only told the area ("Precise Location" is off for it).
    private let areaOnly: Bool
    package private(set) var best: PositionFix?

    package init(startedAt: Date, areaOnly: Bool = false) {
        self.startedAt = startedAt
        self.areaOnly = areaOnly
    }

    /// Takes an answer in; true when it is the new best.
    package mutating func offer(_ fix: PositionFix, now: Date) -> Bool {
        if isKnown(fix) {
            let age = now.timeIntervalSince(fix.takenAt)
            let counts = areaOnly ? age < Self.oldestArea : age < Self.oldestKnown && fix.accuracyM <= Self.knownAccuracy
            guard counts else { return false }
        }
        if let best {
            // A new answer that is good enough stands in for an old one however sure that was: the user may have walked on.
            let takesOver = isKnown(best) && !isKnown(fix) && fix.accuracyM <= Self.goodAccuracy
            // Equally sure of both: where the user is now, not where they were.
            let better = fix.accuracyM < best.accuracyM || (fix.accuracyM == best.accuracyM && fix.takenAt > best.takenAt)
            guard takesOver || better else { return false }
        }
        best = fix
        return true
    }

    /// Nothing better is worth waiting for. An old position is never the end of it: the phone may have a new one.
    package var isGoodEnough: Bool {
        guard let best else { return false }
        return areaOnly || (best.accuracyM <= Self.goodAccuracy && !isKnown(best))
    }

    /// From before the search.
    private func isKnown(_ fix: PositionFix) -> Bool { fix.takenAt < startedAt }
}
