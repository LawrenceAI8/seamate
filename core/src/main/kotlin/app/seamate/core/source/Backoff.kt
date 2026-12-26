package app.seamate.core.source

import kotlin.random.Random

/** Waits longer after every failure in a row, with some chance so that many phones don't come back at the same moment. */
class Backoff(private val firstMs: Long = 1_000, private val maxMs: Long = 60_000, private val random: Random = Random) {
    private var failures = 0

    fun next(retryAfterMs: Long? = null): Long {
        val full = (firstMs shl failures.coerceAtMost(16)).coerceAtMost(maxMs)
        failures++
        return maxOf(full / 2 + random.nextLong(full / 2 + 1), retryAfterMs ?: 0)
    }
    fun reset() { failures = 0 }
}
