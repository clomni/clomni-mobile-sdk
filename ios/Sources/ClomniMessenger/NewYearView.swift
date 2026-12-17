#if canImport(SwiftUI) && canImport(UIKit)
import SwiftUI
#if canImport(ClomniPresentation)
import ClomniPresentation
#endif

/// Home's New Year look (config season "new_year", SDK 1.0.8): snow over the header and a garland along its top edge,
/// under the status bar; `NewYear` says where everything is. It lies behind the words, takes no taps, and VoiceOver
/// skips it. It moves only while Home is on the screen; with Reduce Motion (and in snapshots) it is the same picture
/// standing still.
struct NewYearView: View {
    /// The status bar or the notch: the garland hangs under it.
    let top: CGFloat
    /// Dark words on a light header: white snow needs an edge to be seen there.
    let onLight: Bool
    @State private var onScreen = false
    /// When it came on the screen: the movement starts from the standing picture.
    @State private var start = Date()
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @Environment(\.clomniLoadsRemoteImages) private var live

    private var moves: Bool { onScreen && live && !reduceMotion }

    var body: some View {
        GeometryReader { proxy in
            let bulbs = NewYear.bulbs(width: Double(proxy.size.width))
            let flakes = NewYear.flakes(width: Double(proxy.size.width))
            TimelineView(.animation(minimumInterval: 1.0 / 30, paused: !moves)) { timeline in
                let seconds = moves ? max(0, timeline.date.timeIntervalSince(start)) : 0
                Canvas { context, size in
                    let header = CGRect(x: 0, y: top, width: size.width, height: max(0, size.height - top))
                    NewYearDrawing.snow(flakes, at: seconds, in: header, onLight: onLight, context)
                    NewYearDrawing.garland(bulbs, at: seconds, in: header, context)
                }
            }
        }
        .onAppear {
            start = Date()
            onScreen = true
        }
        .onDisappear { onScreen = false }
        .allowsHitTesting(false)
        .accessibilityHidden(true)
    }
}

/// How the flakes, the wire and the bulbs are drawn.
enum NewYearDrawing {
    static func snow(_ flakes: [NewYear.Flake], at seconds: Double, in box: CGRect, onLight: Bool,
                     _ context: GraphicsContext) {
        var sky = context
        sky.clip(to: Path(box))
        for flake in flakes {
            let place = flake.place(at: seconds, width: Double(box.width), height: Double(box.height))
            let radius = CGFloat(flake.radius)
            let circle = Path(ellipseIn: CGRect(x: box.minX + CGFloat(place.x) - radius, y: box.minY + CGFloat(place.y) - radius,
                                                width: radius * 2, height: radius * 2))
            sky.fill(circle, with: .color(Color.white.opacity(place.opacity)))
            if onLight {
                sky.stroke(circle, with: .color(Color(white: 0.45).opacity(place.opacity * 0.45)), lineWidth: 0.75)
            }
        }
    }

    static func garland(_ bulbs: [NewYear.Bulb], at seconds: Double, in box: CGRect, _ context: GraphicsContext) {
        let top = box.minY + CGFloat(NewYear.wireTop)
        let swag = CGFloat(NewYear.swagWidth)
        var wire = Path()
        wire.move(to: CGPoint(x: box.minX, y: top))
        for index in 0..<NewYear.swags(width: Double(box.width)) {
            let left = box.minX + CGFloat(index) * swag
            // The curve's lowest point is half as deep as its control point.
            wire.addQuadCurve(to: CGPoint(x: left + swag, y: top),
                              control: CGPoint(x: left + swag / 2, y: top + CGFloat(NewYear.swagDepth) * 2))
        }
        context.stroke(wire, with: .color(Color.black.opacity(0.5)), lineWidth: 1.5)
        for bulb in bulbs {
            var place = context
            place.translateBy(x: box.minX + CGFloat(bulb.x), y: box.minY + CGFloat(bulb.y))
            place.rotate(by: .degrees(bulb.lean))
            draw(bulb, glow: bulb.glow(at: seconds), place)
        }
    }

    /// One bulb hanging from the wire at the context's origin: its glow, the dark cap, the glass, a spot of light on it.
    private static func draw(_ bulb: NewYear.Bulb, glow: Double, _ context: GraphicsContext) {
        let color = bulb.color.color
        let middle = CGPoint(x: 0, y: 7.5)
        let reach: CGFloat = 11
        context.fill(Path(ellipseIn: CGRect(x: middle.x - reach, y: middle.y - reach, width: reach * 2, height: reach * 2)),
                     with: .radialGradient(Gradient(colors: [color.opacity(0.7 * glow), color.opacity(0)]), center: middle,
                                           startRadius: 2, endRadius: reach))
        context.fill(Path(CGRect(x: -1.75, y: -0.5, width: 3.5, height: 3.5)), with: .color(Color.black.opacity(0.6)))
        var glass = Path()
        glass.move(to: CGPoint(x: 0, y: 2.5))
        glass.addCurve(to: CGPoint(x: 0, y: 12.5), control1: CGPoint(x: 5.4, y: 2.7), control2: CGPoint(x: 3.9, y: 9.4))
        glass.addCurve(to: CGPoint(x: 0, y: 2.5), control1: CGPoint(x: -3.9, y: 9.4), control2: CGPoint(x: -5.4, y: 2.7))
        context.fill(glass, with: .color(color))
        context.fill(Path(ellipseIn: CGRect(x: -2, y: 4.2, width: 1.6, height: 3)), with: .color(Color.white.opacity(0.55)))
    }
}
#endif
