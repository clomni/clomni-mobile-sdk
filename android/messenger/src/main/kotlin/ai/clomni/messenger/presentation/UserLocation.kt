package ai.clomni.messenger.presentation

import ai.clomni.messenger.protocol.ClientMessage
import ai.clomni.messenger.protocol.Iso8601
import kotlin.math.PI
import kotlin.math.cos

/** A position as the phone gave it. */
internal data class PhonePosition(
    val lat: Double,
    val lng: Double,
    /** The radius in metres the phone is sure of; null when it does not say. */
    val accuracyM: Float?,
    /** Epoch milliseconds: when it was taken. */
    val at: Long,
    /** It comes from a mock provider. */
    val simulated: Boolean = false,
) {
    fun message(replyTo: String?): ClientMessage.Location = ClientMessage.Location(
        lat = lat,
        lng = lng,
        accuracyM = accuracyM?.let(Math::round),
        capturedAt = Iso8601.format(at),
        simulated = simulated,
        replyTo = replyTo,
    )
}

/** What the phone knows about where it is; `PhoneLocation` is one, tests use a fake. On the UI thread. */
internal interface LocationSource {
    /** Location is on in the phone's settings. */
    val enabled: Boolean

    /** Positions the phone took earlier, for whoever asked; none is asked for. */
    fun lastKnown(): List<PhonePosition>

    /** Positions from now on, until [stop]; false when nothing here can give one. */
    fun start(found: (PhonePosition) -> Unit): Boolean

    fun stop()
}

/** The app's location permission: either kind (precise or approximate), while the app is in use. */
internal enum class LocationAccess { GRANTED, UNDECIDED, DENIED }

/**
 * Finds where the user is while the location sheet is open (SDK 1.0.8), and only then: nothing is asked of the phone
 * before [start] and nothing after [stop].
 *
 * The first position shows at once and can be sent; a clearly better one takes its place until one is good enough
 * ([GOOD_M]) or [LIMIT_MS] are over. One the phone took earlier counts when it is fresh ([FRESH_MS]) and near
 * ([LAST_KNOWN_M]).
 */
internal class LocationFinder(
    private val source: LocationSource,
    private val access: () -> LocationAccess,
    private val scheduler: Scheduler,
    private val now: () -> Long,
) {
    sealed interface State {
        data object Idle : State

        data object Finding : State

        /** [settled]: no better one is coming; until then the place is shown without calling it approximate. */
        data class Found(val position: PhonePosition, val settled: Boolean) : State {
            /** «Məkan təxminidir…», with «Yenidən yoxla». It can be sent all the same. */
            val rough: Boolean get() = settled && (position.accuracyM ?: Float.MAX_VALUE) > ROUGH_M
        }

        /** The app may not know the location. */
        data object Denied : State

        /** Location is off in the phone's settings. */
        data object Off : State

        /** Nothing in [LIMIT_MS]. */
        data object Failed : State
    }

    var state: State = State.Idle
        private set(value) {
            if (field == value) return
            field = value
            onChange?.invoke()
        }

    var onChange: (() -> Unit)? = null

    private var limit: (() -> Unit)? = null

    /** The app went to the background while the phone was looking: it stopped, and starts again with the app. */
    private var held = false

    fun start() {
        release()
        held = false
        when {
            access() != LocationAccess.GRANTED -> state = State.Denied
            !source.enabled -> state = State.Off
            else -> find()
        }
    }

    fun stop() {
        release()
        held = false
        state = State.Idle
    }

    /** The app is no longer on screen. */
    fun pause() {
        if (limit == null) return
        release()
        held = true
    }

    /** Back on screen, perhaps from the settings the sheet sent the user to. */
    fun resume() {
        when {
            held -> start()
            state == State.Denied || state == State.Off -> start()
        }
    }

    private fun find() {
        state = State.Finding
        limit = scheduler.after(LIMIT_MS, ::finish)
        source.lastKnown()
            .filter { now() - it.at < FRESH_MS && (it.accuracyM ?: Float.MAX_VALUE) <= LAST_KNOWN_M }
            .minByOrNull { it.accuracyM ?: Float.MAX_VALUE }
            ?.let(::consider)
        if (limit == null) return
        if (!source.start(::consider)) finish()
    }

    private fun consider(position: PhonePosition) {
        // A provider may first repeat a position from long ago.
        if (limit == null || now() - position.at >= FRESH_MS) return
        val accuracy = position.accuracyM ?: Float.MAX_VALUE
        val best = (state as? State.Found)?.position
        if (best != null && accuracy > (best.accuracyM ?: Float.MAX_VALUE) * BETTER) return
        val good = accuracy <= GOOD_M
        if (good) release()
        state = State.Found(position, settled = good)
    }

    private fun finish() {
        release()
        val found = state as? State.Found
        state = found?.copy(settled = true) ?: State.Failed
    }

    private fun release() {
        limit?.invoke()
        limit = null
        source.stop()
    }

    companion object {
        /** The longest the phone looks. */
        const val LIMIT_MS = 15_000L

        /** Good enough to stop looking. */
        const val GOOD_M = 20f

        /** An accuracy this much smaller is worth moving the pin for (and fetching the map again). */
        const val BETTER = 0.7f

        /** Worse than this is approximate. */
        const val ROUGH_M = 100f

        const val FRESH_MS = 30_000L
        const val LAST_KNOWN_M = 50f
    }
}

/**
 * The server's map pictures (`GET /mobile/map`, a message's `map_url`): 720x432 pixels, the place in the middle, web
 * Mercator zoom 17 with its 256-pixel tiles drawn at twice their size. Two pixels are a dp, so a dp is one pixel of a
 * tile.
 */
internal object MapPicture {
    /** The picture in dp. */
    const val WIDTH = 360f
    const val HEIGHT = 216f

    /** A smaller circle would hide behind the pin. */
    const val MIN_CIRCLE = 12f

    fun metresPerDp(lat: Double): Double = 156_543.03392 * cos(lat * PI / 180) / (1 shl 17)

    /** How much larger than its own size the picture is drawn to fill a box of [width] x [height] dp; never smaller. */
    fun scale(width: Float, height: Float): Float = maxOf(1f, width / WIDTH, height / HEIGHT)

    /** The accuracy circle's radius in dp on a picture drawn at [scale]; null when there is none to draw. */
    fun circle(lat: Double, accuracyM: Int?, scale: Float = 1f): Float? =
        accuracyM?.let { (it / metresPerDp(lat) * scale).toFloat() }?.takeIf { it >= MIN_CIRCLE }
}
