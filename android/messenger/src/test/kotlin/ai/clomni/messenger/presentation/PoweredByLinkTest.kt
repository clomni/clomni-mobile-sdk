package ai.clomni.messenger.presentation

import org.junit.Assert.assertEquals
import org.junit.Test

/** SDK 1.0.8 (contract U): the link under Home says which app the visitor comes from. */
class PoweredByLinkTest {
    @Test
    fun poweredByNamesTheApp() {
        assertEquals(
            "https://clomni.ai/?utm_source=mobile_sdk&utm_medium=powered_by&utm_campaign=com.example.app&utm_content=android",
            PoweredByLink.url("com.example.app"),
        )
        assertEquals("https://clomni.ai/?utm_source=mobile_sdk&utm_medium=powered_by&utm_content=android", PoweredByLink.url(""))
    }
}
