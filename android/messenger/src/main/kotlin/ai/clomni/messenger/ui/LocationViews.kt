package ai.clomni.messenger.ui

import ai.clomni.messenger.R
import ai.clomni.messenger.presentation.Bubble
import ai.clomni.messenger.presentation.ClomniStrings
import ai.clomni.messenger.presentation.ClomniStrings.Key
import ai.clomni.messenger.presentation.ClomniTheme
import ai.clomni.messenger.presentation.LocationAccess
import ai.clomni.messenger.presentation.LocationFinder
import ai.clomni.messenger.presentation.MapPicture
import ai.clomni.messenger.presentation.PhonePosition
import ai.clomni.messenger.presentation.RgbColor
import android.graphics.BitmapFactory
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

/** A position with our server's picture of its surroundings, null until (or unless) there is one. */
internal class MappedPlace(val lat: Double, val lng: Double, val accuracyM: Int?, val picture: ImageBitmap?)

/**
 * The map of the location just sent, as the sheet showed it: its bubble keeps it while the message is on its way and
 * until its own picture is here.
 */
internal val LocalSentPlace = staticCompositionLocalOf<MappedPlace?> { null }

/** What the sheet that sends the location runs on; null where the app declares no location permission, or the panel has it off. */
@Stable
internal class LocationSender(val finder: LocationFinder) {
    var state by mutableStateOf(finder.state)
    var shown by mutableStateOf(false)

    /** What the map shows: the position its picture belongs to, which a better one takes over with its own. */
    var place by mutableStateOf<MappedPlace?>(null)
    var sent by mutableStateOf<MappedPlace?>(null)

    /** Opened by the button under a message that asks for the location, not by the attachment sheet. */
    var asked = false
        private set

    /** The system's permission question is up. */
    var questioned = false

    /** The sheet, after the system's question if it has to be asked. */
    var begin: () -> Unit = {}

    /** «Məkanım» in the attachment sheet. */
    val pick = { open(asked = false) }

    /** «Məkanımı göndər» under a message. */
    val answer = { open(asked = true) }

    private fun open(asked: Boolean) {
        if (shown || questioned) return
        this.asked = asked
        begin()
    }

    fun show() {
        shown = true
        finder.start()
    }

    fun dismiss() {
        shown = false
        finder.stop()
        place = null
    }
}

/**
 * «Məkanım» in the attachment sheet, and «Məkanımı göndər» under a message that asks (SDK 1.0.8): [enabled] is the panel's
 * switch. Nothing is asked of the phone until one is tapped, and nothing after the sheet is closed.
 */
@Composable
internal fun rememberLocationSender(enabled: Boolean): LocationSender? {
    val context = LocalContext.current
    if (LocalInspectionMode.current || !enabled) return null
    val declared = remember { PhoneLocation.declared(context) }
    if (declared.isEmpty()) return null
    val activity = remember(context) { context.activity() }
    val sender = remember {
        LocationSender(
            LocationFinder(
                PhoneLocation(context.applicationContext),
                access = { PhoneLocation.access(activity, context, declared) },
                scheduler = VoiceAudio.scheduler,
                now = System::currentTimeMillis,
            ),
        )
    }
    // Refused, the sheet opens all the same and says how to allow it.
    val question = rememberResultLauncher(ActivityResultContracts.RequestMultiplePermissions()) {
        sender.questioned = false
        sender.show()
    }
    sender.begin = {
        if (question != null && PhoneLocation.access(activity, context, declared) == LocationAccess.UNDECIDED) {
            PhoneLocation.markAsked(context)
            sender.questioned = true
            question.launch(declared.toTypedArray())
        } else {
            sender.show()
        }
    }
    DisposableEffect(sender) {
        sender.finder.onChange = { sender.state = sender.finder.state }
        // In the background nothing is looked for; back from the settings, it looks again.
        val lifecycle = (activity as? LifecycleOwner)?.lifecycle
        val watch = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) sender.finder.pause() else if (event == Lifecycle.Event.ON_START && sender.shown) sender.finder.resume()
        }
        lifecycle?.addObserver(watch)
        onDispose {
            lifecycle?.removeObserver(watch)
            sender.finder.stop()
            sender.finder.onChange = null
        }
    }
    return sender
}

/** The sheet while it is open. [picture] asks our server for the map around a position, and returns what drops the request. */
@Composable
internal fun LocationSheet(
    sender: LocationSender,
    strings: ClomniStrings,
    theme: ClomniTheme,
    picture: (PhonePosition, (ByteArray?) -> Unit) -> () -> Unit,
    send: (PhonePosition) -> Unit,
) {
    if (!sender.shown) return
    val context = LocalContext.current
    val position = (sender.state as? LocationFinder.State.Found)?.position
    val ask by rememberUpdatedState(picture)
    LaunchedEffect(position?.lat, position?.lng) {
        position ?: return@LaunchedEffect
        val accuracy = position.accuracyM?.let(Math::round)
        if (sender.place?.picture == null) sender.place = MappedPlace(position.lat, position.lng, accuracy, null)
        val bytes = suspendCancellableCoroutine { waiting ->
            val drop = ask(position) { if (waiting.isActive) waiting.resume(it) }
            waiting.invokeOnCancellation { drop() }
        }
        val map = bytes?.let { withContext(Dispatchers.Default) { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() } }
        sender.place = MappedPlace(position.lat, position.lng, accuracy, map)
    }
    BottomSheet(theme, sender::dismiss) { close ->
        LocationSheetContent(
            sender.state,
            sender.place,
            strings,
            theme,
            send = { found ->
                val mapped = sender.place?.takeIf { it.lat == found.lat && it.lng == found.lng }
                close {
                    sender.sent = mapped
                    send(found)
                }
            },
            again = sender.finder::start,
            settings = {
                if (sender.state == LocationFinder.State.Off) PhoneLocation.openLocationSettings(context) else VoiceAudio.openSettings(context)
            },
        )
    }
}

/**
 * «Məkanınız»: the map (230 high, corners 16) with the pin and the circle of the phone's accuracy, the accuracy in
 * words, and the brand's «Məkanı göndər», which works as soon as there is a position and never waits for the picture.
 * Looking, the map's place holds the indicator; with nothing to show it says why, and the button is the way out.
 */
@Composable
internal fun LocationSheetContent(
    state: LocationFinder.State,
    place: MappedPlace?,
    strings: ClomniStrings,
    theme: ClomniTheme,
    send: (PhonePosition) -> Unit,
    again: () -> Unit,
    settings: () -> Unit,
) {
    val found = state as? LocationFinder.State.Found
    // It scrolls only where it does not fit (landscape, a very large font); elsewhere a drag anywhere closes the sheet.
    val scroll = rememberScrollState()
    Column(
        Modifier.fillMaxWidth().verticalScroll(scroll, enabled = scroll.maxValue > 0).padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 12.dp),
    ) {
        BasicText(
            strings[Key.LOCATION_TITLE],
            Modifier.semantics { heading() },
            style = clomniText(20f, theme.colors.textPrimary, FontWeight.Bold),
        )
        Spacer(Modifier.height(12.dp))
        val box = Modifier.fillMaxWidth().height(MAP_HEIGHT).clip(RoundedCornerShape(16.dp))
        if (found != null) {
            val shown = place ?: MappedPlace(found.position.lat, found.position.lng, found.position.accuracyM?.let(Math::round), null)
            PlaceMap(shown.lat, shown.accuracyM, shown.picture?.let { remember(it) { BitmapPainter(it) } }, theme, box)
        } else {
            val reason = when (state) {
                LocationFinder.State.Denied -> strings[Key.LOCATION_DENIED]
                LocationFinder.State.Off -> strings[Key.LOCATION_OFF]
                LocationFinder.State.Failed -> strings[Key.LOCATION_FAILED]
                else -> null
            }
            Column(
                box.background(theme.colors.surface.color).padding(horizontal = 24.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (reason == null) Spinner(theme.colors.primary, "") else Icon(R.drawable.clomni_ic_location, theme.colors.textSecondary, 32.dp)
                BasicText(
                    reason ?: strings[Key.LOCATION_FINDING],
                    style = clomniText(15f, if (reason == null) theme.colors.textSecondary else theme.colors.textPrimary).copy(textAlign = TextAlign.Center),
                )
            }
        }
        if (found != null) {
            Spacer(Modifier.height(10.dp))
            val accuracy = found.position.accuracyM?.let(Math::round)
            val line = if (found.rough) strings[Key.LOCATION_ROUGH] else accuracy?.let { strings.format(Key.LOCATION_ACCURACY, it) }
            if (line != null) {
                BasicText(
                    line,
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    style = clomniText(14f, theme.colors.textSecondary),
                )
            }
            if (found.rough) {
                val label = strings[Key.LOCATION_AGAIN]
                // Starts where the line above does, and is a whole 48 target.
                Box(Modifier.height(ClomniTheme.Size.touchTarget.dp).button(label, RoundedCornerShape(12.dp), onClick = again), Alignment.CenterStart) {
                    BasicText(label, style = clomniText(15f, theme.colors.primaryText, FontWeight.SemiBold))
                }
            }
        }
        Spacer(Modifier.height(if (found?.rough == true) 4.dp else 14.dp))
        when (state) {
            LocationFinder.State.Denied, LocationFinder.State.Off -> PillButton(strings[Key.VOICE_OPEN_SETTINGS], theme, settings)
            LocationFinder.State.Failed -> PillButton(strings[Key.LOCATION_AGAIN], theme, again)
            else -> PillButton(strings[Key.LOCATION_SEND], theme, found?.let { { send(it.position) } })
        }
    }
}

/** The sheet's button: as wide as the map, 52 high, a pill in the brand's colour; dimmed and dead without [tap]. */
@Composable
private fun PillButton(label: String, theme: ClomniTheme, tap: (() -> Unit)?) {
    val shape = RoundedCornerShape(26.dp)
    Box(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).alpha(if (tap == null) 0.4f else 1f).clip(shape).background(theme.colors.primary.color)
            .then(if (tap != null) Modifier.button(label, shape, onClick = tap) else Modifier.clearAndSetSemantics {})
            .padding(horizontal = 20.dp, vertical = 12.dp),
        Alignment.Center,
    ) {
        BasicText(label, style = clomniText(16f, theme.colors.onPrimary, FontWeight.SemiBold).copy(textAlign = TextAlign.Center))
    }
}

/**
 * A location in the conversation, 236 wide: the map 138 high on top, under it the word and the time in the bubble's
 * colour. A tap opens the phone's maps; held, the menu (reply, copy, delete), as a picture's.
 */
@Composable
internal fun LocationBubble(
    place: Bubble.LocationBody,
    label: String,
    theme: ClomniTheme,
    shape: Shape,
    fill: RgbColor,
    ink: RgbColor,
    longPress: (() -> Unit)?,
    a11y: List<CustomAccessibilityAction>,
    /** Under a quote, inside the bubble the two are in: as wide as it, the map a card of its own. */
    quoting: Boolean,
    meta: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val browser = LocalUriHandler.current
    Column(
        (if (quoting) Modifier.fillMaxWidth() else Modifier).width(236.dp).clip(if (quoting) RoundedCornerShape(ClomniTheme.Radius.card.dp) else shape)
            .background(fill.color)
            .combinedClickable(role = Role.Button, onLongClick = longPress) {
                PhoneLocation.openMap(context, place.lat, place.lng, place.word, browser::openUri)
            }
            .clearAndSetSemantics {
                contentDescription = label
                role = Role.Button
                if (a11y.isNotEmpty()) customActions = a11y
            },
    ) {
        val card = if (quoting) Modifier.padding(horizontal = 2.dp).clip(RoundedCornerShape(ClomniTheme.Radius.card.dp)) else Modifier
        PlaceMap(place.lat, place.accuracyM, messageMap(place), theme, card.fillMaxWidth().height(138.dp))
        Row(
            Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 9.dp, bottom = 9.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            BasicText(
                place.word,
                Modifier.weight(1f),
                style = clomniText(ClomniTheme.FontSize.message, ink),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            meta()
        }
    }
}

/** The message's picture from the server; until it is here, the one its sheet showed. */
@Composable
private fun messageMap(place: Bubble.LocationBody): Painter? {
    val sheet = LocalSentPlace.current?.takeIf { it.lat == place.lat && it.lng == place.lng }?.picture
    val mine = sheet?.let { remember(it) { BitmapPainter(it) } }
    val url = place.mapUrl ?: return mine
    if (LocalInspectionMode.current) return LocalPreviewImages.current[url]?.let { BitmapPainter(it) } ?: mine
    val context = LocalContext.current
    // Whole, whatever the bubble cuts of it: the place is its middle.
    val request = remember(url) { ImageRequest.Builder(context).data(url).size(coil.size.Size.ORIGINAL).build() }
    val loaded = rememberAsyncImagePainter(request, ClomniImages.loader(context))
    return if (loaded.state is AsyncImagePainter.State.Success || mine == null) loaded else mine
}

/**
 * The server's map picture around a place, its middle the box's middle, at its own size or larger; a plain place in the
 * brand's soft tone without one. Over it the accuracy circle (when it would show around the pin), the pin with its tip
 * on the place, and whose map it is. Dark, a 20% black veil over the picture.
 */
@Composable
internal fun PlaceMap(lat: Double, accuracyM: Int?, picture: Painter?, theme: ClomniTheme, modifier: Modifier) {
    val brand = theme.colors.primary.color
    val here = picture != null && (picture !is AsyncImagePainter || picture.state is AsyncImagePainter.State.Success)
    Box(modifier.clearAndSetSemantics {}) {
        Canvas(Modifier.matchParentSize()) {
            drawRect(theme.colors.primarySoft.color)
            val scale = MapPicture.scale(size.width / density, size.height / density)
            if (picture != null) {
                val whole = Size(MapPicture.WIDTH * scale * density, MapPicture.HEIGHT * scale * density)
                clipRect {
                    translate(center.x - whole.width / 2, center.y - whole.height / 2) { with(picture) { draw(whole) } }
                    if (here && theme.isDark) drawRect(Color.Black.copy(alpha = 0.2f))
                }
            }
            MapPicture.circle(lat, accuracyM, scale)?.let { radius ->
                clipRect {
                    drawCircle(brand.copy(alpha = 0.18f), radius.dp.toPx(), center)
                    drawCircle(brand.copy(alpha = 0.55f), radius.dp.toPx(), center, style = Stroke(1.dp.toPx()))
                }
            }
            drawPin(brand, center)
        }
        if (here) {
            // The map data's licence asks for it: it stays readable whatever the theme, and its size is not the user's.
            val size = with(LocalDensity.current) { 9.dp.toSp() }
            BasicText(
                "© OpenStreetMap",
                Modifier.align(Alignment.BottomEnd).padding(5.dp).clip(RoundedCornerShape(4.dp)).background(Color.White.copy(alpha = 0.78f))
                    .padding(horizontal = 4.dp, vertical = 1.dp),
                style = clomniText(9f, MAP_INK).copy(fontSize = size, lineHeight = size * 1.3f),
                maxLines = 1,
            )
        }
    }
}

/**
 * A quoted location's map: the same picture at half its size, so the streets around still show in a box this small, and
 * a small pin. Too small for words: whose map it is stands on the message it leads to.
 */
@Composable
internal fun PlaceThumb(place: Bubble.LocationBody, theme: ClomniTheme, modifier: Modifier) {
    val picture = messageMap(place)
    val here = picture != null && (picture !is AsyncImagePainter || picture.state is AsyncImagePainter.State.Success)
    Canvas(modifier.clipToBounds()) {
        drawRect(theme.colors.primarySoft.color)
        // The pin stands in the middle of the box: its tip, and the place, a little under it.
        val tip = center + Offset(0f, 9.dp.toPx())
        if (picture != null) {
            val scale = maxOf(0.5f, 2 * tip.y / density / MapPicture.HEIGHT)
            val whole = Size((MapPicture.WIDTH * scale).dp.toPx(), (MapPicture.HEIGHT * scale).dp.toPx())
            translate(tip.x - whole.width / 2, tip.y - whole.height / 2) { with(picture) { draw(whole) } }
            if (here && theme.isDark) drawRect(Color.Black.copy(alpha = 0.2f))
        }
        drawPin(theme.colors.primary.color, tip, 0.5f)
    }
}

/** A drop 28 wide and 40 high (times [scale]) in the brand's colour, its edge and the dot in it white, its [tip] on the place. */
private fun DrawScope.drawPin(brand: Color, tip: Offset, scale: Float = 1f) {
    // The outline of location_on (Material Icons, Apache License 2.0), 14 x 20 units of 2 dp, its tip at 0, 0.
    val unit = 2.dp.toPx() * scale
    val pin = Path().apply {
        moveTo(0f, -20f * unit)
        cubicTo(-3.87f * unit, -20f * unit, -7f * unit, -16.87f * unit, -7f * unit, -13f * unit)
        cubicTo(-7f * unit, -7.75f * unit, 0f, 0f, 0f, 0f)
        cubicTo(0f, 0f, 7f * unit, -7.75f * unit, 7f * unit, -13f * unit)
        cubicTo(7f * unit, -16.87f * unit, 3.87f * unit, -20f * unit, 0f, -20f * unit)
        close()
    }
    translate(tip.x, tip.y) {
        drawPath(pin, Color.White, style = Stroke(5.dp.toPx() * scale, join = StrokeJoin.Round))
        drawPath(pin, brand)
        drawCircle(Color.White, 5.dp.toPx() * scale, Offset(0f, -13f * unit))
    }
}

private val MAP_HEIGHT = 230.dp
private val MAP_INK = RgbColor.parse("#333333")!!
