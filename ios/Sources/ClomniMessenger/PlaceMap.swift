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

/// A place on the server's map (SDK 1.0.8), in the sheet that asks before sending it and in the conversation: the
/// picture cut to the box with the place in its middle, the accuracy circle, the pin with its tip on the place, and the
/// map's maker in the corner. Without a picture, the pin on a plain ground. The words next to it say the same to VoiceOver.
struct PlaceMap: View {
    let lat: Double
    let accuracyM: Double?
    let picture: UIImage?
    let theme: ClomniTheme

    var body: some View {
        GeometryReader { proxy in
            let box = proxy.size
            let grows = CGFloat(MapGeometry.scale(width: Double(box.width), height: Double(box.height)))
            ZStack {
                theme.colors.primarySoft.color
                if let picture {
                    Image(uiImage: picture)
                        .resizable()
                        .frame(width: CGFloat(MapGeometry.width) * grows, height: CGFloat(MapGeometry.height) * grows)
                    // The map is a light one: a veil in dark mode.
                    if theme.isDark { Color.black.opacity(0.2) }
                }
                if let radius = MapGeometry.circleRadius(accuracyM: accuracyM, latitude: lat, width: Double(box.width),
                                                         height: Double(box.height)) {
                    Circle()
                        .fill(theme.colors.primary.color.opacity(0.18))
                        .overlay(Circle().stroke(theme.colors.primary.color.opacity(0.55), lineWidth: 1.5))
                        .frame(width: CGFloat(radius) * 2, height: CGFloat(radius) * 2)
                }
                MapPin(theme: theme)
                    .offset(y: -MapPin.size.height / 2)
            }
            .frame(width: box.width, height: box.height)
            .clipped()
            .overlay(alignment: .bottomTrailing) {
                if picture != nil { credit }
            }
        }
        .accessibilityHidden(true)
    }

    /// OpenStreetMap asks for it wherever its map is shown: always there, at its own size.
    private var credit: some View {
        Text(verbatim: "© OpenStreetMap")
            .font(.system(size: 9))
            .foregroundStyle(Color.black.opacity(0.75))
            .lineLimit(1)
            .fixedSize()
            .padding(.horizontal, 5)
            .padding(.vertical, 2)
            .background(RoundedRectangle(cornerRadius: 5, style: .continuous).fill(Color.white.opacity(0.8)))
            .padding(6)
    }
}

/// A quoted location's map: the same picture at half its size, so the streets around still show in a box this small, and
/// a small pin. Too small for words: whose map it is stands on the message it leads to.
struct PlaceThumb: View {
    /// The pin stands in the middle of the box: its tip, and the place, this far under it.
    private static let tip = MapPin.size.height / 4
    let place: Bubble.LocationBody
    let theme: ClomniTheme
    @Environment(\.clomniLoadsRemoteImages) private var loadsImages
    @StateObject private var loader = ImageLoader()

    var body: some View {
        GeometryReader { proxy in
            let box = proxy.size
            let scale = max(0.5, (box.height + 2 * Self.tip) / CGFloat(MapGeometry.height))
            ZStack {
                theme.colors.primarySoft.color
                if let picture = loader.image ?? place.heldMap {
                    Image(uiImage: picture)
                        .resizable()
                        .frame(width: CGFloat(MapGeometry.width) * scale, height: CGFloat(MapGeometry.height) * scale)
                        .offset(y: Self.tip)
                    if theme.isDark { Color.black.opacity(0.2) }
                }
                MapPin(theme: theme).scaleEffect(0.5)
            }
            .frame(width: box.width, height: box.height)
            .clipped()
        }
        .accessibilityHidden(true)
        .task(id: place.mapUrl) {
            guard loadsImages, let url = place.mapUrl else { return }
            await loader.load(url)
        }
    }
}

private extension Bubble.LocationBody {
    /// The server's picture when it is already here, else the one the sheet showed.
    var heldMap: UIImage? {
        mapUrl.flatMap { ImageCache.shared.kept($0) } ?? SeenMap.picture(lat: lat, lng: lng)
    }
}

/// The pin: the brand's colour, a white edge and a white dot; the middle of its bottom edge is the tip.
struct MapPin: View {
    static let size = CGSize(width: 28, height: 36)
    private static let dot: CGFloat = 9
    let theme: ClomniTheme

    var body: some View {
        MapPinShape()
            .fill(theme.colors.primary.color)
            .overlay(MapPinShape().stroke(Color.white, style: StrokeStyle(lineWidth: 2, lineJoin: .round)))
            .overlay(alignment: .top) {
                Circle()
                    .fill(Color.white)
                    .frame(width: Self.dot, height: Self.dot)
                    .padding(.top, (Self.size.width - Self.dot) / 2)
            }
            .frame(width: Self.size.width, height: Self.size.height)
            .shadow(color: Color.black.opacity(0.25), radius: 3, y: 1)
    }
}

/// A circle as wide as the box, and two straight sides from it down to the tip.
struct MapPinShape: Shape {
    func path(in rect: CGRect) -> Path {
        let radius = rect.width / 2
        let center = CGPoint(x: rect.midX, y: rect.minY + radius)
        let reach = max(rect.maxY - center.y, radius)
        // The sides leave the circle where they touch it, this far around it from straight down.
        let side = Double(acos(radius / reach))
        var path = Path()
        path.move(to: CGPoint(x: rect.midX, y: rect.maxY))
        path.addArc(center: center, radius: radius, startAngle: .radians(.pi / 2 + side),
                    endAngle: .radians(.pi * 5 / 2 - side), clockwise: false)
        path.closeSubpath()
        return path
    }
}

/// The map the user looked at before sending, kept in memory under its place: the message shows it at once, while it is
/// on its way and until the server's own picture of it is here.
enum SeenMap {
    static func keep(_ picture: UIImage, lat: Double, lng: Double) {
        guard let key = key(lat, lng) else { return }
        ImageCache.shared.keep(picture, for: key)
    }

    static func picture(lat: Double, lng: Double) -> UIImage? {
        key(lat, lng).flatMap { ImageCache.shared.kept($0) }
    }

    private static func key(_ lat: Double, _ lng: Double) -> URL? {
        URL(string: "clomni-map:\(Coordinates.text(lat)),\(Coordinates.text(lng))")
    }
}

/// A place in the conversation (SDK 1.0.8): the map, and under it "Məkanım" (an agent's: the place's name) with the time.
struct LocationBubble: View {
    static let width: CGFloat = 236
    static let mapHeight: CGFloat = 138
    let place: Bubble.LocationBody
    let theme: ClomniTheme
    let ink: Color
    let stamp: BubbleStamp
    @Environment(\.clomniLoadsRemoteImages) private var loadsImages
    @StateObject private var loader = ImageLoader()

    var body: some View {
        VStack(spacing: 0) {
            PlaceMap(lat: place.lat, accuracyM: place.accuracyM, picture: picture, theme: theme)
                .frame(width: Self.width, height: Self.mapHeight)
            HStack(alignment: .firstTextBaseline, spacing: CGFloat(ClomniTheme.Space.s)) {
                Text(place.title)
                    .clomniFont(ClomniTheme.FontSize.text, .medium)
                    .foregroundStyle(ink)
                    .lineLimit(2)
                    .multilineTextAlignment(.leading)
                    .frame(maxWidth: .infinity, alignment: .leading)
                StampView(stamp: stamp, color: stamp.color(theme))
            }
            .padding(.vertical, CGFloat(ClomniTheme.Space.s))
            .padding(.horizontal, CGFloat(ClomniTheme.Space.l))
        }
        .frame(width: Self.width)
        .task(id: place.mapUrl) {
            guard loadsImages, let url = place.mapUrl else { return }
            await loader.load(url)
        }
    }

    private var picture: UIImage? { loader.image ?? place.heldMap }
}
#endif
