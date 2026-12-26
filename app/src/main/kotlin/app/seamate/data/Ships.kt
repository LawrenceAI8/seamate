package app.seamate.data

import app.seamate.core.geo.Box
import app.seamate.core.ship.*
import app.seamate.core.source.*
import app.seamate.data.net.*
import kotlinx.coroutines.flow.*
import javax.inject.*

/** Everything the app can find out about ships, from the live map, the phone's memory and the services together. */
@Singleton
class Ships @Inject constructor(private val feed: LiveFeed, private val store: ShipStore, private val online: Online, private val wikidata: WikidataRegister, private val calls: Calls, pelyr: PelyrRegister, vesselApi: VesselApiRegister) {
    private val resolver = ImoResolver(store::byImo, listOf(wikidata, pelyr, vesselApi)) { feed.source.vessel(it)?.vessel }

    /** Ships heard in [box] in the last half hour, which is a small area apart from the map. */
    suspend fun around(box: Box): List<Vessel> { feed.fleet.hear(feed.snapshot(box.coarse())).let { store.save(it) }; return feed.fleet.inside(box).filter { it.posMs > System.currentTimeMillis() - LiveFleet.STALE_MS } }
    /** Without a service: what this phone has seen, however old. */
    suspend fun rememberedAround(box: Box): List<Vessel> = (store.inside(box) + feed.fleet.inside(box)).groupBy { it.mmsi }.map { it.value.reduce(Vessel::with) }

    /** Reports about one ship, as they arrive. */
    fun news(mmsi: Int): Flow<Vessel> = feed.heard.mapNotNull { list -> list.lastOrNull { it.mmsi == mmsi } }

    /** Without asking anyone. Null for a ship never heard of. */
    suspend fun known(mmsi: Int): Vessel? { val stored = store.known(listOf(mmsi)).firstOrNull(); val live = feed.fleet[mmsi]; return if (live != null) stored?.with(live) ?: live else stored }

    /** Asks the service. Null when it has never heard this ship. */
    suspend fun details(mmsi: Int): VesselDetails? = feed.source.vessel(mmsi)?.let { it.copy(vessel = feed.learn(known(mmsi)?.with(it.vessel) ?: it.vessel)) }

    /** A free photo with its photographer, or null. A missing photo is never an error. */
    suspend fun photo(d: VesselDetails): Photo? = try {
        (d.particulars?.photo ?: d.vessel.imo?.takeIf { d.vessel.imoSure }?.let { wikidata.photo(it) })?.let { wikidata.credited(it) }?.takeIf { it.credit != null }
    } catch (e: FeedException) { null }

    /** The last 24 hours. Without a connection, the part that was fetched before. */
    suspend fun track(mmsi: Int): List<TrackPoint> = try {
        // Looking at many ships in a row can use up what the service allows in a minute.
        while (calls.tracks.waitMs() > 0) kotlinx.coroutines.delay(calls.tracks.waitMs())
        feed.source.track(mmsi).also { store.saveTrack(mmsi, it) }.ifEmpty { store.track(mmsi) }
    } catch (e: FeedException) { store.track(mmsi).ifEmpty { throw e } }
    suspend fun saveTrack(mmsi: Int, p: TrackPoint) = store.saveTrack(mmsi, listOf(p))

    suspend fun rememberedNames(text: String) = store.byName(text)
    /** Every answer is remembered with its IMO number, so later searches for that number need no register. */
    suspend fun searchNames(text: String): List<Vessel> = feed.source.search(text).also { store.save(it) }
    suspend fun byImoRemembered(imo: Int) = store.byImo(imo)

    /** The answer is remembered, so the same question is never asked twice. */
    suspend fun byImo(imo: Int): ImoAnswer = resolver.find(imo).also { a -> if (a is ImoAnswer.Found) store.save(listOf(a.vessel)) }
}
