package app.seamate.core.ship

/** Port names for the UN/LOCODE port codes that crews enter as their destination. */
class Ports(lines: Sequence<String>) {
    private val names: Map<String, String> = lines.filter { it.length > 5 }.associate { it.take(5) to it.drop(5) }

    fun name(code: String): String? = names[code]

    /** Adds the name to every port code: "NLRTM" becomes "NLRTM, Rotterdam", and "DE HAM>NL RTM" becomes "DEHAM, Hamburg > NLRTM, Rotterdam". */
    fun readable(destination: String): String {
        val text = tidy(destination) ?: return destination
        val parts = text.split(ARROW).map { it.trim(' ', '-', '=', '.', ',') }
        val read = parts.map { p -> p.uppercase().replace(GAP, "").takeIf { p.length <= 6 }?.let { code -> names[code]?.let { "$code, $it" } } }
        if (read.all { it == null }) return text
        return parts.indices.filter { parts[it].isNotEmpty() }.joinToString(" > ") { read[it] ?: parts[it] }
    }

    companion object {
        private val ARROW = Regex("\\s*(?:[-=]*>+|/)\\s*")
        private val GAP = Regex("[ -]")
        /** AIS fills unused letters with "@", and what follows is left over from an older text. Null when nothing is left. */
        fun tidy(sent: String?): String? = sent?.substringBefore('@')?.trim()?.takeIf { t -> t.any(Char::isLetterOrDigit) }
    }
}
