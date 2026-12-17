package ai.clomni.messenger.ui

import ai.clomni.messenger.log.ClomniLog
import ai.clomni.messenger.presentation.LocationAccess
import ai.clomni.messenger.presentation.LocationSource
import ai.clomni.messenger.presentation.PhonePosition
import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.location.LocationRequest
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import kotlin.math.roundToLong

/**
 * The system's own LocationManager (SDK 1.0.8): the SDK depends on no location library and asks for nothing until the
 * user taps «Məkanım». Every provider the app may use and the phone has on is asked at once, and [LocationFinder]
 * takes the best of what they say.
 */
@SuppressLint("MissingPermission")
internal class PhoneLocation(context: Context) : LocationSource {
    private val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    private val resolver = context.contentResolver
    private var listener: LocationListener? = null

    override val enabled: Boolean
        get() = when {
            manager == null -> false
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.P -> manager.isLocationEnabled
            else -> @Suppress("DEPRECATION")
            Settings.Secure.getInt(resolver, Settings.Secure.LOCATION_MODE, Settings.Secure.LOCATION_MODE_OFF) != Settings.Secure.LOCATION_MODE_OFF
        }

    override fun lastKnown(): List<PhonePosition> = providers().mapNotNull { provider ->
        // A provider the granted permission does not cover throws (GPS with the approximate one, before Android 12).
        runCatching { manager?.getLastKnownLocation(provider)?.position() }.getOrNull()
    }

    override fun start(found: (PhonePosition) -> Unit): Boolean {
        stop()
        // Every method written out: before Android 11 the interface has no defaults for them.
        val heard = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                // A position already on its way when the sheet closed.
                if (listener === this) found(location.position())
            }

            override fun onProviderEnabled(provider: String) = Unit

            override fun onProviderDisabled(provider: String) = Unit

            @Deprecated("Deprecated in Java")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
        }
        listener = heard
        val asked = providers().count { provider -> runCatching { ask(provider, heard) }.isSuccess }
        if (asked == 0) stop()
        return asked > 0
    }

    override fun stop() {
        listener?.let { manager?.removeUpdates(it) }
        listener = null
    }

    private fun ask(provider: String, listener: LocationListener) {
        val manager = manager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val request = LocationRequest.Builder(INTERVAL_MS).setQuality(LocationRequest.QUALITY_HIGH_ACCURACY).build()
            manager.requestLocationUpdates(provider, request, { it.run() }, listener)
        } else {
            manager.requestLocationUpdates(provider, INTERVAL_MS, 0f, listener, Looper.getMainLooper())
        }
    }

    private fun providers(): List<String> = runCatching { manager?.getProviders(true) }.getOrNull().orEmpty() - LocationManager.PASSIVE_PROVIDER

    private fun Location.position() = PhonePosition(
        lat = degrees(latitude),
        lng = degrees(longitude),
        accuracyM = if (hasAccuracy()) accuracy else null,
        // By the phone's running clock: a position's own time is the satellite's or the network's, not the phone's.
        at = System.currentTimeMillis() - (SystemClock.elapsedRealtimeNanos() - elapsedRealtimeNanos) / 1_000_000,
        simulated = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) isMock else @Suppress("DEPRECATION") isFromMockProvider,
    )

    companion object {
        private const val INTERVAL_MS = 500L

        /** Six decimals are about 10 cm; the rest is noise. */
        private fun degrees(value: Double): Double = (value * 1_000_000).roundToLong() / 1_000_000.0

        /**
         * The location permissions the app declares (the SDK's manifest adds none, so an app that does not send the
         * location asks for none). Without one there is no «Məkanım» in the attachment sheet, and the log says why once.
         */
        fun declared(context: Context): List<String> {
            val declared = runCatching {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions
            }.getOrNull().orEmpty().filter { it == ACCESS_FINE_LOCATION || it == ACCESS_COARSE_LOCATION }
            if (declared.isEmpty() && !loggedUndeclared) {
                loggedUndeclared = true
                ClomniLog.warning {
                    "sending the location is off: the app's manifest has no android.permission.ACCESS_FINE_LOCATION or ACCESS_COARSE_LOCATION"
                }
            }
            return declared
        }

        private var loggedUndeclared = false

        /** Either permission granted; never asked, or asked again allowed; or refused for good (only the settings can give it). */
        fun access(activity: Activity?, context: Context, declared: List<String>): LocationAccess = access(
            granted = declared.any { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED },
            asked = prefs(context).getBoolean(ASKED, false),
            mayAskAgain = declared.any { activity?.shouldShowRequestPermissionRationale(it) == true },
        )

        fun access(granted: Boolean, asked: Boolean, mayAskAgain: Boolean): LocationAccess = when {
            granted -> LocationAccess.GRANTED
            asked && !mayAskAgain -> LocationAccess.DENIED
            else -> LocationAccess.UNDECIDED
        }

        /** The system asked once: a later refusal without the rationale is for good. */
        fun markAsked(context: Context) = prefs(context).edit().putBoolean(ASKED, true).apply()

        private fun prefs(context: Context) = context.getSharedPreferences("clomni_location", Context.MODE_PRIVATE)
        private const val ASKED = "location_asked"

        /** «Ayarlara keç» while location is off on the phone: the system's location page. */
        fun openLocationSettings(context: Context) {
            val intent = Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
        }

        /**
         * The place in the phone's maps, with a pin and its name; a phone without a maps app opens it in the browser
         * ([browse]).
         */
        fun openMap(context: Context, lat: Double, lng: Double, label: String, browse: (String) -> Unit) {
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(geo(lat, lng, Uri.encode(label))))) }
                .onFailure { runCatching { browse("https://www.google.com/maps/search/?api=1&query=$lat,$lng") } }
        }

        /** `geo:40.37215,49.8432?q=40.37215,49.8432(M%C9%99kan%C4%B1m)`; [label] already encoded. */
        fun geo(lat: Double, lng: Double, label: String): String = "geo:$lat,$lng?q=$lat,$lng(${label.replace("(", "%28").replace(")", "%29")})"
    }
}
