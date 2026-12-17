package ai.clomni.messenger.ui

import ai.clomni.messenger.presentation.ClomniStrings
import ai.clomni.messenger.presentation.ClomniTheme
import ai.clomni.messenger.presentation.Fixture
import ai.clomni.messenger.presentation.HomePresenter
import ai.clomni.messenger.presentation.MessengerSnapshot
import ai.clomni.messenger.protocol.MessengerConfig
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.NightMode
import org.junit.Rule
import org.junit.Test
import java.util.TimeZone

/**
 * Home while the config's season is the New Year (SDK 1.0.8), as it stands with animations off: the garland and the snow
 * on a dark header, on a light one (dark words), on a nearly black one, and in dark mode; the sheet's handle under it.
 */
class NewYearSnapshotTest {
    private val semantics = SemanticsCapture()

    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5,
        theme = "android:Theme.Material.Light.NoActionBar",
        renderExtensions = setOf(semantics),
    )

    private val now = 1_790_850_720_000L
    private val config: MessengerConfig = Fixture.exampleConfig.copy(newYear = true)

    private fun brand(color: String, style: MessengerConfig.HeaderStyle = config.brand.headerStyle) =
        config.copy(brand = config.brand.copy(primaryColor = color, colors = null, headerStyle = style))

    private fun snap(name: String, config: MessengerConfig, dark: Boolean = false, offline: Boolean = false, width: Int? = null) {
        val device = DeviceConfig.PIXEL_5.let { d -> width?.let { d.copy(screenWidth = it) } ?: d }
        paparazzi.unsafeUpdateConfig(deviceConfig = if (dark) device.copy(nightMode = NightMode.NIGHT) else device)
        val theme = ClomniTheme.make(config.brand, dark)
        val home = HomePresenter(ClomniStrings("az", config.strings), TimeZone.getTimeZone("UTC"), now).home(
            MessengerSnapshot(
                config = config,
                configLoad = MessengerSnapshot.Load.LOADED,
                conversations = listOf(Fixture.conversation("conv_1", "126-location-user.json")),
                conversationsLoad = MessengerSnapshot.Load.LOADED,
                userName = "Aysel Məmmədova",
                isOffline = offline,
            ),
        )
        paparazzi.snapshot(name) {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                Box(Modifier.fillMaxSize()) {
                    HomeView(home, theme, MessengerActions())
                    SheetHandle(theme, garland = home.header.newYear, Modifier.align(Alignment.TopCenter))
                }
            }
        }
        semantics.assertTouchTargets(name)
    }

    @Test
    fun darkHeader() = snap("new_year_home", config)

    @Test
    fun lightHeader() = snap("new_year_home_light_header", brand("#FFD84D"))

    @Test
    fun blackHeader() = snap("new_year_home_black_header", brand("#101214", MessengerConfig.HeaderStyle.SOLID))

    @Test
    fun darkMode() = snap("new_year_home_dark", config, dark = true)

    /** "İnternet yoxdur" keeps its place under the logo, which is lower too. */
    @Test
    fun offline() = snap("new_year_home_offline", config, offline = true)
}
