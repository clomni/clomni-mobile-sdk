package ai.clomni.messenger.presentation

import ai.clomni.messenger.presentation.LocationFinder.State
import ai.clomni.messenger.protocol.ClientMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** SDK 1.0.8 (contract L): where the user is, as the sheet looks for it, and the map picture's measures. The same cases as iOS. */
class UserLocationTest {
    private val time = FakeTime()

    private class Phone : LocationSource {
        override var enabled = true
        var known = emptyList<PhonePosition>()
        var canStart = true
        var starts = 0
        var listening: ((PhonePosition) -> Unit)? = null

        override fun lastKnown() = known

        override fun start(found: (PhonePosition) -> Unit): Boolean {
            starts++
            if (canStart) listening = found
            return canStart
        }

        override fun stop() {
            listening = null
        }
    }

    private val phone = Phone()
    private var access = LocationAccess.GRANTED
    private val states = mutableListOf<State>()
    private val finder = LocationFinder(phone, { access }, time) { time.now }.also { f -> f.onChange = { states += f.state } }

    private fun at(accuracy: Float?, age: Long = 0, lat: Double = 40.37215) = PhonePosition(lat, 49.8432, accuracy, time.now - age)

    @Test
    fun aGoodPositionEndsTheSearch() {
        time.advance(60_000)
        finder.start()
        assertEquals(State.Finding, finder.state)
        time.advance(2_000)
        val good = at(12f)
        phone.listening!!(good)
        assertEquals(State.Found(good, settled = true), finder.state)
        assertFalse((finder.state as State.Found).rough)
        assertNull("the phone looks no further", phone.listening)
        time.advance(60_000)
        assertEquals("and the 15 seconds no longer count", listOf(State.Finding, State.Found(good, settled = true)), states)
    }

    @Test
    fun theFirstPositionShowsAtOnceAndOnlyABetterOneReplacesIt() {
        finder.start()
        val first = at(80f)
        phone.listening!!(first)
        assertEquals("it can be sent already", State.Found(first, settled = false), finder.state)
        phone.listening!!(at(60f, lat = 40.5))
        assertEquals("a little better is not worth moving the pin for", first, (finder.state as State.Found).position)
        phone.listening!!(at(200f, lat = 40.6))
        phone.listening!!(at(null, lat = 40.7))
        assertEquals("worse, or who knows", first, (finder.state as State.Found).position)
        val better = at(40f, lat = 40.3722)
        phone.listening!!(better)
        assertEquals(State.Found(better, settled = false), finder.state)
        time.advance(15_000)
        assertEquals("the best of 15 seconds", State.Found(better, settled = true), finder.state)
        assertNull(phone.listening)
    }

    @Test
    fun anApproximatePositionIsCalledSoOnlyWhenNoBetterOneIsComing() {
        finder.start()
        phone.listening!!(at(1_500f))
        assertFalse("still looking", (finder.state as State.Found).rough)
        time.advance(15_000)
        assertTrue((finder.state as State.Found).rough)
        finder.start()
        assertEquals("«Yenidən yoxla»", State.Finding, finder.state)
        phone.listening!!(at(100f))
        time.advance(15_000)
        assertFalse("100 metres is not over 100", (finder.state as State.Found).rough)
        finder.start()
        phone.listening!!(at(null))
        time.advance(15_000)
        assertTrue("a phone that does not say how sure it is", (finder.state as State.Found).rough)
    }

    @Test
    fun aPositionFromEarlierCountsWhenItIsFreshAndNear() {
        time.advance(600_000)
        phone.known = listOf(at(8f, age = 31_000), at(51f, age = 1_000), at(45f, age = 29_000), at(30f, age = 5_000))
        finder.start()
        assertEquals(State.Found(at(30f, age = 5_000), settled = false), finder.state)
        assertEquals("a better one is still looked for", 1, phone.starts)

        phone.known = listOf(at(12f, age = 5_000))
        finder.start()
        assertEquals(State.Found(at(12f, age = 5_000), settled = true), finder.state)
        assertEquals("good as it is: the phone is not asked at all", 1, phone.starts)

        phone.known = listOf(at(8f, age = 31_000), at(null))
        finder.start()
        assertEquals("too old, and one nobody is sure of", State.Finding, finder.state)
        phone.listening!!(at(5f, age = 45_000))
        assertEquals("a provider may begin with an old one", State.Finding, finder.state)
    }

    @Test
    fun nothingInFifteenSeconds() {
        finder.start()
        time.advance(14_999)
        assertEquals(State.Finding, finder.state)
        time.advance(1)
        assertEquals(State.Failed, finder.state)
        assertNull(phone.listening)
        phone.canStart = false
        finder.start()
        assertEquals("no provider at all: said at once", State.Failed, finder.state)
    }

    @Test
    fun withoutPermissionOrWithLocationOffThePhoneIsNotAsked() {
        access = LocationAccess.DENIED
        finder.start()
        assertEquals(State.Denied, finder.state)
        access = LocationAccess.GRANTED
        phone.enabled = false
        finder.resume()
        assertEquals("allowed in the settings, location off on the phone", State.Off, finder.state)
        assertEquals(0, phone.starts)
        phone.enabled = true
        finder.resume()
        assertEquals("turned on: it looks by itself", State.Finding, finder.state)
        assertEquals(1, phone.starts)
    }

    @Test
    fun closedOrInTheBackgroundNothingIsLookedFor() {
        finder.start()
        val late = phone.listening!!
        finder.stop()
        assertEquals(State.Idle, finder.state)
        assertNull(phone.listening)
        late(at(5f))
        assertEquals("one already on its way changes nothing", State.Idle, finder.state)
        finder.resume()
        assertEquals("the sheet is closed: the app coming back starts nothing", State.Idle, finder.state)

        finder.start()
        finder.pause()
        assertNull(phone.listening)
        time.advance(60_000)
        assertEquals("the 15 seconds stand still too", State.Finding, finder.state)
        finder.resume()
        assertTrue(phone.listening != null)

        phone.listening!!(at(9f))
        finder.pause()
        finder.resume()
        assertEquals("found already: nothing more to look for", State.Found(at(9f, age = 0), settled = true), finder.state)
    }

    @Test
    fun theMessageSaysWhatThePhoneSaid() {
        val sent = PhonePosition(40.37215, 49.8432, 12.6f, 1_797_505_385_000L, simulated = true).message("msg_f65")
        assertEquals(
            ClientMessage.Location(40.37215, 49.8432, 13, "2026-12-17T11:03:05.000Z", simulated = true, clientId = sent.clientId, replyTo = "msg_f65"),
            sent,
        )
        assertNull(PhonePosition(1.0, 2.0, null, 0).message(null).accuracyM)
    }

    @Test
    fun theCircleIsDrawnToTheMapsScale() {
        // The Earth's 40 075 017 metres are 2^17 tiles of 256 dp at the equator.
        assertEquals(40_075_016.7 / (256 * 131_072), MapPicture.metresPerDp(0.0), 0.0001)
        assertEquals("Baku", 0.9099, MapPicture.metresPerDp(40.37), 0.0001)
        assertEquals(98.9f, MapPicture.circle(40.37, 90)!!, 0.05f)
        assertEquals("12 metres show around the pin", 13.19f, MapPicture.circle(40.37, 12)!!, 0.01f)
        assertNull("10 would hide behind it", MapPicture.circle(40.37, 10))
        assertNull(MapPicture.circle(40.37, null))
        assertEquals("a wider sheet draws the picture larger, the circle with it", 2 * 98.9f, MapPicture.circle(40.37, 90, 2f)!!, 0.1f)
        assertEquals(1f, MapPicture.scale(236f, 138f), 0f)
        assertEquals(1.0648f, MapPicture.scale(320f, 230f), 0.001f)
        assertEquals(2f, MapPicture.scale(720f, 230f), 0f)
    }
}
