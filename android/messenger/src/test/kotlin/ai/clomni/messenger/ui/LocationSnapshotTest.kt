package ai.clomni.messenger.ui

import ai.clomni.messenger.presentation.ChatFixture
import ai.clomni.messenger.presentation.ChatPresenter
import ai.clomni.messenger.presentation.ChatScreen
import ai.clomni.messenger.presentation.ChatSnapshot
import ai.clomni.messenger.presentation.ClomniStrings
import ai.clomni.messenger.presentation.ClomniTheme
import ai.clomni.messenger.presentation.Fixture
import ai.clomni.messenger.presentation.LocationFinder
import ai.clomni.messenger.presentation.MessengerSnapshot
import ai.clomni.messenger.presentation.PhonePosition
import ai.clomni.messenger.presentation.withoutLocationAsk
import ai.clomni.messenger.protocol.ClientMessage
import ai.clomni.messenger.protocol.Message
import ai.clomni.messenger.protocol.MessengerConfig
import ai.clomni.messenger.store.PendingMessage
import android.graphics.BitmapFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalInspectionMode
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.NightMode
import com.android.resources.ScreenOrientation
import org.junit.Rule
import org.junit.Test
import java.util.TimeZone

/**
 * Sending the location (SDK 1.0.8) as Paparazzi draws it: the row in the attachment sheet, the sheet that asks before
 * it sends in every state, and the message on both sides. The map is a fixed picture of the size the server makes
 * (src/test/resources/openstreetmap-720x432.png, map data from OpenStreetMap contributors, ODbL).
 */
class LocationSnapshotTest {
    private val semantics = SemanticsCapture()

    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5,
        theme = "android:Theme.Material.Light.NoActionBar",
        renderExtensions = setOf(semantics),
    )

    /** 2026-10-01T10:32Z: two minutes after the fixtures' messages. */
    private val now = 1_790_850_720_000L

    private val config: MessengerConfig = Fixture.exampleConfig.let { it.copy(composer = it.composer.copy(location = true)) }

    private val map: ImageBitmap by lazy {
        val bytes = LocationSnapshotTest::class.java.getResourceAsStream("/openstreetmap-720x432.png")!!.use { it.readBytes() }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size).asImageBitmap()
    }

    private val mapUrl = "https://app.clomni.ai/v1/maps/eyJsYXQiOjQwLjM3MjE1fQ"

    private val question = ChatFixture.message(
        "02-text-operator-markdown.json",
        "created_at" to "2026-10-01T10:30:00Z",
        "content" to mapOf("text" to "Salam! Harada olduğunuzu göndərin, kömək edək."),
    )
    private val mine = ChatFixture.message(
        "126-location-user.json",
        "seq" to 30,
        "created_at" to "2026-10-01T10:31:00Z",
        "content" to mapOf("lat" to 40.37215, "lng" to 49.8432, "accuracy_m" to 12, "map_url" to mapUrl),
    )
    private val theirs = ChatFixture.message(
        "127-location-operator.json",
        "seq" to 31,
        "created_at" to "2026-10-01T10:31:30Z",
        "content" to mapOf("lat" to 40.3791, "lng" to 49.8468, "label" to "Skuter dayanacağı, 28 May", "map_url" to mapUrl),
    ).copy(replyTo = null)
    private val answer = ChatFixture.message(
        "02-text-operator-markdown.json",
        "id" to "msg_l128",
        "seq" to 32,
        "created_at" to "2026-10-01T10:32:00Z",
        "content" to mapOf("text" to "Sizi gördüm, ən yaxın skuter bu dayanacaqdadır."),
        "reply_to" to mapOf("id" to mine.id, "sender" to mapOf("type" to "user"), "excerpt" to "Məkan", "kind" to "location"),
    )

    private fun chat(
        vararg messages: Message,
        pending: List<PendingMessage> = emptyList(),
        language: String = "az",
        replyingTo: String? = null,
    ): ChatScreen =
        ChatPresenter(ClomniStrings(language), TimeZone.getTimeZone("UTC"), now).screen(
            ChatSnapshot(
                config = config,
                conversation = ChatFixture.conversation("open", assignee = """{"name":"Leyla","avatar_url":null}"""),
                messages = messages.toList(),
                pending = pending,
                load = MessengerSnapshot.Load.LOADED,
                replyingTo = replyingTo,
            ),
        )

    private fun snap(name: String, dark: Boolean = false, device: DeviceConfig = DeviceConfig.PIXEL_5, content: @Composable (ClomniTheme) -> Unit) {
        paparazzi.unsafeUpdateConfig(deviceConfig = if (dark) device.copy(nightMode = NightMode.NIGHT) else device)
        val theme = ClomniTheme.make(config.brand, dark)
        paparazzi.snapshot(name) {
            CompositionLocalProvider(LocalInspectionMode provides true, LocalPreviewImages provides mapOf(mapUrl to map)) { content(theme) }
        }
        semantics.assertTouchTargets(name)
    }

    /** The conversation behind the scrim, [content] in the sheet over it. */
    @Composable
    private fun OverChat(theme: ClomniTheme, content: @Composable ColumnScope.() -> Unit) {
        Box(Modifier.fillMaxSize()) {
            ChatScreenView(chat(question), theme, ChatActions())
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.32f)))
            SheetSurface(theme, Modifier.align(Alignment.BottomCenter), content = content)
        }
    }

    private fun position(accuracy: Float?) = PhonePosition(40.37215, 49.8432, accuracy, now)

    private fun sheet(
        name: String,
        state: LocationFinder.State,
        dark: Boolean = false,
        language: String = "az",
        picture: ImageBitmap? = map,
        device: DeviceConfig = DeviceConfig.PIXEL_5,
    ) = snap(name, dark, device) { theme ->
        val found = (state as? LocationFinder.State.Found)?.position
        val place = found?.let { MappedPlace(it.lat, it.lng, it.accuracyM?.let(Math::round), picture) }
        OverChat(theme) { LocationSheetContent(state, place, ClomniStrings(language), theme, {}, {}, {}) }
    }

    /** The last row, only where the panel has the switch on and the app declares the permission. */
    @Test
    fun attachmentSheet() {
        val all = ChatActions(pickCamera = {}, pickVideo = {}, pickLocation = {})
        val composer = chat(question).composer
        snap("location_menu") { theme -> OverChat(theme) { AttachmentRows(composer, theme, all) {} } }
        snap("location_menu_off") { theme -> OverChat(theme) { AttachmentRows(composer, theme, ChatActions(pickCamera = {}, pickVideo = {})) {} } }
        snap("location_menu_dark", dark = true) { theme -> OverChat(theme) { AttachmentRows(composer, theme, all) {} } }
    }

    @Test
    fun finding() = sheet("location_finding", LocationFinder.State.Finding)

    @Test
    fun found() {
        sheet("location_found", LocationFinder.State.Found(position(12f), settled = true))
        sheet("location_found_dark", LocationFinder.State.Found(position(40f), settled = false), dark = true)
        sheet("location_found_exact_ru", LocationFinder.State.Found(position(8f), settled = true), language = "ru")
    }

    /** Over 100 metres after 15 seconds: said, with a way to look again; the circle runs past the map. */
    @Test
    fun approximate() = sheet("location_rough", LocationFinder.State.Found(position(140f), settled = true))

    /** Our server gave no picture: the pin on a plain place, and it can still be sent. */
    @Test
    fun withoutAMap() = sheet("location_no_map", LocationFinder.State.Found(position(40f), settled = true), picture = null)

    @Test
    fun noPosition() {
        sheet("location_denied", LocationFinder.State.Denied)
        sheet("location_off", LocationFinder.State.Off, dark = true)
        sheet("location_failed", LocationFinder.State.Failed, language = "en")
    }

    /** On its side a phone has no room for it all: the sheet scrolls. */
    @Test
    fun landscape() = sheet(
        "location_landscape",
        LocationFinder.State.Found(position(40f), settled = true),
        device = DeviceConfig.PIXEL_5.copy(orientation = ScreenOrientation.LANDSCAPE),
    )

    /** The bot or the AI asks (contract R): «Məkanımı göndər» as a quick reply; without a way to send one, the words alone. */
    @Test
    fun asked() {
        val asks = ChatFixture.message("145-location-request.json", "created_at" to "2026-10-01T10:30:00Z")
        snap("location_ask") { theme -> ChatScreenView(chat(asks), theme, ChatActions()) }
        snap("location_ask_dark", dark = true) { theme -> ChatScreenView(chat(asks), theme, ChatActions()) }
        snap("location_ask_ru") { theme -> ChatScreenView(chat(asks, language = "ru"), theme, ChatActions()) }
        snap("location_ask_undeclared") { theme -> ChatScreenView(chat(asks).withoutLocationAsk(), theme, ChatActions()) }
    }

    @Test
    fun inTheConversation() {
        snap("location_chat") { theme -> ChatScreenView(chat(question, mine), theme, ChatActions()) }
        snap("location_chat_both") { theme -> ChatScreenView(chat(question, mine, theirs, answer), theme, ChatActions()) }
        snap("location_chat_both_dark", dark = true) { theme -> ChatScreenView(chat(question, mine, theirs, answer), theme, ChatActions()) }
    }

    /** A location answered, by either side, with a word or with a location, and being answered: its map, small, in the quote. */
    @Test
    fun quoted() {
        val thanks = ChatFixture.message(
            "03-text-user.json",
            "id" to "msg_l129",
            "seq" to 33,
            "created_at" to "2026-10-01T10:33:00Z",
            "content" to mapOf("text" to "Gəlirəm"),
            "reply_to" to mapOf(
                "id" to theirs.id, "sender" to mapOf("type" to "operator", "name" to "Leyla"),
                "excerpt" to "Skuter dayanacağı, 28 May", "kind" to "location",
            ),
        )
        val here = mine.copy(id = "msg_l130", seq = 34, replyTo = thanks.replyTo)
        for (dark in listOf(false, true)) {
            snap(if (dark) "location_quoted_dark" else "location_quoted", dark = dark) { theme ->
                ChatScreenView(chat(mine, theirs, answer, thanks, here, replyingTo = theirs.id), theme, ChatActions())
            }
        }
    }

    /** On its way with the map its sheet showed, then refused while the panel has the location off. */
    @Test
    fun onItsWayAndRefused() {
        val entry = PendingMessage("conv_5521", ClientMessage.Location(40.37215, 49.8432, 12, "2026-10-01T10:32:00Z", false), null, now)
        val refused = entry.copy(
            message = ClientMessage.Location(40.3791, 49.8468, 60, "2026-10-01T10:32:00Z", false),
            state = PendingMessage.State.FAILED,
            errorCode = "validation_failed",
            fields = mapOf("location" to "disabled"),
        )
        snap("location_pending") { theme ->
            CompositionLocalProvider(LocalSentPlace provides MappedPlace(40.37215, 49.8432, 12, map)) {
                ChatScreenView(chat(question, pending = listOf(entry, refused)), theme, ChatActions())
            }
        }
    }
}
