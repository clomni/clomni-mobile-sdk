import Foundation

/// What the phone allows the app to know about where it is.
package enum PositionAccess: Sendable, Equatable {
    /// The user has not been asked yet.
    case undecided
    case granted
    /// Refused, or not the user's to allow (a child's phone).
    case denied
    /// Location is switched off for the whole phone.
    case off
}

/// The phone's location service as the picker needs it: CoreLocation in the messenger, a double in tests.
@MainActor
package protocol PositionSource: AnyObject {
    /// The permission changed, or the phone says what it is for the first time: `access` has the answer.
    var onAccessChanged: (() -> Void)? { get set }
    var onFix: ((PositionFix) -> Void)? { get set }
    func access() async -> PositionAccess
    /// Allowed, but only the area the phone is in ("Precise Location" is off for the app).
    var areaOnly: Bool { get }
    /// The system's question, while the app is used; never in the background.
    func ask()
    func start()
    func stop()
}

/// "Məkanım" in the attachment sheet (SDK 1.0.8), from the tap to the position the user sends: the permission, the
/// search (`PositionSearch`), and the map to look at first. Nothing about the user's location exists before `begin` and
/// after `close`: the phone's service is made on the tap and let go of when the sheet closes.
@MainActor
package final class LocationPicker {
    package enum State: Sendable, Equatable {
        case closed
        /// The system's question is on the screen, or there is none to ask: the sheet comes after the answer.
        case asking
        case finding
        /// A position to send. `searching`: the phone may still find a better one.
        case found(PositionFix, searching: Bool)
        /// Not found in time.
        case failed
        case denied
        case off
    }

    package private(set) var state = State.closed
    /// The map around the found position (a PNG); nil until it is there, and when there is none. Sending never waits for it.
    package private(set) var map: Data?
    /// The place `map` was made for: while the search goes on a better position may have left it behind.
    package private(set) var mapCenter: PositionFix?
    /// Opened by "Məkanımı göndər" under a message that asks for the location, not by the attachment sheet; until the
    /// next `begin`.
    package private(set) var answersQuestion = false
    /// Called after `state` or `map` changed.
    package var onChange: (() -> Void)?

    /// The sheet is up.
    package var isOpen: Bool { state != .closed && state != .asking }

    /// The permission being read, the search's limit and the map on its way, for tests to await.
    package private(set) var checking: Task<Void, Never>?
    package private(set) var limit: Task<Void, Never>?
    package private(set) var mapping: Task<Void, Never>?

    /// The map is asked for again only when the place moved this far while the search goes on (metres)...
    package static let mapMove = 10.0
    /// ...and once no better position has come for this long.
    package static let mapPause: TimeInterval = 0.5

    private let makeSource: @MainActor () -> PositionSource
    private let loadMap: @Sendable (PositionFix) async -> Data?
    private let now: @Sendable () -> Date
    private let sleep: @Sendable (TimeInterval) async throws -> Void
    private var source: PositionSource?
    private var search: PositionSearch?
    private var asked = false
    /// What `map` is of, or the map on its way.
    private var mapPlace: PositionFix?

    package init(makeSource: @escaping @MainActor () -> PositionSource,
                 loadMap: @escaping @Sendable (PositionFix) async -> Data?,
                 now: @escaping @Sendable () -> Date = { Date() },
                 sleep: @escaping @Sendable (TimeInterval) async throws -> Void = { seconds in
                     try await Task.sleep(nanoseconds: UInt64(seconds * 1_000_000_000))
                 }) {
        self.makeSource = makeSource
        self.loadMap = loadMap
        self.now = now
        self.sleep = sleep
    }

    /// The tap on "Məkanım", or (`answering`) on "Məkanımı göndər" under a message.
    package func begin(answering: Bool = false) {
        guard state == .closed else { return }
        answersQuestion = answering
        let source = makeSource()
        self.source = source
        source.onAccessChanged = { [weak self] in self?.check() }
        source.onFix = { [weak self] in self?.take($0) }
        asked = false
        change(.asking)
        check()
    }

    /// "Yenidən yoxla".
    package func again() {
        switch state {
        case .failed, .found(_, searching: false): startSearch()
        default: break
        }
    }

    /// The user is back in the app, from Settings perhaps: what stood in the way may be gone.
    package func returned() {
        if state == .denied || state == .off { check() }
    }

    /// The position the user sends; the sheet closes with it. nil while there is none.
    package func confirm() -> PositionFix? {
        guard case .found(let fix, _) = state else { return nil }
        close()
        return fix
    }

    /// The sheet closed, however it did: the search stops and nothing of it is kept.
    package func close() {
        guard state != .closed else { return }
        stopSearch()
        checking?.cancel()
        mapping?.cancel()
        source?.onAccessChanged = nil
        source?.onFix = nil
        source = nil
        search = nil
        mapPlace = nil
        (map, mapCenter) = (nil, nil)
        change(.closed)
    }

    // MARK: - Permission

    private func check() {
        guard let source else { return }
        checking?.cancel()
        checking = Task { [weak self] in
            let access = await source.access()
            guard !Task.isCancelled else { return }
            self?.resolve(access)
        }
    }

    private func resolve(_ access: PositionAccess) {
        switch access {
        case .undecided:
            // Once: the phone also says "undecided" while its question is on the screen.
            guard !asked else { return }
            asked = true
            source?.ask()
        case .granted:
            if state == .asking || state == .denied || state == .off { startSearch() }
        case .denied, .off:
            // A position that is there stays: it was read while that was allowed.
            if case .found = state { return finish() }
            stopSearch()
            change(access == .off ? .off : .denied)
        }
    }

    // MARK: - Search

    private func startSearch() {
        mapping?.cancel()
        (map, mapCenter, mapPlace) = (nil, nil, nil)
        search = PositionSearch(startedAt: now(), areaOnly: source?.areaOnly ?? false)
        change(.finding)
        source?.start()
        limit?.cancel()
        let sleep = sleep
        limit = Task { [weak self] in
            do {
                try await sleep(PositionSearch.limit)
            } catch {
                return
            }
            guard !Task.isCancelled else { return }
            self?.finish()
        }
    }

    private func take(_ fix: PositionFix) {
        guard isSearching, var search, search.offer(fix, now: now()) else { return }
        self.search = search
        if search.isGoodEnough { return finish() }
        change(.found(fix, searching: true))
        askForMap(of: fix, after: Self.mapPause, moved: Self.mapMove)
    }

    private var isSearching: Bool {
        switch state {
        case .finding, .found(_, searching: true): return true
        default: return false
        }
    }

    /// Good enough, or the time is up: what there is, is it.
    private func finish() {
        stopSearch()
        guard let best = search?.best else { return change(.failed) }
        change(.found(best, searching: false))
        askForMap(of: best, after: 0, moved: 1)
    }

    private func stopSearch() {
        limit?.cancel()
        source?.stop()
    }

    // MARK: - Map

    /// The map there is stays until the new one is: the pin is in the middle of both.
    private func askForMap(of fix: PositionFix, after pause: TimeInterval, moved: Double) {
        if let mapPlace, MapGeometry.metres(from: mapPlace, to: fix) < moved { return }
        mapPlace = fix
        mapping?.cancel()
        let (sleep, loadMap) = (sleep, loadMap)
        mapping = Task { [weak self] in
            if pause > 0 { try? await sleep(pause) }
            guard !Task.isCancelled else { return }
            let picture = await loadMap(fix)
            guard !Task.isCancelled, let self else { return }
            (self.map, self.mapCenter) = (picture, fix)
            self.onChange?()
        }
    }

    private func change(_ state: State) {
        guard state != self.state else { return }
        self.state = state
        onChange?()
    }
}
