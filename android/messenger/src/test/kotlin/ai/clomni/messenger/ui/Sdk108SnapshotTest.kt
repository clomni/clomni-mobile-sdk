package ai.clomni.messenger.ui

import ai.clomni.messenger.presentation.ChatComposer
import ai.clomni.messenger.presentation.ChatFixture
import ai.clomni.messenger.presentation.ChatPresenter
import ai.clomni.messenger.presentation.ChatSnapshot
import ai.clomni.messenger.presentation.ClomniStrings
import ai.clomni.messenger.presentation.ClomniTheme
import ai.clomni.messenger.presentation.Fixture
import ai.clomni.messenger.presentation.HomePresenter
import ai.clomni.messenger.presentation.MessengerSnapshot
import ai.clomni.messenger.protocol.ClientMessage
import ai.clomni.messenger.protocol.FaqItem
import ai.clomni.messenger.protocol.MessengerConfig
import ai.clomni.messenger.protocol.ProtocolFiles
import ai.clomni.messenger.protocol.ProtocolJson
import ai.clomni.messenger.store.PendingMessage
import ai.clomni.messenger.store.PendingUpload
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.NightMode
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.TimeZone

/**
 * SDK 1.0.8 as Paparazzi draws it: a news item and an FAQ answer in the rich text (a heading, paragraphs, a bullet and
 * a numbered list, pictures, one still loading), the composer with the panel's voice messages off, and a voice message
 * the server refused for it.
 */
class Sdk108SnapshotTest {
    private val semantics = SemanticsCapture()

    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5,
        theme = "android:Theme.Material.Light.NoActionBar",
        renderExtensions = setOf(semantics),
    )

    @get:Rule
    val folder = TemporaryFolder()

    /** 2026-10-01T10:32Z: two minutes after the fixtures' messages. */
    private val now = 1_790_850_720_000L

    private val config: MessengerConfig = Fixture.exampleConfig

    private val wide = "https://sdk.clomni.ai/v1/images/img_Wide498"
    private val tall = "https://cdn.example.com/poster.png"
    private val loading = "https://sdk.clomni.ai/v1/images/img_NotHereYet"

    /** The pictures as the SDK asks for them: ours at 1080 wide, another site's as it is. */
    private val pictures: Map<String, ImageBitmap> by lazy {
        mapOf("$wide?w=1080" to landscape(498, 280), tall to poster(300, 700))
    }

    private val body = """
        ## Yeni zonalar **açıldı**
        Bu həftədən Yasamal və Nərimanovda *40 yeni* parklanma zonası işləyir.
        ![Yeni zonaların xəritəsi](${wide})
        - Yasamal: 22 zona
        - Nərimanov: 18 zona

        ## Necə qoşulum?
        1. Tətbiqi yeniləyin
        2. Xəritədə zonanı seçin
        3. Ödənişi təsdiqləyin
        ![](${tall})
        Ətraflı: [qaydalar](https://example.com/zones)
    """.trimIndent()

    private val news = ProtocolJson().parseNews(ProtocolFiles.read("fixtures/61-news.json"))!!.first().copy(bodyMarkdown = body)

    private val faq = FaqItem(
        "faq_1",
        "Balansı necə artırım?",
        "Balansı **kartla** artırmaq olar.\n![Kartın yeri](${loading})\n1. Profil › Balans\n2. «Artır» düyməsi",
        null,
    )

    private fun state() = MessengerSnapshot(config = config, configLoad = MessengerSnapshot.Load.LOADED, news = listOf(news), faq = listOf(faq))

    private fun presenter(language: String = "az") = HomePresenter(ClomniStrings(language), TimeZone.getTimeZone("UTC"), now)

    private fun snap(name: String, dark: Boolean = false, height: Int? = null, content: @Composable (ClomniTheme) -> Unit) {
        val device = DeviceConfig.PIXEL_5.let { d -> height?.let { d.copy(screenHeight = it) } ?: d }
        paparazzi.unsafeUpdateConfig(deviceConfig = if (dark) device.copy(nightMode = NightMode.NIGHT) else device)
        val theme = ClomniTheme.make(config.brand, dark)
        paparazzi.snapshot(name) {
            CompositionLocalProvider(LocalInspectionMode provides true, LocalPreviewImages provides pictures) { content(theme) }
        }
        semantics.assertTouchTargets(name)
    }

    /** A news item in rich text, on a tall screen so the whole page shows. */
    @Test
    fun newsRichText() {
        val screen = presenter().news(state(), news.id)!!
        snap("news_rich_text", height = 4200) { theme -> NewsView(screen, theme, {}, {}, {}) }
    }

    @Test
    fun newsRichTextDark() {
        val screen = presenter().news(state(), news.id)!!
        snap("news_rich_text_dark", dark = true, height = 4200) { theme -> NewsView(screen, theme, {}, {}, {}) }
    }

    /** An answer with a picture still loading: primary_soft at 16:9. */
    @Test
    fun faqAnswerWithAPicture() {
        val screen = presenter("en").faqItem(state(), faq.id)!!
        snap("faq_answer_picture") { theme -> NewsView(screen, theme, {}, {}, {}) }
    }

    /**
     * The composer, nothing typed: with voice messages on, the microphone; off (the panel's composer.voice), the
     * arrow, dimmed, in the same place; the paper clip stays in the field either way. Then off with text typed.
     */
    @Test
    fun composerVoiceOff() {
        val composer = ChatPresenter(ClomniStrings("az"), TimeZone.getTimeZone("UTC"), now)
            .screen(ChatSnapshot(config = config, load = MessengerSnapshot.Load.LOADED)).composer
        snap("composer_voice_off") { theme ->
            WithVoice {
                Column(Modifier.background(theme.colors.canvas.color).padding(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Composer(composer, theme, "")
                    Composer(composer.copy(voice = false), theme, "")
                    Composer(composer.copy(voice = false), theme, "Salam")
                }
            }
        }
    }

    @Composable
    private fun Composer(composer: ChatComposer, theme: ClomniTheme, text: String) {
        ComposerView(composer, theme, text, {}, false, {}, ChatActions())
    }

    /** A voice message refused while the panel has voice messages off: the reason in red, nothing to tap. */
    @Test
    fun voiceMessageRefused() {
        val recording = folder.newFile("voice.m4a")
        val refused = PendingMessage(
            "conv_5521",
            ClientMessage.Attachment(uploadId = "", durationMs = 7_000, waveform = List(30) { (it * 37) % 100 }),
            null,
            now,
            state = PendingMessage.State.FAILED,
            errorCode = "validation_failed",
            fields = mapOf("voice" to "disabled"),
            upload = PendingUpload("voice.m4a", "audio/mp4", 12_000, "voice.m4a"),
        )
        val screen = ChatPresenter(ClomniStrings("az"), TimeZone.getTimeZone("UTC"), now).screen(
            ChatSnapshot(
                config = config.copy(composer = config.composer.copy(voice = false)),
                conversation = ChatFixture.conversation("open"),
                messages = listOf(ChatFixture.message("02-text-operator-markdown.json", "created_at" to "2026-10-01T10:30:00Z")),
                pending = listOf(refused),
                localFiles = mapOf(refused.id to recording),
                load = MessengerSnapshot.Load.LOADED,
            ),
        )
        snap("chat_voice_disabled") { theme -> WithVoice { ChatScreenView(screen, theme, ChatActions()) } }
    }

    private fun bitmap(width: Int, height: Int, draw: Canvas.(Paint) -> Unit): ImageBitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).draw(Paint(Paint.ANTI_ALIAS_FLAG))
        return bitmap.asImageBitmap()
    }

    /** The size of the report's GIFs (498 x 280): sky, sun, hills. */
    private fun landscape(width: Int, height: Int) = bitmap(width, height) { paint ->
        val w = width.toFloat()
        val h = height.toFloat()
        paint.color = 0xFF7FB8D8.toInt()
        drawRect(0f, 0f, w, h, paint)
        paint.color = 0xFFF2C36B.toInt()
        drawCircle(w * 0.78f, h * 0.3f, h * 0.14f, paint)
        paint.color = 0xFF3E7C59.toInt()
        drawOval(RectF(-w * 0.3f, h * 0.55f, w * 0.6f, h * 1.6f), paint)
        paint.color = 0xFF2F6046.toInt()
        drawOval(RectF(w * 0.35f, h * 0.65f, w * 1.3f, h * 1.7f), paint)
    }

    /** Taller than 1.5 times its width: drawn cut to 1.5. */
    private fun poster(width: Int, height: Int) = bitmap(width, height) { paint ->
        val w = width.toFloat()
        val h = height.toFloat()
        paint.color = 0xFF1F2A44.toInt()
        drawRect(0f, 0f, w, h, paint)
        paint.color = 0xFFE4572E.toInt()
        for (i in 0 until 7) drawRect(w * 0.15f, h * (0.08f + i * 0.13f), w * 0.85f, h * (0.14f + i * 0.13f), paint)
    }
}
