package app.seamate.data.net

import app.seamate.core.geo.Box
import app.seamate.core.ship.*
import app.seamate.core.source.*
import app.seamate.data.*
import kotlinx.coroutines.delay
import kotlinx.serialization.SerializationException
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.*
import retrofit2.http.Query
import javax.inject.*

interface RegistersApi {
    @Headers("Accept: application/sparql-results+json") @GET("https://query.wikidata.org/sparql") suspend fun wikidata(@Query("query") query: String): Response<ResponseBody>
    @GET("https://commons.wikimedia.org/w/api.php?action=query&format=json&prop=imageinfo&iiprop=extmetadata&iiextmetadatafilter=Artist|LicenseShortName") suspend fun credit(@Query("titles") file: String): Response<ResponseBody>
    @GET("https://api.pelyr.com/v1/vessels/search") suspend fun pelyr(@Query("imo") imo: Int): Response<ResponseBody>
    @GET("https://api.pelyr.com/v1/vessels?max=1000") suspend fun pelyrArea(@Query("bbox") bbox: String): Response<ResponseBody>
    @GET("https://api.vesselapi.com/v1/vessel/{imo}?filter.idType=imo") suspend fun vesselApi(@Path("imo") imo: Int): Response<ResponseBody>

    // Questions that only show whether a key works. None of them uses up a monthly allowance.
    @GET("https://ais.openwaters.io/v1/vessels?q=SEAMATE") suspend fun checkOpenWaters(@Header("Authorization") key: String): Response<ResponseBody>
    @GET("https://api.pelyr.com/v1/sources") suspend fun checkPelyr(@Header("Authorization") key: String): Response<ResponseBody>
    @GET("https://api.vesselapi.com/v1/vessel/999999999?filter.idType=mmsi") suspend fun checkVesselApi(@Header("Authorization") key: String): Response<ResponseBody>
}

/** Null when a service has nothing. An answer in an unknown form counts as a failure of the service, never of the app. */
private suspend fun <T> read(call: suspend () -> Response<ResponseBody>, parse: (String) -> T?): T? = ask(call)?.use { body ->
    try { parse(body.string()) } catch (e: SerializationException) { throw FeedException("unexpected answer", cause = e) } catch (e: IllegalArgumentException) { throw FeedException("unexpected answer", cause = e) }
}

@Singleton
class WikidataRegister @Inject constructor(private val api: RegistersApi, private val ships: VesselDataSource) : ImoRegister {
    override val label = "Wikidata"
    override val usable = true
    private val asked = java.util.concurrent.ConcurrentHashMap<Int, java.util.Optional<Wikidata.Entry>>()

    /** Remembered, because a search and the details both want it. */
    private suspend fun entry(imo: Int): Wikidata.Entry? = (asked[imo] ?: java.util.Optional.ofNullable(read({ api.wikidata(Wikidata.query(imo)) }, Wikidata::entry)).also { asked[imo] = it }).orElse(null)

    /**
     * Two ships of three have no MMSI in Wikidata, and some an old one. But the name leads to the ship, too: the position service
     * finds names, and its answers have the IMO number that the ship itself sends.
     */
    override suspend fun find(imo: Int): List<Vessel> {
        val e = entry(imo) ?: return emptyList()
        val named = e.name?.takeIf { it.length >= 2 && !it.startsWith("IMO ") }?.let { n -> try { ships.search(n) } catch (x: FeedException) { emptyList() } }.orEmpty()
        return named.filter { it.imo == imo }.sortedByDescending { it.posMs } + e.mmsis.map { Vessel(it, name = e.name) }
    }
    suspend fun photo(imo: Int): Photo? = entry(imo)?.photo
    suspend fun credited(p: Photo): Photo = p.copy(credit = read({ api.credit(Commons.title(p)) }, Commons::credit))
}

@Singleton
class PelyrRegister @Inject constructor(private val api: RegistersApi, private val keys: KeyVault, private val calls: Calls) : ImoRegister {
    override val label = Service.PELYR.label
    override val usable get() = keys.has(Service.PELYR)
    override suspend fun find(imo: Int): List<Vessel> {
        if (calls.pelyr.pausedMs() > 60_000) throw FeedException("asked to wait", 429, calls.pelyr.pausedMs())
        calls.pelyrSearches.incrementAndGet()
        // The map uses the same two calls a minute.
        return try { calls.pelyr.turn(); read({ api.pelyr(imo) }, Pelyr::found).orEmpty() } finally { calls.pelyrSearches.decrementAndGet() }
    }
}

/** All ships that Pelyr hears in an area, for users with a free key. It has stations that the main service lacks. */
@Singleton
class PelyrArea @Inject constructor(private val api: RegistersApi, private val keys: KeyVault, private val calls: Calls) : AreaSource {
    override val name = Service.PELYR.label
    override val usable get() = keys.has(Service.PELYR)
    override val areaKm2 = Pelyr.WIDE_KM2
    override suspend fun ready() { do { while (calls.pelyrSearches.get() > 0) delay(500); calls.pelyr.turn() } while (calls.pelyrSearches.get() > 0) }
    override suspend fun area(box: Box): List<Vessel> = read({ api.pelyrArea("%.4f,%.4f,%.4f,%.4f".format(java.util.Locale.ROOT, box.west, box.south, box.east, box.north)) }, Pelyr::area).orEmpty()
}

@Singleton
class VesselApiRegister @Inject constructor(private val api: RegistersApi, private val keys: KeyVault) : ImoRegister {
    override val label = Service.VESSEL_API.label
    override val usable get() = keys.has(Service.VESSEL_API)
    override suspend fun find(imo: Int): List<Vessel> = listOfNotNull(read({ api.vesselApi(imo) }, VesselApi::vessel))
}

enum class KeyCheck { WORKS, REFUSED, /** The service gave no clear answer, so the key is stored without a check. */ UNKNOWN }

@Singleton
class KeyChecker @Inject constructor(private val api: RegistersApi) {
    suspend fun check(s: Service, key: String): KeyCheck = try {
        ask { "Bearer $key".let { when (s) { Service.OPEN_WATERS -> api.checkOpenWaters(it); Service.PELYR -> api.checkPelyr(it); Service.VESSEL_API -> api.checkVesselApi(it) } } }?.close()
        KeyCheck.WORKS
    } catch (e: FeedException) { if (e.status == 401 || e.status == 403) KeyCheck.REFUSED else KeyCheck.UNKNOWN }
}
