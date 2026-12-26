package app.seamate.core.source

import app.seamate.core.ship.Photo
import kotlinx.serialization.json.*
import java.net.*

/** Photos from Wikimedia Commons. Their licences ask for the photographer's name next to the photo. */
object Commons {
    /** [address] is a file page or a file address. */
    fun photo(address: String): Photo? {
        val file = Regex("/(?:File:|Special:FilePath/)(.+)$").find(address)?.groupValues?.get(1) ?: return null
        val safe = URLEncoder.encode(URLDecoder.decode(file.replace("+", "%2B"), "UTF-8").replace(' ', '_'), "UTF-8").replace("+", "%20")
        return Photo("https://commons.wikimedia.org/wiki/Special:FilePath/$safe?width=960", "https://commons.wikimedia.org/wiki/File:$safe")
    }

    /** Name of the file on [p]'s page, for the question about its credit. */
    fun title(p: Photo): String = "File:" + URLDecoder.decode(p.page.substringAfter("/File:"), "UTF-8")

    /** Photographer and licence, like "kees torn, CC BY-SA 2.0". */
    fun credit(body: String): String? {
        val pages = Json.parseToJsonElement(body).jsonObject["query"]?.jsonObject?.get("pages")?.jsonObject ?: return null
        val facts = pages.values.firstOrNull()?.jsonObject?.get("imageinfo")?.jsonArray?.firstOrNull()?.jsonObject?.get("extmetadata")?.jsonObject ?: return null
        fun fact(key: String) = facts[key]?.jsonObject?.str("value")?.replace(Regex("<[^>]*>"), "")?.replace("&amp;", "&")?.replace("&#039;", "'")?.replace("&quot;", "\"")?.replace(Regex("\\s+"), " ")?.trim()?.ifEmpty { null }
        return listOfNotNull(fact("Artist")?.take(80), fact("LicenseShortName")).joinToString(", ").ifEmpty { null }
    }
}
