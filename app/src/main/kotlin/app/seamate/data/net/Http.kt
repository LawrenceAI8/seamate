package app.seamate.data.net

import app.seamate.core.source.FeedException
import kotlinx.coroutines.CancellationException
import retrofit2.*
import java.io.IOException

/** Seconds from a "Retry-After" header, as milliseconds. */
fun retryAfter(header: String?): Long? = header?.toLongOrNull()?.times(1_000)

/** The body of an answer, or a [FeedException] that says why there is none. "Not found" is null, because it is an answer. */
suspend fun <T : Any> ask(call: suspend () -> Response<T>): T? = try {
    val r = call()
    when {
        r.isSuccessful -> r.body()
        r.code() == 404 -> null
        else -> throw FeedException("HTTP ${r.code()} ${r.errorBody()?.string()?.take(200).orEmpty()}", r.code(), retryAfter(r.headers()["Retry-After"]))
    }
} catch (e: CancellationException) { throw e } catch (e: IOException) { throw FeedException("not reachable", cause = e) } catch (e: kotlinx.serialization.SerializationException) { throw FeedException("unexpected answer", cause = e) }
