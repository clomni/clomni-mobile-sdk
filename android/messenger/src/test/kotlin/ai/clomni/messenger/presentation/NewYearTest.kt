package ai.clomni.messenger.presentation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

/** SDK 1.0.8 (contract N): Home's New Year look. The same cases as iOS. */
class NewYearTest {
    @Test
    fun theGarlandHangsInSwagsOfFourBulbs() {
        assertEquals(5, NewYear.swags(393f))
        assertEquals(1, NewYear.swags(80f))
        assertEquals(0, NewYear.swags(0f))
        val bulbs = NewYear.bulbs(393f)
        assertEquals(20, bulbs.size)
        assertEquals("the colours in turn", listOf("#F7B538", "#E5484D", "#3DA5F4", "#37B679", "#F28C38", "#F7B538"), bulbs.take(6).map { it.color.hex })
        assertTrue("left to right", bulbs.zipWithNext().all { (a, b) -> a.x < b.x })
        assertTrue("on the wire, never over the edge", bulbs.all { it.y in NewYear.WIRE_TOP..NewYear.WIRE_TOP + NewYear.SWAG_DEPTH })
        assertTrue("the first half of a swag goes down, the second up", bulbs[0].lean > 0 && bulbs[3].lean < 0)
        assertTrue(bulbs.all { it.period in 2f..3f })
        assertTrue("they never breathe together", bulbs.map { it.phase }.distinct().size == bulbs.size)
        for (moment in 0..60) assertTrue(bulbs.all { it.glow(moment / 10f) in 0.349f..1.001f })
    }

    @Test
    fun theSnowFallsAndFadesBeforeTheEnd() {
        assertEquals(24, NewYear.flakes(280f).size)
        assertEquals(30, NewYear.flakes(393f).size)
        assertEquals(34, NewYear.flakes(1_200f).size)
        val flakes = NewYear.flakes(393f)
        assertTrue(flakes.all { it.radius in 1f..3.4f && it.opacity in 0.55f..0.95f && it.fall in 6f..12f && it.x in 0f..1f })
        val flake = flakes.first()
        val start = (1 - flake.phase) * flake.fall + 0.01f
        assertTrue("it comes in from over the edge", flake.yAt(start, 230f) < 0f)
        assertTrue(flake.yAt(start + flake.fall * 0.5f, 230f) in 100f..130f)
        assertEquals(flake.opacity, flake.opacityAt(start + flake.fall * 0.5f), 0.001f)
        assertTrue("over the last fifth", flake.opacityAt(start + flake.fall * 0.9f) < flake.opacity * 0.6f)
        assertTrue(flake.opacityAt(start + flake.fall * 0.995f) < 0.05f)
        assertTrue("a slight sway", (0..200).all { kotlin.math.abs(flake.xAt(it / 10f, 393f) - flake.x * 393f) <= 10f })
    }

    @Test
    fun thePictureIsTheSameEveryTime() {
        assertEquals(NewYear.flakes(393f).map { it.x to it.phase }, NewYear.flakes(393f).map { it.x to it.phase })
    }

    @Test
    fun onlyTheConfigTurnsItOn() {
        val config = Fixture.exampleConfig
        fun header(newYear: Boolean?) = HomePresenter(ClomniStrings("az"), TimeZone.getTimeZone("UTC"), 0)
            .home(MessengerSnapshot(config = newYear?.let { config.copy(newYear = it) }, configLoad = MessengerSnapshot.Load.LOADED)).header
        assertTrue(header(true).newYear)
        assertFalse(header(false).newYear)
        assertFalse("no config yet", header(null).newYear)
        assertFalse("the example has no season", config.newYear)
    }
}
