package app.seamate.core.ship

import java.time.*

/** AIS codes in words. */
object Words {
    private val NAV = listOf("Under way using engine", "At anchor", "Not under command", "Restricted manoeuvrability", "Constrained by draught", "Moored", "Aground", "Engaged in fishing", "Under way sailing")

    fun nav(code: Int?): String? = code?.let(NAV::getOrNull) ?: when (code) { 11 -> "Towing astern"; 12 -> "Pushing ahead or towing alongside"; 14 -> "Emergency beacon active"; else -> null }

    /** AIS sends the arrival without a year. The one that puts it closest to [nowMs] is meant. */
    fun eta(sent: String?, nowMs: Long): Instant? {
        val (month, day, hour, minute) = Regex("(\\d\\d?)-(\\d\\d?) (\\d\\d?):(\\d\\d?)").matchEntire(sent ?: return null)?.destructured?.toList()?.map(String::toInt) ?: return null
        val year = Instant.ofEpochMilli(nowMs).atOffset(ZoneOffset.UTC).year
        return (year - 1..year + 1).mapNotNull { runCatching { LocalDateTime.of(it, month, day, hour, minute).toInstant(ZoneOffset.UTC) }.getOrNull() }
            .minByOrNull { kotlin.math.abs(it.toEpochMilli() - nowMs) }
    }
}
