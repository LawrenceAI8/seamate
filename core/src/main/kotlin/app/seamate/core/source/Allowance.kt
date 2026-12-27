package app.seamate.core.source

import kotlinx.coroutines.delay

/**
 * Counts the calls to a service that allows only [limit] of them in each stretch of [windowMs]. Safe to use from several threads.
 * The counts are the app's own. When the service itself asks for a pause, that counts more.
 */
class Allowance(private val windowMs: Long = 60_000, private val clock: () -> Long = System::currentTimeMillis, private val limit: () -> Int) {
    private val calls = ArrayDeque<Long>()
    private var pausedUntil = 0L

    val total get() = limit()
    @Synchronized fun used() { calls.addLast(clock()) }
    @Synchronized fun pause(ms: Long) { pausedUntil = maxOf(pausedUntil, clock() + ms) }
    @Synchronized fun left(): Int { tidy(); return if (pausedMs() > 0) 0 else (limit() - calls.size).coerceAtLeast(0) }
    /** How long the service wants no calls at all, or 0. */
    @Synchronized fun pausedMs(): Long = (pausedUntil - clock()).coerceAtLeast(0)
    /** How long to wait until a call is allowed, or 0. */
    @Synchronized fun waitMs(): Long { tidy(); return maxOf(pausedMs(), if (calls.size < limit()) 0 else calls[calls.size - limit()] + windowMs - clock()) }

    /** Waits until a call is allowed. */
    suspend fun turn() { while (true) { val ms = waitMs(); if (ms <= 0) return; delay(ms) } }

    private fun tidy() { val old = clock() - windowMs; while (calls.isNotEmpty() && calls.first() <= old) calls.removeFirst() }
}
