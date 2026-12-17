#if canImport(SwiftUI) && canImport(UIKit)
import SwiftUI
import UIKit
#if canImport(ClomniCore)
import ClomniProtocol
import ClomniCore
#endif
#if canImport(ClomniPresentation)
import ClomniPresentation
#endif

/// Hands `LocationPicker` to SwiftUI: whether the sheet is up, what it shows, and the map as a picture.
@MainActor
final class LocationModel: ObservableObject {
    @Published private(set) var isOpen = false
    /// What the sheet shows. It keeps the last of it while the sheet slides away, until `forget`.
    @Published private(set) var state = LocationPicker.State.finding
    @Published private(set) var map: UIImage?
    private let picker: LocationPicker
    /// The picture's bytes `map` is made of.
    private var bytes: Data?

    /// For `.sheet`: swiped down, it is closed.
    var isPresented: Bool {
        get { isOpen }
        set { if !newValue { close() } }
    }

    init(controller: ChatController) {
        picker = LocationPicker(makeSource: { LocationSource() }, loadMap: { fix in await controller.mapPicture(fix) })
        picker.onChange = { [weak self] in self?.sync() }
    }

    /// "Məkanım" was tapped, or (`answering`) "Məkanımı göndər" under a message that asks for the location.
    func begin(answering: Bool = false) { picker.begin(answering: answering) }

    var answersQuestion: Bool { picker.answersQuestion }

    func again() { picker.again() }

    func returned() { picker.returned() }

    func close() { picker.close() }

    /// The position to send; the sheet closes. The map it was seen on stays for the message, if it is of that place.
    func confirm() -> PositionFix? {
        let center = picker.mapCenter
        guard let fix = picker.confirm() else { return nil }
        if let map, let center, MapGeometry.metres(from: center, to: fix) <= LocationPicker.mapMove {
            SeenMap.keep(map, lat: fix.lat, lng: fix.lng)
        }
        return fix
    }

    /// The sheet is gone: so is what it showed.
    func forget() {
        guard !picker.isOpen else { return }
        (state, map, bytes) = (.finding, nil, nil)
    }

    private func sync() {
        if picker.isOpen {
            if state != picker.state { state = picker.state }
            if bytes != picker.map {
                bytes = picker.map
                map = bytes.flatMap(ImageDecoding.image)
            }
        }
        if isOpen != picker.isOpen { isOpen = picker.isOpen }
    }
}

/// Sending where the user is, on the conversation's screen: the sheet, and what ends it or looks again.
struct LocationPicking: ViewModifier {
    @ObservedObject var place: LocationModel
    let strings: ClomniStrings
    let theme: ClomniTheme
    let send: (PositionFix) -> Void
    /// The sheet's content, as tall as it is.
    @State private var height: CGFloat = 390

    func body(content: Content) -> some View {
        content
            .sheet(isPresented: $place.isPresented, onDismiss: { place.forget() }) { sheet }
            // Back from Settings, the permission given there perhaps.
            .onReceive(NotificationCenter.default.publisher(for: UIApplication.didBecomeActiveNotification)) { _ in
                place.returned()
            }
            .onChange(of: place.state) { state in announce(state) }
            .onDisappear { place.close() }
    }

    /// As tall as its content; iOS 15 shows it at its full height.
    @ViewBuilder
    private var sheet: some View {
        let content = LocationSheet(state: place.state, map: place.map, strings: strings, theme: theme,
                                    again: { place.again() }, settings: { MicrophoneAccess.openSettings() },
                                    send: { if let fix = place.confirm() { send(fix) } })
            .background(GeometryReader { proxy in
                Color.clear
                    .onAppear { height = proxy.size.height }
                    .onChange(of: proxy.size.height) { height = $0 }
            })
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .top)
            .background(theme.colors.background.color.ignoresSafeArea())
            .dynamicTypeSize(...DynamicTypeSize.accessibility3)
        if #available(iOS 16.0, *) {
            content
                .presentationDetents([.height(height)])
                .presentationDragIndicator(.visible)
        } else {
            content
        }
    }

    /// What the search came to, for VoiceOver: the sheet changes without the user touching it.
    private func announce(_ state: LocationPicker.State) {
        guard place.isOpen else { return }
        switch state {
        case .found(_, searching: false), .failed:
            UIAccessibility.post(notification: .announcement, argument: LocationSheet.words(state, strings))
        default: break
        }
    }
}

/// The sheet that asks before the user's location goes (SDK 1.0.8): the title, the map box (230 high, radius 16) with
/// the search in it and then the map, how sure the phone is, and the brand's button. The button sends as soon as there
/// is a position, map or no map. Where there is nothing to send the words stand in the box and the button does what
/// helps: opens Settings, or looks again.
struct LocationSheet: View {
    static let mapHeight: CGFloat = 230
    let state: LocationPicker.State
    let map: UIImage?
    let strings: ClomniStrings
    let theme: ClomniTheme
    let again: () -> Void
    let settings: () -> Void
    let send: () -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: CGFloat(ClomniTheme.Space.m)) {
            Text(strings[.locationTitle])
                .clomniFont(18, .bold, relativeTo: .headline)
                .foregroundStyle(theme.colors.textPrimary.color)
                .accessibilityAddTraits(.isHeader)
            box
                .frame(maxWidth: .infinity)
                .frame(height: Self.mapHeight)
                .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
            note
            button
        }
        .fixedSize(horizontal: false, vertical: true)
        .padding(.horizontal, CGFloat(ClomniTheme.Size.barEdge))
        .padding(.top, CGFloat(ClomniTheme.Space.xxxl))
        .padding(.bottom, CGFloat(ClomniTheme.Space.m))
    }

    /// The map, or why there is none.
    @ViewBuilder
    private var box: some View {
        if case .found(let fix, _) = state {
            PlaceMap(lat: fix.lat, accuracyM: fix.accuracyM, picture: map, theme: theme)
        } else {
            ZStack {
                theme.colors.surface.color
                VStack(spacing: CGFloat(ClomniTheme.Space.m)) {
                    if state == .finding {
                        LoadingIndicator(loading: true, label: strings[.locationFinding], theme: theme)
                            .accessibilityHidden(true)
                    }
                    Text(Self.words(state, strings))
                        .clomniFont(ClomniTheme.FontSize.text)
                        .foregroundStyle((state == .finding ? theme.colors.textSecondary : theme.colors.textPrimary).color)
                        .multilineTextAlignment(.center)
                        .minimumScaleFactor(0.6)
                        .accessibilityIdentifier("clomni.location.words")
                }
                .padding(CGFloat(ClomniTheme.Space.xl))
            }
        }
    }

    /// Under the map: how sure the phone is; a rough position at the end of the search can be looked for again. Its line
    /// is kept while there is none, so the sheet does not grow when the position comes.
    private var note: some View {
        VStack(alignment: .leading, spacing: 0) {
            Text(isFound ? Self.words(state, strings) : " ")
                .clomniFont(ClomniTheme.FontSize.preview, relativeTo: .footnote)
                .foregroundStyle(theme.colors.textSecondary.color)
                .fixedSize(horizontal: false, vertical: true)
                .accessibilityHidden(!isFound)
                .accessibilityIdentifier("clomni.location.accuracy")
            if Self.isRough(state) {
                Button(action: again) {
                    Text(strings[.locationAgain])
                        .clomniFont(ClomniTheme.FontSize.text, .semibold)
                        .foregroundStyle(theme.colors.primary.color)
                        .frame(minHeight: CGFloat(ClomniTheme.Size.touchTarget))
                        .contentShape(Rectangle())
                }
                .buttonStyle(PlainButtonStyle())
                .accessibilityIdentifier("clomni.location.again")
            }
        }
    }

    private var button: some View {
        Button(action: act) {
            Text(title)
                .clomniFont(16, .semibold)
                .multilineTextAlignment(.center)
                .foregroundStyle(theme.colors.onPrimary.color)
                .padding(.horizontal, CGFloat(ClomniTheme.Space.xl))
                .frame(maxWidth: .infinity, minHeight: 50)
                .background(Capsule().fill(theme.colors.primary.color))
        }
        .buttonStyle(PressShapeStyle(shape: Capsule()))
        .disabled(state == .finding)
        .opacity(state == .finding ? 0.5 : 1)
        .accessibilityIdentifier("clomni.location.send")
    }

    private var isFound: Bool {
        if case .found = state { return true }
        return false
    }

    private var title: String {
        switch state {
        case .denied, .off: return strings[.voiceOpenSettings]
        case .failed: return strings[.locationAgain]
        default: return strings[.locationSend]
        }
    }

    private func act() {
        switch state {
        case .denied, .off: settings()
        case .failed: again()
        default: send()
        }
    }

    /// The search is over and the best there is is worse than 100 m.
    static func isRough(_ state: LocationPicker.State) -> Bool {
        if case .found(let fix, searching: false) = state { return fix.accuracyM > PositionSearch.roughAccuracy }
        return false
    }

    /// The sheet's one sentence for each state. A rough position while the phone still looks is not told as such yet.
    static func words(_ state: LocationPicker.State, _ strings: ClomniStrings) -> String {
        switch state {
        case .found(let fix, let searching):
            if fix.accuracyM <= PositionSearch.roughAccuracy { return strings.accuracy(fix.accuracyM) }
            return strings[searching ? .locationFinding : .locationRough]
        case .failed: return strings[.locationFailed]
        case .denied: return strings[.locationDenied]
        case .off: return strings[.locationOff]
        case .finding, .asking, .closed: return strings[.locationFinding]
        }
    }
}
#endif
