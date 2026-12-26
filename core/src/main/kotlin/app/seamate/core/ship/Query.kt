package app.seamate.core.ship

/** What the user is looking for, judged by how it is written. */
sealed interface Query {
    data object Empty : Query
    data class ByImo(val imo: Int) : Query
    data class ByMmsi(val mmsi: Int) : Query
    data class ByName(val name: String) : Query
    /** Can't be a search yet, or never. [why] is shown to the user. */
    data class Unusable(val why: String) : Query

    companion object {
        fun of(text: String): Query {
            val t = text.trim().replace(Regex("\\s+"), " ")
            val number = t.uppercase().removePrefix("IMO").removePrefix("MMSI").trim(' ', ':', '.').replace(" ", "")
            if (t.isEmpty()) return Empty
            if (number.isEmpty() || !number.all { it in '0'..'9' }) return if (t.length < 2) Unusable("Type at least 2 letters of the name.") else ByName(t)
            return when (number.length) {
                7 -> Imo.parse(number)?.let(::ByImo) ?: Unusable("$number isn't a valid IMO number, because its last digit doesn't fit the others. Check it for a typing mistake.")
                9 -> number.toInt().let { if (Mmsi.isVessel(it)) ByMmsi(it) else Unusable("$number isn't the MMSI of a ship. It belongs to another kind of station, or has a typing mistake.") }
                else -> Unusable("An IMO number has 7 digits and an MMSI has 9. This one has ${number.length}.")
            }
        }
    }
}
