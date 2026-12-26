package app.seamate.core.source

import app.seamate.core.ship.Photo
import java.net.*

/** Photos from Wikimedia Commons. Their pages name the photographer and the licence. */
object Commons {
    /** [address] is a file page or a file address. */
    fun photo(address: String): Photo? {
        val file = Regex("/(?:File:|Special:FilePath/)(.+)$").find(address)?.groupValues?.get(1) ?: return null
        val name = URLDecoder.decode(file.replace("+", "%2B"), "UTF-8").replace(' ', '_')
        val safe = URLEncoder.encode(name, "UTF-8").replace("+", "%20")
        return Photo("https://commons.wikimedia.org/wiki/Special:FilePath/$safe?width=960", "https://commons.wikimedia.org/wiki/File:$safe")
    }
}
