package app.seamate.core.source

import app.seamate.core.ship.*

/** A register that can turn an IMO number into the MMSI that ships send. */
interface ImoRegister {
    val label: String
    /** False when it needs a key that isn't there. */
    val usable: Boolean
    /** Ships that carry [imo] according to this register, the likeliest first. Fails with [FeedException]. */
    suspend fun find(imo: Int): List<Vessel>
}

sealed interface ImoAnswer {
    /** [confirmed]: the ship itself sends this number, or two registers agree. */
    data class Found(val vessel: Vessel, val confirmed: Boolean, val by: String) : ImoAnswer
    /** [failed]: registers that couldn't answer. [unused]: those without a key. */
    data class Nothing(val failed: List<Pair<String, FeedException>>, val unused: List<String>) : ImoAnswer
}

/**
 * Finds a ship by its IMO number. Free position services refuse that question, so it is answered in steps, those without a limit first:
 * ships seen before, then one register after the other. A register can be out of date, because the MMSI changes with the flag.
 * So each answer is compared with what the ship itself sends.
 */
class ImoResolver(private val seen: suspend (Int) -> Vessel?, private val registers: List<ImoRegister>, private val ask: suspend (mmsi: Int) -> Vessel?) {
    suspend fun find(imo: Int): ImoAnswer {
        val before = seen(imo)
        if (before?.imoSure == true) return ImoAnswer.Found(before, true, "ships seen before")
        val votes = LinkedHashMap<Int, MutableList<Pair<String, Vessel>>>(); val denied = HashSet<Int>(); val failed = ArrayList<Pair<String, FeedException>>()
        for (r in registers) {
            if (!r.usable) continue
            val answers = try { r.find(imo) } catch (e: FeedException) { failed += r.label to e; continue }
            for (v in answers.take(4)) {
                if (v.mmsi in denied) continue
                val known = votes[v.mmsi]
                if (known != null) { known += r.label to v; return ImoAnswer.Found(known.map { it.second }.reduce(Vessel::with).copy(imo = imo, imoSure = true), true, known.joinToString(" and ") { it.first }) }
                // Without this check the answer is only a register's word, so a failure here just leaves it unconfirmed.
                val sent = try { ask(v.mmsi) } catch (e: FeedException) { null }
                if (sent?.imo == imo) return ImoAnswer.Found(v.with(sent).copy(imoSure = true), true, r.label)
                if (sent?.imo != null) { denied += v.mmsi; continue } // This MMSI belongs to another ship now.
                votes[v.mmsi] = mutableListOf(r.label to (sent?.let(v::with) ?: v))
            }
        }
        val best = votes.values.flatten().maxByOrNull { it.second.posMs }
        return when {
            best != null -> ImoAnswer.Found(best.second.copy(imo = imo, imoSure = false), false, best.first)
            before != null -> ImoAnswer.Found(before, false, "ships seen before")
            else -> ImoAnswer.Nothing(failed, registers.filter { !it.usable }.map { it.label })
        }
    }
}
