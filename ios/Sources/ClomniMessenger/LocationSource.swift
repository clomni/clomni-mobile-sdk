#if canImport(CoreLocation) && canImport(UIKit)
import CoreLocation
#if canImport(ClomniPresentation)
import ClomniPresentation
#endif

/// The phone's location service for "Məkanım" (SDK 1.0.8). Made on the tap and let go of when the sheet closes
/// (`LocationPicker`): before and after that the SDK has nothing to do with the user's location. Only while the app is
/// used, never in the background.
@MainActor
final class LocationSource: NSObject, PositionSource {
    var onAccessChanged: (() -> Void)?
    var onFix: ((PositionFix) -> Void)?
    private let manager: CLLocationManager

    override init() {
        manager = CLLocationManager()
        super.init()
        manager.desiredAccuracy = kCLLocationAccuracyBest
        manager.delegate = self
    }

    func access() async -> PositionAccess {
        // Off the main thread: iOS warns that the question can hold the screen up.
        guard await Task.detached(operation: { CLLocationManager.locationServicesEnabled() }).value else { return .off }
        switch manager.authorizationStatus {
        case .notDetermined: return .undecided
        case .authorizedWhenInUse, .authorizedAlways: return .granted
        default: return .denied
        }
    }

    var areaOnly: Bool { manager.accuracyAuthorization == .reducedAccuracy }

    func ask() { manager.requestWhenInUseAuthorization() }

    func start() { manager.startUpdatingLocation() }

    func stop() { manager.stopUpdatingLocation() }

    /// CoreLocation's answer as the picker takes it; nil when it says there is no position.
    nonisolated static func fix(_ location: CLLocation) -> PositionFix? {
        PositionFix(lat: location.coordinate.latitude, lng: location.coordinate.longitude,
                    accuracyM: location.horizontalAccuracy, takenAt: location.timestamp,
                    simulated: location.sourceInformation?.isSimulatedBySoftware)
    }
}

extension LocationSource: CLLocationManagerDelegate {
    nonisolated func locationManagerDidChangeAuthorization(_ manager: CLLocationManager) {
        Task { @MainActor [weak self] in self?.onAccessChanged?() }
    }

    nonisolated func locationManager(_ manager: CLLocationManager, didUpdateLocations locations: [CLLocation]) {
        let fixes = locations.compactMap(Self.fix)
        Task { @MainActor [weak self] in
            for fix in fixes { self?.onFix?(fix) }
        }
    }

    /// "Not yet" while the phone looks on, or refused, which the change above reports: the search's 15 s end it.
    nonisolated func locationManager(_ manager: CLLocationManager, didFailWithError error: Error) {}
}
#endif
