package app.seamate

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.compose.foundation.gestures.animateTo
import androidx.compose.runtime.*
import app.seamate.core.geo.LatLon
import app.seamate.core.map.NearShip
import app.seamate.core.ship.*
import app.seamate.data.*
import app.seamate.data.net.KeyCheck
import app.seamate.ui.map.*
import app.seamate.ui.near.*
import app.seamate.ui.search.*
import app.seamate.ui.ship.*
import app.seamate.ui.*
import app.seamate.ui.settings.*
import app.seamate.ui.theme.SeaTheme
import org.junit.*
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

@RunWith(AndroidJUnit4::class) @Config(application = android.app.Application::class, qualifiers = "w411dp-h891dp")
class ScreensTest {
    @get:Rule val ui = createComposeRule()
    private val ship = Vessel(636026627, LatLon(22.1, -17.5), System.currentTimeMillis() - 300_000, 18.0, 20.0, 23, 0, "EVER GIVEN", 9811000, "A8AB9", 71, 400, 59, 15.8, "BEANR", "01-02 16:00")

    @Test fun `all details, and the missing ones say so`() {
        ui.setContent { SeaTheme { ShipDetails(DetailsState(ship.copy(callsign = null), loading = false), {}, {}) { } } }
        ui.onAllNodesWithText("Liberia", substring = true).onFirst().assertExists()
        for (t in listOf("5 min ago", "33.3 km/h", "Under way using engine", "9811000", "636026627", "400 m long, 59 m wide", "15.8 m", "2 Jan, 16:00 UTC")) ui.onNodeWithText(t, substring = true).assertExists(t)
        ui.onNodeWithText("Not sent").assertExists()
    }

    @Test fun `an unconfirmed number is marked`() {
        ui.setContent { SeaTheme { ShipDetails(DetailsState(Vessel(636026627, imo = 9811000, imoSure = false), loading = false, failed = true), {}, {}) { } } }
        ui.onNodeWithText("9811000, unconfirmed").assertExists(); ui.onNodeWithText("Try again").assertExists(); ui.onNodeWithText("No position is known", substring = true).assertExists(); ui.onNodeWithText("Show on map").assertDoesNotExist()
    }

    @Test fun `search results and the way to a key`() {
        var chosen: Vessel? = null; var keys = 0
        ui.setContent { SeaTheme { SearchContent("X", SearchState(listOf(ship), title = "No data yet for IMO 9074729", text = "Why", keyHelps = true), {}, {}, {}, { keys++ }) { chosen = it } } }
        ui.onNodeWithText("No data yet for IMO 9074729").assertIsDisplayed(); ui.onNodeWithText("EVER GIVEN", substring = true).performClick(); assertEquals(ship, chosen); ui.onNodeWithText("Add a free key").performClick(); assertEquals(1, keys)
    }

    @Test fun `a refused key is explained and not stored`() {
        var stored = 0
        ui.setContent { SeaTheme { KeyDialog(Service.PELYR, false, { KeyCheck.REFUSED }, { stored++ }, {}) {} } }
        ui.onNodeWithText("Save key").performClick(); ui.onNodeWithText("Paste your key first.").assertExists()
        ui.onNode(hasSetTextAction()).performTextInput("made-up-value-for-this-test"); ui.onNodeWithText("Save key").performClick()
        ui.onNodeWithText("Pelyr didn't accept this key", substring = true).assertExists(); assertEquals(0, stored)
    }

    @Test fun `without a location there is a way to allow it, and no list`() {
        var asked = 0; ui.setContent { SeaTheme { NearContent(false, false, NearState(), null, {}, { asked++ }) {} } }
        ui.onNodeWithText("Use my location").performClick(); assertEquals(1, asked)
    }

    @Test fun `ships near me, from the service and from memory`() {
        var s by mutableStateOf(NearState(listOf(NearShip(ship, 3.24, 91.0)))); ui.setContent { SeaTheme { NearContent(true, true, s, null, {}, {}) {} } }
        ui.onNodeWithText("6.0 km E", substring = true).assertIsDisplayed(); ui.onNodeWithText("within 50 km", substring = true).assertIsDisplayed()
        s = s.copy(remembered = true, offline = true); ui.onNodeWithText("Offline.", substring = true).assertIsDisplayed()
        s = NearState(emptyList(), 108); ui.onNodeWithText("No ships within 200 km").assertIsDisplayed()
    }

    @Test fun `the offline banner tells the age`() {
        ui.setContent { SeaTheme { MemoryBanner(true, 1_234, System.currentTimeMillis() - 7_300_000) } }
        ui.onNodeWithText("Offline").assertIsDisplayed(); ui.onNodeWithText("1,234 ships from this phone's memory, the newest from 2 h ago", substring = true).assertIsDisplayed()
    }

    @Test fun `sources are credited, and the owner is named`() {
        ui.setContent { SeaTheme { SettingsContent(SettingsState(setOf(Service.PELYR), pelyrCredits = listOf("Station A"), logoCredits = listOf("Line X: Someone, CC BY-SA 4.0")), {}, {}, {}, {}) {} } }
        for (t in listOf("Not for navigation", "AISHub contributors", "license CC 4.0 BY", "NLOD 2.0", "Station A", "OpenStreetMap contributors", "Wikimedia Commons", "UN/LOCODE", "© 2026 LawrenceAI. All rights reserved.")) ui.onAllNodesWithText(t, substring = true).onFirst().assertExists(t)
        ui.onNodeWithContentDescription("Change the key for Pelyr").assertExists()
        ui.onNodeWithText("Show the authors of the logo files").performScrollTo().performClick(); ui.onNodeWithText("Someone, CC BY-SA 4.0", substring = true).assertExists()
    }

    @Test fun `theme, units and logos can be chosen`() {
        var s by mutableStateOf(SettingsState()); ui.setContent { SeaTheme { SettingsContent(s, {}, { s = s.copy(theme = it) }, { s = s.copy(units = it) }, { s = s.copy(logos = it) }) {} } }
        ui.onNodeWithText("Metric").assertIsSelected(); ui.onNodeWithText("Like the phone").assertIsSelected(); ui.onNodeWithText("Kilometres, km/h and metres").assertExists()
        ui.onNodeWithText("Nautical").performClick(); assertEquals(Units.NAUTICAL, s.units); ui.onNodeWithText("Nautical miles, knots and metres").assertExists()
        ui.onNodeWithText("Dark").performClick(); assertEquals(Theme.DARK, s.theme);
        ui.onNode(hasText("Company logos") and isToggleable()).performClick(); assertEquals(false, s.logos)
    }

    @Test fun `calls left are shown for services in use`() {
        ui.setContent { SeaTheme { SettingsContent(SettingsState(setOf(Service.VESSEL_API), mapOf(Service.OPEN_WATERS to listOf(Left("Map areas", 17, 20, "this minute")), Service.PELYR to listOf(Left("Not used", 2, 2, "this minute")), Service.VESSEL_API to listOf(Left("IMO searches", 0, 150, "this month")))), {}, {}, {}, {}) {} } }
        ui.onNodeWithText("17 of 20 left", substring = true).assertExists(); ui.onNodeWithText("0 of 150 left", substring = true).assertExists(); ui.onNodeWithText("Not used", substring = true).assertDoesNotExist()
    }

    @Test fun `the wide view says what the second service adds`() {
        var s by mutableStateOf(FeedState(world = true, wide = true, second = SecondState())); var n by mutableStateOf<Int?>(0); ui.setContent { SeaTheme { FeedStatus(s, n, 0) } }
        ui.onNodeWithText("World view. Asking Pelyr for more ships").assertExists(); s = s.copy(second = SecondState(false)); ui.onNodeWithText("World view. Pelyr hears no ships here").assertExists()
        n = 312; ui.onNodeWithText("World view with 312 ships from Pelyr").assertExists(); s = s.copy(second = SecondState(false, Trouble.KEY)); ui.onNodeWithText("Your Pelyr key is refused", substring = true).assertExists()
        s = FeedState(world = true, second = null); ui.onNodeWithText("World view. Zoom in for live ships").assertExists()
    }

    @Test fun `all ship types can be switched off and on`() {
        var hidden by mutableStateOf(emptySet<VesselCategory>()); ui.setContent { SeaTheme { ShipTypeList(hidden, {}) { hidden = it } } }
        ui.onNodeWithText("Select all").assertIsNotEnabled(); ui.onNodeWithText("Select none").performClick(); assertEquals(VesselCategory.entries.toSet(), hidden)
        ui.onNodeWithText("Select none").assertIsNotEnabled(); ui.onNodeWithText("Select all").performClick(); assertEquals(emptySet(), hidden)
    }

    @Test fun `the ship card is pulled up for details, and down again`() {
        val sheet = CardState(); var closed = 0; val lists = Lists(androidx.test.core.app.ApplicationProvider.getApplicationContext())
        ui.setContent { SeaTheme { CompositionLocalProvider(LocalLists provides lists) { ShipCard(ship, DetailsState(ship, loading = false), "The track", sheet, {}, { closed++ }); LaunchedEffect(sheet.peek > 0) { if (sheet.peek > 0) sheet.drag.animateTo(Pull.PEEK) } } } }
        ui.waitUntil(5_000) { sheet.drag.settledValue == Pull.PEEK }; ui.waitUntil(5_000) { ui.onAllNodesWithText("BEANR, Antwerpen").fetchSemanticsNodes().isNotEmpty() }; ui.waitUntil(5_000) { ui.onAllNodesWithText("Evergreen Marine").fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithText("Pull up for more", substring = true).assertIsDisplayed(); ui.onNodeWithText("9811000").assertDoesNotExist()
        ui.onNodeWithText("33.3 km/h").performTouchInput { swipeUp(startY = centerY, endY = centerY - 900f) }; ui.waitUntil(5_000) { sheet.drag.settledValue == Pull.FULL }
        ui.onNodeWithText("9811000").performScrollTo().assertIsDisplayed()
        ui.onNodeWithContentDescription("Show less").performClick(); ui.waitUntil(5_000) { sheet.drag.settledValue == Pull.PEEK }; ui.onNodeWithText("9811000").assertDoesNotExist()
        ui.onNodeWithContentDescription("Show all details").performTouchInput { swipeDown(startY = centerY, endY = centerY + 900f) }; ui.waitUntil(5_000) { sheet.drag.settledValue == Pull.CLOSED }
    }

    @Test fun `no logo when logos are switched off`() {
        val lists = Lists(androidx.test.core.app.ApplicationProvider.getApplicationContext())
        ui.setContent { SeaTheme { CompositionLocalProvider(LocalLists provides lists, LocalLogos provides false) { CompanyLine(ship) } } }
        ui.waitForIdle(); ui.onNodeWithText("Evergreen Marine").assertDoesNotExist()
    }
}
