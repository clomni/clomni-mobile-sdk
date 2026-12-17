package ai.clomni.messenger.ui

import ai.clomni.messenger.presentation.LocationAccess
import org.junit.Assert.assertEquals
import org.junit.Test

/** SDK 1.0.8 (contract L): when the system's question is asked, and the address the phone's maps get. */
class PhoneLocationTest {
    @Test
    fun refusedForGoodOnlyWhenAskedAndTheSystemAsksNoMore() {
        assertEquals("first time", LocationAccess.UNDECIDED, PhoneLocation.access(granted = false, asked = false, mayAskAgain = false))
        assertEquals("refused once: Android asks again", LocationAccess.UNDECIDED, PhoneLocation.access(granted = false, asked = true, mayAskAgain = true))
        assertEquals("refused for good: only the settings", LocationAccess.DENIED, PhoneLocation.access(granted = false, asked = true, mayAskAgain = false))
        assertEquals(LocationAccess.GRANTED, PhoneLocation.access(granted = true, asked = true, mayAskAgain = false))
    }

    @Test
    fun theMapsGetThePlaceAndItsName() {
        assertEquals("geo:40.37215,49.8432?q=40.37215,49.8432(M%C9%99kan%C4%B1m)", PhoneLocation.geo(40.37215, 49.8432, "M%C9%99kan%C4%B1m"))
        assertEquals("a bracket in a name does not end it", "geo:1.5,2.5?q=1.5,2.5(Ofis%20%282%29)", PhoneLocation.geo(1.5, 2.5, "Ofis%20(2)"))
    }
}
