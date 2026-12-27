package app.seamate.data

import app.seamate.core.source.Allowance
import okhttp3.*
import javax.inject.*

/** Counts the calls to services that allow only some. Every request of the app passes through here. */
@Singleton
class Calls @Inject constructor(private val keys: KeyVault, private val settings: Settings) {
    /** Map areas and name searches at Open Waters. */
    val areas = Allowance { if (keys.has(Service.OPEN_WATERS)) 60 else 20 }
    val tracks = Allowance { 12 }
    /** Map areas and searches by IMO number at Pelyr. */
    val pelyr = Allowance { 2 }
    /** Searches that wait for their turn at Pelyr. They go before the map, because someone is waiting for the answer. */
    val pelyrSearches = java.util.concurrent.atomic.AtomicInteger()
    val vesselApiLeft get() = settings.vesselApiLeft

    private fun allowance(url: HttpUrl) = when (url.host) {
        "ais.openwaters.io" -> if (url.encodedPath == "/v1/vessels") areas else if (url.encodedPath.endsWith("/track")) tracks else null
        "api.pelyr.com" -> pelyr.takeIf { url.encodedPath == "/v1/vessels" || url.encodedPath == "/v1/vessels/search" }
        else -> null
    }

    fun counted(request: Request, send: () -> Response): Response {
        val a = allowance(request.url); a?.used()
        // The check of a new key asks for a made-up ship, which costs nothing.
        val search = request.url.host == "api.vesselapi.com" && request.url.queryParameter("filter.idType") == "imo"
        val r = send()
        if (r.code == 429) a?.pause((r.header("Retry-After")?.toLongOrNull() ?: 60) * 1_000)
        // VesselAPI's own number is right even when the key is used elsewhere, too.
        if (request.url.host == "api.vesselapi.com" && r.code != 401) (r.header("X-RateLimit-Remaining")?.toIntOrNull() ?: (vesselApiLeft - 1).takeIf { search })?.let { settings.vesselApiLeft = it }
        return r
    }

    /** Another key has an allowance of its own. */
    fun renewed(s: Service) { if (s == Service.VESSEL_API) settings.vesselApiLeft = Settings.VESSEL_API_MONTHLY }
}
