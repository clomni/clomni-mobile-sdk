package ai.clomni.messenger.ui

import ai.clomni.messenger.presentation.ClomniTheme
import ai.clomni.messenger.presentation.NewYear
import ai.clomni.messenger.presentation.RgbColor
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.channels.Channel
import kotlin.math.min

/**
 * The garland and the snow of [NewYear], drawn in code behind Home's header, down to 16 dp under its own bottom (where
 * the brand colour starts to fade). With "Remove animations" the same picture stands still.
 *
 * It costs nothing while nobody sees it: the next frame is asked for only by one that was drawn with the header in view
 * ([inView], read when drawing), so Home in a tab behind another, under a conversation or scrolled up past its header
 * asks for none; a stopped activity has no frames at all. In view it is redrawn 30 times a second, alone in its layer.
 * It takes no taps and says nothing to TalkBack.
 */
@Composable
internal fun NewYearSky(theme: ClomniTheme, inView: () -> Boolean, modifier: Modifier = Modifier) {
    val still = reduceMotion() || LocalInspectionMode.current
    val seconds = remember { mutableFloatStateOf(0f) }
    val drawn = remember { Channel<Unit>(Channel.CONFLATED) }
    if (!still) {
        LaunchedEffect(Unit) {
            var last = 0L
            while (true) {
                drawn.receive()
                var now = withFrameMillis { it }
                while (now - last < FRAME_MS) now = withFrameMillis { it }
                // After a rest it goes on from where it stood.
                seconds.floatValue += min(now - last, 100L) / 1000f
                last = now
            }
        }
    }
    val lightHeader = theme.colors.headerText.luminance < 0.5
    // Dark on every header but a nearly black one, where a dark wire would leave the bulbs hanging on nothing.
    val wire = if (theme.colors.headerFrom.luminance < 0.02) Color.White.copy(alpha = 0.4f) else Color(0xFF14201C).copy(alpha = 0.75f)
    Spacer(
        modifier.graphicsLayer().drawWithCache {
            val unit = density
            val width = size.width / unit
            val bulbs = NewYear.bulbs(width)
            val flakes = NewYear.flakes(width)
            val garland = Path().apply {
                moveTo(0f, NewYear.WIRE_TOP)
                repeat(NewYear.swags(width)) {
                    relativeQuadraticTo(NewYear.SWAG_WIDTH / 2, NewYear.SWAG_DEPTH * 2, NewYear.SWAG_WIDTH, 0f)
                }
            }
            val glows = NewYear.COLORS.associateWith { glow(it) }
            val height = size.height / unit + 16f
            onDrawBehind {
                if (!still && inView()) drawn.trySend(Unit)
                val now = seconds.floatValue
                // Everything below is in dp.
                withTransform({ scale(unit, unit, Offset.Zero) }) {
                    for (flake in flakes) {
                        val at = Offset(flake.xAt(now, width), flake.yAt(now, height))
                        val opacity = flake.opacityAt(now)
                        drawCircle(Color.White, flake.radius, at, opacity)
                        if (lightHeader) drawCircle(FLAKE_EDGE, flake.radius, at, opacity * 0.5f, Stroke(0.6f))
                    }
                    drawPath(garland, wire, style = Stroke(1.3f, cap = StrokeCap.Round))
                    for (bulb in bulbs) drawBulb(bulb, glows.getValue(bulb.color), bulb.glow(now), wire)
                }
            }
        },
    )
}

/** A flat pool of light that lets go towards its edge. */
private fun glow(color: RgbColor): Brush = Brush.radialGradient(
    0f to color.color.copy(alpha = 0.5f),
    0.7f to color.color.copy(alpha = 0.34f),
    1f to color.color.copy(alpha = 0f),
    center = Offset.Zero,
    radius = GLOW,
)

/** The cap on the wire, the drop under it with a speck of light, and the glow round it, breathing. */
private fun DrawScope.drawBulb(bulb: NewYear.Bulb, glow: Brush, strength: Float, wire: Color) {
    withTransform({
        translate(bulb.x, bulb.y)
        rotate(bulb.lean, Offset.Zero)
    }) {
        withTransform({ translate(0f, 8f) }) { drawCircle(glow, GLOW, Offset.Zero, strength) }
        drawRect(wire.copy(alpha = min(1f, wire.alpha + 0.2f)), Offset(-1.7f, -0.4f), Size(3.4f, 3.4f))
        drawPath(DROP, bulb.color.color)
        drawOval(Color.White, Offset(-1.8f, 4.6f), Size(1.3f, 3.2f), alpha = 0.75f)
    }
}

/** The bulb: 7 wide, 10 high, round at the cap and narrowing to its tip. */
private val DROP = Path().apply {
    moveTo(0f, 13f)
    cubicTo(-1.6f, 11.6f, -3.6f, 9f, -3.6f, 6.3f)
    cubicTo(-3.6f, 4.2f, -2.2f, 2.8f, 0f, 2.8f)
    cubicTo(2.2f, 2.8f, 3.6f, 4.2f, 3.6f, 6.3f)
    cubicTo(3.6f, 9f, 1.6f, 11.6f, 0f, 13f)
    close()
}

private const val GLOW = 9.5f
private const val FRAME_MS = 30L
private val FLAKE_EDGE = Color(0xFF7A8494)
