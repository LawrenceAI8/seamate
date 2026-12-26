package app.seamate.core.ship

/** What kind of ship it is, from the ship type number that the ship itself sends over AIS. */
enum class VesselCategory(val label: String) {
    CARGO("Cargo"), TANKER("Tanker"), PASSENGER("Passenger"), FISHING("Fishing"),
    TUG("Tug and special craft"), PLEASURE("Sailing and pleasure"), HIGH_SPEED("High-speed craft"), OTHER("Other or unknown");

    companion object {
        /** First type number of each run and what it means, for every number from there up to the next entry. */
        val RUNS = listOf(0 to OTHER, 30 to FISHING, 31 to TUG, 33 to OTHER, 36 to PLEASURE, 38 to OTHER, 40 to HIGH_SPEED,
            50 to TUG, 60 to PASSENGER, 70 to CARGO, 80 to TANKER, 90 to OTHER)

        fun of(type: Int?): VesselCategory = if (type == null || type < 0) OTHER else RUNS.last { type >= it.first }.second

        private val SPECIFIC = mapOf(30 to "Fishing vessel", 31 to "Towing vessel", 32 to "Towing vessel, long tow", 33 to "Dredger", 34 to "Diving vessel",
            35 to "Military vessel", 36 to "Sailing vessel", 37 to "Pleasure craft", 50 to "Pilot vessel", 51 to "Search and rescue vessel", 52 to "Tug", 53 to "Port tender",
            54 to "Anti-pollution vessel", 55 to "Law enforcement vessel", 58 to "Medical transport", 59 to "Special craft")

        /** The most exact name for a type number. */
        fun describe(type: Int?): String = SPECIFIC[type] ?: when (of(type)) {
            CARGO -> "Cargo ship"; TANKER -> "Tanker"; PASSENGER -> "Passenger ship"; TUG -> "Special craft"; HIGH_SPEED -> "High-speed craft"
            else -> if (type != null && type in 90..99) "Other type" else "Type not known"
        }
    }
}
