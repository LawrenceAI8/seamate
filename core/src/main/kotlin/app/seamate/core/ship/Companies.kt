package app.seamate.core.ship

/** A shipping company whose logo is part of the app. [id] is also the name of the picture. */
data class Company(val id: String, val name: String)

/**
 * Tells which company a ship belongs to, from a list of IMO numbers. Lines are made of the company's ID, its name and its ships,
 * divided by tabs. AIS itself doesn't say who runs a ship.
 */
class Companies(lines: Sequence<String>) {
    private val all = HashMap<String, Company>()
    private val ships = HashMap<Int, Company>()

    init {
        lines.map { it.split('\t') }.filter { it.size == 3 }.forEach { (id, name, numbers) ->
            val c = Company(id, name); all[id] = c
            numbers.split(' ').forEach { n -> n.toIntOrNull()?.let { ships[it] = c } }
        }
    }

    /** Null when it isn't known, or when only an unconfirmed IMO number links them. */
    fun of(v: Vessel): Company? = byName(v) ?: v.imo?.takeIf { v.imoSure }?.let(ships::get)

    /** Some fleets put the company in front of every ship's name. That is newer than any list, because a sold ship gets a new name. */
    private fun byName(v: Vessel): Company? {
        val name = v.name ?: return null; val cargo = v.category == VesselCategory.CARGO
        val id = when {
            cargo && name.startsWith("MSC ") -> "Q869570"
            cargo && (name.startsWith("MAERSK ") || name.endsWith(" MAERSK")) -> "Q446750"
            cargo && name.startsWith("CMA CGM ") -> "Q1023867"
            cargo && name.startsWith("COSCO ") -> "Q2677734"
            // Short words that other ships use as well, so only large ones count.
            cargo && (v.length ?: 0) >= 150 && name.startsWith("ONE ") -> "Q30642747"
            cargo && (v.length ?: 0) >= 150 && name.startsWith("HMM ") -> "Q486923"
            else -> null
        }
        return id?.let(all::get)
    }
}
