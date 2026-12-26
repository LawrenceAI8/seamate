package app.seamate.data

import android.content.Context
import android.graphics.*
import app.seamate.core.ship.*
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.ConcurrentHashMap
import javax.inject.*
import kotlin.math.pow

/** What comes with the app and costs no requests: port names, and the logos of shipping companies with the ships they belong to. */
@Singleton
class Lists @Inject constructor(@ApplicationContext private val context: Context) {
    private fun <T> read(file: String, how: (Sequence<String>) -> T): T = context.assets.open(file).bufferedReader().useLines(how)
    val ports by lazy { read("ports.txt", ::Ports) }
    val companies by lazy { read("logos/fleet.txt", ::Companies) }
    /** Authors of the logo files whose licence asks for a credit. */
    val logoCredits by lazy { read("logos/credits.txt") { it.filter(String::isNotBlank).toList() } }

    private val seen = ConcurrentHashMap<String, Bitmap>()

    /** For the map. With [night], dark lettering is made light, as companies do themselves on a dark ground. */
    fun logo(id: String, night: Boolean): Bitmap? = seen["$id $night"] ?: load(id)?.also { if (night) lighten(it); it.density = DENSITY; seen["$id $night"] = it }

    private fun load(id: String): Bitmap? = runCatching { context.assets.open("logos/$id.webp").use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inMutable = true; inPreferredConfig = Bitmap.Config.ARGB_8888 }) } }.getOrNull()

    companion object {
        /** Tells the map how large a logo is: at most 58 by 18 dp. */
        private const val DENSITY = 600
        private const val ENOUGH = .18

        private val linear = DoubleArray(256) { val v = it / 255.0; if (v <= .04045) v / 12.92 else ((v + .055) / 1.055).pow(2.4) }
        private fun level(v: Double) = ((if (v <= .0031308) v * 12.92 else 1.055 * v.pow(1 / 2.4) - .055) * 255).toInt().coerceIn(0, 255)

        /** Colours get brighter in their own hue until they stand out from the dark map. What is almost black or navy turns nearly white. */
        internal fun lighten(b: Bitmap) {
            val px = IntArray(b.width * b.height); b.getPixels(px, 0, b.width, 0, 0, b.width, b.height)
            // A logo in a box of its own is readable anywhere.
            if (px.sumOf { (it ushr 24).toLong() } > px.size * 230L) return
            for (i in px.indices) {
                val p = px[i]; if (p ushr 24 == 0) continue
                val r = linear[p shr 16 and 255]; val g = linear[p shr 8 and 255]; val bl = linear[p and 255]
                val light = .2126 * r + .7152 * g + .0722 * bl
                if (light >= ENOUGH) continue
                val k = minOf(ENOUGH / maxOf(light, .001), 1 / maxOf(r, g, bl, .001)).coerceAtLeast(1.0)
                val still = ((ENOUGH - light * k) / (1 - light * k)).coerceIn(0.0, 1.0); val dark = ((.085 - light) / .05).coerceIn(0.0, 1.0); val t = still + (.82 - still) * dark
                fun mix(v: Double) = level(v * k + (1 - v * k) * t)
                px[i] = (p and 0xFF000000.toInt()) or (mix(r) shl 16) or (mix(g) shl 8) or mix(bl)
            }
            b.setPixels(px, 0, b.width, 0, 0, b.width, b.height)
        }
    }
}
