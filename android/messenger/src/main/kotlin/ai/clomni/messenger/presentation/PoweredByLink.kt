package ai.clomni.messenger.presentation

import java.net.URLEncoder

/**
 * Where "Powered by Clomni" under Home leads (SDK 1.0.8): clomni.ai, saying that the visitor comes from a mobile app's
 * messenger and which app it is. Nothing about the user.
 */
internal object PoweredByLink {
    fun url(appPackage: String): String {
        val app = if (appPackage.isEmpty()) "" else "&utm_campaign=" + URLEncoder.encode(appPackage, "UTF-8")
        return "https://clomni.ai/?utm_source=mobile_sdk&utm_medium=powered_by$app&utm_content=android"
    }
}
