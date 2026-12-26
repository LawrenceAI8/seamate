package app.seamate

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.seamate.core.geo.LatLon
import app.seamate.core.ship.*
import app.seamate.data.Service
import app.seamate.data.net.KeyCheck
import app.seamate.ui.search.*
import app.seamate.ui.ship.*
import app.seamate.ui.sources.*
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
        ui.setContent { SeaTheme { ShipDetails(DetailsState(ship.copy(callsign = null), loading = false), {}, {}) { _, _ -> } } }
        for (t in listOf("Liberia", "5 min ago", "18.0 kn", "Under way using engine", "9811000", "636026627", "400 m long, 59 m wide", "15.8 m", "2 Jan, 16:00 UTC")) ui.onNodeWithText(t, substring = true).assertExists(t)
        ui.onNodeWithText("Not sent").assertExists()
    }

    @Test fun `an unconfirmed number is marked`() {
        ui.setContent { SeaTheme { ShipDetails(DetailsState(Vessel(636026627, imo = 9811000, imoSure = false), loading = false, failed = true), {}, {}) { _, _ -> } } }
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

    @Test fun `sources are credited`() {
        ui.setContent { SeaTheme { SourcesContent(setOf(Service.PELYR), -1, listOf("Station A"), {}) {} } }
        for (t in listOf("Not for navigation", "AISHub contributors", "license CC 4.0 BY", "NLOD 2.0", "Station A", "OpenStreetMap contributors", "Wikimedia Commons")) ui.onAllNodesWithText(t, substring = true).onFirst().assertExists(t)
        ui.onNodeWithContentDescription("Change the key for Pelyr").assertExists()
    }
}
