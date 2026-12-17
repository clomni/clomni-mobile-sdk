import Foundation

/// Home's New Year look (config season "new_year", SDK 1.0.8): a garland under the status bar and snow over the header,
/// behind the words. Only where everything is and how bright, so it is the same on every phone and is tested without a
/// screen; NewYearView draws it. The numbers are Android's and the web's too.
package enum NewYear {
    /// The header's content starts this much lower, under the garland.
    package static let shift = 18.0
    /// The garland's whole height from the wire's top: a swag, a bulb under its lowest point and its glow.
    package static let garlandHeight = 32.0
    package static let swagWidth = 80.0
    package static let swagDepth = 9.0
    /// The wire's ends hang this far under the header's top edge.
    package static let wireTop = 2.0

    package struct Bulb: Sendable, Equatable {
        /// Where it hangs on the wire, from the header's top left.
        package let x: Double
        package let y: Double
        /// It leans with the wire, in degrees.
        package let lean: Double
        package let color: RGBColor
        /// One breath of its glow, in seconds.
        package let period: Double
        /// Where in the breath it starts, 0 to 1: they never breathe together.
        package let phase: Double

        /// The glow's strength at a moment, 0.35 to 1.
        package func glow(at seconds: Double) -> Double {
            0.675 + 0.325 * sin(2 * .pi * (seconds / period + phase))
        }
    }

    package struct Flake: Sendable, Equatable {
        /// Where it falls, 0 to 1 of the width.
        package let x: Double
        package let radius: Double
        package let opacity: Double
        /// From the top to the bottom, in seconds.
        package let fall: Double
        /// How far down it is when the picture starts, 0 to 1.
        package let phase: Double
        /// Sideways, in points, and one sway in seconds.
        package let sway: Double
        package let swayPeriod: Double

        package struct Place: Sendable, Equatable {
            package let x: Double
            package let y: Double
            package let opacity: Double
        }

        /// Where it is at a moment in a box of this size. It comes in from above and fades over the last fifth.
        package func place(at seconds: Double, width: Double, height: Double) -> Place {
            let turns = seconds / fall + phase
            let down = turns - turns.rounded(.down)
            let fade = down > 0.8 ? (1 - down) / 0.2 : 1
            return Place(x: x * width + sway * sin(2 * .pi * (seconds / swayPeriod + phase)),
                         y: down * (height + radius) - radius, opacity: opacity * fade)
        }
    }

    /// The bulbs' colours, in turn.
    package static let colors = ["#F7B538", "#E5484D", "#3DA5F4", "#37B679", "#F28C38"].compactMap { RGBColor(hex: $0) }
    /// Where on a swag its four bulbs hang, 0 to 1.
    private static let hangs = [0.155, 0.385, 0.615, 0.845]

    /// How many swags the wire hangs in over this width; the last one may run past the side.
    package static func swags(width: Double) -> Int {
        max(0, Int((width / swagWidth).rounded(.up)))
    }

    package static func bulbs(width: Double) -> [Bulb] {
        (0..<swags(width: width) * hangs.count).map { index -> Bulb in
            let along = hangs[index % hangs.count]
            // The swag is the curve a quadratic Bézier with its control point twice as deep draws.
            let y = wireTop + 4 * swagDepth * along * (1 - along)
            let slope = 4 * swagDepth * (1 - 2 * along) / swagWidth
            var chance = Chance(seed: UInt64(index) + 101)
            return Bulb(x: (Double(index / hangs.count) + along) * swagWidth, y: y,
                        lean: atan(slope) * 180 / .pi * 0.6, color: colors[index % colors.count],
                        period: chance.next(2...3), phase: chance.next(0...1))
        }
    }

    /// 24 on the narrowest phone, 34 on a wide one.
    package static func flakes(width: Double) -> [Flake] {
        (0..<min(34, max(24, Int(width / 13)))).map { index in
            var chance = Chance(seed: UInt64(index) + 7)
            // Golden steps spread them over the width; thrown alone they would come in heaps.
            let x = (Double(index) * 0.618_033_988_75 + 0.1).truncatingRemainder(dividingBy: 1)
            return Flake(x: x, radius: chance.next(1...3.4), opacity: chance.next(0.55...0.95),
                         fall: chance.next(6...12), phase: chance.next(0...1), sway: chance.next(4...10),
                         swayPeriod: chance.next(3...6))
        }
    }

    /// Numbers that look thrown but are the same every time (SplitMix64), so the standing picture is always this one.
    private struct Chance {
        private var state: UInt64

        init(seed: UInt64) { state = seed &* 0xD134_2543_DE82_EF95 }

        mutating func next(_ range: ClosedRange<Double>) -> Double {
            state &+= 0x9E37_79B9_7F4A_7C15
            var mixed = state
            mixed = (mixed ^ (mixed >> 30)) &* 0xBF58_476D_1CE4_E5B9
            mixed = (mixed ^ (mixed >> 27)) &* 0x94D0_49BB_1331_11EB
            mixed ^= mixed >> 31
            return range.lowerBound + Double(mixed >> 11) / Double(1 << 53) * (range.upperBound - range.lowerBound)
        }
    }
}
