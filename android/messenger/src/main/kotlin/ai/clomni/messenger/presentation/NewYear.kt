package ai.clomni.messenger.presentation

import kotlin.math.atan
import kotlin.math.sin

/**
 * Home's New Year look (config season "new_year", SDK 1.0.8): a garland along the header's top edge and snow over the
 * header, behind the words. Only where everything is and how bright, so it is tested without a screen; the drawing is
 * NewYearSky's. The numbers, and the dice they are thrown with, are iOS's and the web's too.
 */
internal object NewYear {
    /** The header's content starts this much lower, under the garland. */
    const val SHIFT = 18f

    const val SWAG_WIDTH = 80f
    const val SWAG_DEPTH = 9f

    /** The wire's ends hang this far under the header's top edge. */
    const val WIRE_TOP = 2f

    /** The bulbs' colours, in turn. */
    val COLORS: List<RgbColor> = listOf("#F7B538", "#E5484D", "#3DA5F4", "#37B679", "#F28C38").mapNotNull(RgbColor::parse)

    /** Where on a swag its four bulbs hang, 0 to 1. */
    private val HANGS = floatArrayOf(0.155f, 0.385f, 0.615f, 0.845f)

    class Bulb(
        /** Where it hangs on the wire, dp from the header's top left. */
        val x: Float,
        val y: Float,
        /** It leans with the wire, degrees. */
        val lean: Float,
        val color: RgbColor,
        /** One breath of its glow, seconds. */
        val period: Float,
        /** Where in the breath it starts, 0 to 1: they never breathe together. */
        val phase: Float,
    ) {
        /** The glow's strength at a moment, 0.35 to 1. */
        fun glow(seconds: Float): Float = 0.675f + 0.325f * wave(seconds / period + phase)
    }

    class Flake(
        /** Where it falls, 0 to 1 of the width. */
        val x: Float,
        val radius: Float,
        val opacity: Float,
        /** From the top to the bottom, seconds. */
        val fall: Float,
        /** How far down it is when the picture starts, 0 to 1. */
        val phase: Float,
        /** Sideways, dp, and one sway in seconds. */
        val sway: Float,
        val swayPeriod: Float,
    ) {
        /** How far down it is at a moment, 0 to 1. */
        fun down(seconds: Float): Float = (seconds / fall + phase).mod(1f)

        fun xAt(seconds: Float, width: Float): Float = x * width + sway * wave(seconds / swayPeriod + phase)

        /** It comes in from above the edge. */
        fun yAt(seconds: Float, height: Float): Float = down(seconds) * (height + radius) - radius

        /** It fades over the last fifth. */
        fun opacityAt(seconds: Float): Float {
            val down = down(seconds)
            return opacity * if (down > 0.8f) (1f - down) / 0.2f else 1f
        }
    }

    /** How many swags the wire hangs in over [width] dp; the last one may run past the side. */
    fun swags(width: Float): Int = kotlin.math.ceil(width / SWAG_WIDTH).toInt().coerceAtLeast(0)

    fun bulbs(width: Float): List<Bulb> = List(swags(width) * HANGS.size) { index ->
        val along = HANGS[index % HANGS.size]
        val slope = 4 * SWAG_DEPTH * (1 - 2 * along) / SWAG_WIDTH
        val dice = Dice(index + 101L)
        Bulb(
            x = (index / HANGS.size + along) * SWAG_WIDTH,
            // The swag is the curve a quadratic Bézier with its control point twice as deep draws.
            y = WIRE_TOP + 4 * SWAG_DEPTH * along * (1 - along),
            lean = Math.toDegrees(atan(slope.toDouble())).toFloat() * 0.6f,
            color = COLORS[index % COLORS.size],
            period = dice.next(2f, 3f),
            phase = dice.next(0f, 1f),
        )
    }

    /** 24 on the narrowest phone, 34 on a wide one. */
    fun flakes(width: Float): List<Flake> = List((width / 13).toInt().coerceIn(24, 34)) { index ->
        val dice = Dice(index + 7L)
        Flake(
            // Golden steps spread them over the width; thrown alone they would come in heaps.
            x = (index * 0.618_033_988_75 + 0.1).mod(1.0).toFloat(),
            radius = dice.next(1f, 3.4f),
            opacity = dice.next(0.55f, 0.95f),
            fall = dice.next(6f, 12f),
            phase = dice.next(0f, 1f),
            sway = dice.next(4f, 10f),
            swayPeriod = dice.next(3f, 6f),
        )
    }

    private fun wave(turns: Float): Float = sin(2 * Math.PI * turns).toFloat()

    /** Numbers that look thrown but are the same every time (SplitMix64), so the standing picture is always this one. */
    private class Dice(seed: Long) {
        private var state = seed * 0xD1342543DE82EF95uL.toLong()

        fun next(from: Float, to: Float): Float {
            state += 0x9E3779B97F4A7C15uL.toLong()
            var mixed = state
            mixed = (mixed xor (mixed ushr 30)) * 0xBF58476D1CE4E5B9uL.toLong()
            mixed = (mixed xor (mixed ushr 27)) * 0x94D049BB133111EBuL.toLong()
            mixed = mixed xor (mixed ushr 31)
            return from + ((mixed ushr 11).toDouble() / (1L shl 53)).toFloat() * (to - from)
        }
    }
}
