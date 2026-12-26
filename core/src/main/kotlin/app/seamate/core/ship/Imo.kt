package app.seamate.core.ship

/** The number a ship keeps for life. Seven digits, of which the last one checks the others. */
object Imo {
    fun isValid(n: Int): Boolean = n in 1_000_000..9_999_999 && n.toString().let { d -> (0..5).sumOf { d[it].digitToInt() * (7 - it) } % 10 == d[6].digitToInt() }

    /** Accepts "9811000" and "IMO 9811000". Null when it isn't a valid number. */
    fun parse(text: String): Int? = text.trim().uppercase().removePrefix("IMO").trim().takeIf { it.length == 7 && it.all { c -> c in '0'..'9' } }?.toInt()?.takeIf(::isValid)
}
