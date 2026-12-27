package app.seamate

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.seamate.core.ship.Units
import app.seamate.data.*
import app.seamate.data.net.*
import kotlinx.coroutines.*
import okhttp3.*
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.*

@RunWith(AndroidJUnit4::class) @Config(application = Application::class)
class CallsTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val settings = Settings(app); private val calls = Calls(KeyVault(app), settings)
    private fun call(url: String, code: Int = 200, vararg headers: String) = Request.Builder().url(url).build().let { r -> calls.counted(r) { Response.Builder().request(r).protocol(Protocol.HTTP_1_1).code(code).message("").headers(Headers.headersOf(*headers)).build() } }

    @Test fun `each call counts for its own service`() {
        call("https://ais.openwaters.io/v1/vessels?bbox=1,2,3,4&max_age=30m"); call("https://ais.openwaters.io/v1/vessels?q=ANNA"); call("https://ais.openwaters.io/v1/vessels/636026627/track"); call("https://api.pelyr.com/v1/vessels/search?imo=9811000")
        call("https://ais.openwaters.io/v1/vessels/636026627"); call("https://ais.openwaters.io/v1/vessels/tiles/3/4/2.mvt"); call("https://tiles.openfreemap.org/styles/dark"); call("https://api.pelyr.com/v1/sources")
        assertEquals(18, calls.areas.left()); assertEquals(11, calls.tracks.left()); assertEquals(1, calls.pelyr.left()); call("https://api.pelyr.com/v1/vessels?max=1000&bbox=1,2,3,4"); assertEquals(0, calls.pelyr.left()); assertEquals(150, calls.vesselApiLeft)
    }

    @Test fun `a search goes before the map`() = kotlinx.coroutines.runBlocking {
        val api = retrofit2.Retrofit.Builder().baseUrl("https://localhost/").build().create(RegistersApi::class.java)
        calls.pelyrSearches.incrementAndGet(); val map = async { PelyrArea(api, KeyVault(app), calls).ready() }
        delay(700); assertTrue(map.isActive); calls.pelyrSearches.decrementAndGet(); withTimeout(2_000) { map.await() }
    }

    @Test fun `a request to wait leaves nothing`() { call("https://ais.openwaters.io/v1/vessels/1/track", 429, "Retry-After", "90"); assertEquals(0, calls.tracks.left()); assertTrue(calls.tracks.waitMs() in 80_000..90_000); assertEquals(20, calls.areas.left()) }

    @Test fun `VesselAPI's own number wins over the count`() {
        call("https://api.vesselapi.com/v1/vessel/9811000?filter.idType=imo"); assertEquals(149, calls.vesselApiLeft)
        call("https://api.vesselapi.com/v1/vessel/999999999?filter.idType=mmsi", 404); assertEquals(149, calls.vesselApiLeft); call("https://api.vesselapi.com/v1/vessel/9811000?filter.idType=imo", 200, "X-RateLimit-Remaining", "42"); assertEquals(42, calls.vesselApiLeft)
        assertEquals(42, Settings(app).vesselApiLeft, "kept between starts"); calls.renewed(Service.VESSEL_API); assertEquals(150, calls.vesselApiLeft)
    }

    @Test fun `choices are kept between starts`() {
        assertEquals(Units.METRIC, settings.units.now.value); assertEquals(Theme.SYSTEM, settings.theme.now.value); assertTrue(settings.logos.now.value)
        settings.units.set(Units.IMPERIAL); settings.theme.set(Theme.DARK); settings.logos.set(false)
        Settings(app).let { assertEquals(Units.IMPERIAL, it.units.now.value); assertEquals(Theme.DARK, it.theme.now.value); assertFalse(it.logos.now.value) }
    }
}
