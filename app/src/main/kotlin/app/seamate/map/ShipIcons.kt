package app.seamate.map

import android.graphics.*
import app.seamate.core.ship.VesselCategory
import app.seamate.core.ship.VesselCategory.*
import kotlin.math.*

/** The app's own ship shapes, seen from above with the bow up. Each category has its own, so that colour is never the only difference. */
object ShipIcons {
    const val BASE_DP = 32f
    private const val PX = 96
    private const val FIELD = 8

    /** Every icon the map needs, encoded as distance fields so that it can tint and outline them. */
    fun all(): Map<String, Bitmap> = VesselCategory.entries.flatMap { listOf(it.name to field(shape(it)), "${it.name}-still" to field(still())) }.toMap()

    fun shape(c: VesselCategory): Bitmap = draw { hull, cut ->
        when (c) {
            CARGO -> { drawPath(ship(24f, 82f, .24f), hull); for (y in listOf(33f, 48f, 63f)) drawRect(38f, y, 58f, y + 6, cut) }
            TANKER -> { drawPath(ship(28f, 82f, .34f), hull); for (y in listOf(34f, 51f, 68f)) drawCircle(48f, y, 5.5f, cut) }
            PASSENGER -> { drawPath(ship(28f, 82f, .5f), hull); drawRoundRect(43.5f, 34f, 52.5f, 74f, 4f, 4f, cut) }
            FISHING -> { drawPath(ship(34f, 60f, .45f), hull); drawPath(poly(48f, 58f, 60f, 82f, 36f, 82f), cut) }
            TUG -> { drawPath(ship(38f, 56f, .4f), hull); drawRect(41f, 46f, 55f, 60f, cut) }
            PLEASURE -> { drawPath(poly(44f, 10f, 44f, 72f, 20f, 72f), hull); drawPath(poly(52f, 26f, 52f, 72f, 72f, 72f), hull); drawRoundRect(22f, 77f, 72f, 85f, 4f, 4f, hull) }
            HIGH_SPEED -> { drawPath(poly(48f, 8f, 74f, 84f, 48f, 70f, 22f, 84f), hull) }
            OTHER -> drawPath(poly(48f, 14f, 66f, 48f, 48f, 82f, 30f, 48f), hull)
        }
    }

    private fun still() = draw { hull, _ -> drawCircle(48f, 48f, 20f, hull) }

    private fun draw(what: Canvas.(Paint, Paint) -> Unit): Bitmap {
        val b = Bitmap.createBitmap(PX, PX, Bitmap.Config.ARGB_8888)
        Canvas(b).what(Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }, Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) })
        return b
    }

    /** [bow] is the share of the length that narrows to the tip. */
    private fun ship(width: Float, length: Float, bow: Float) = Path().apply {
        val l = 48 - width / 2; val r = 48 + width / 2; val t = 48 - length / 2; val b = 48 + length / 2; val s = t + length * bow
        moveTo(48f, t); quadTo(r, t + length * bow * .45f, r, s); lineTo(r, b - 5); quadTo(r, b, r - 5, b); lineTo(l + 5, b); quadTo(l, b, l, b - 5); lineTo(l, s); quadTo(l, t + length * bow * .45f, 48f, t); close()
    }
    private fun poly(vararg p: Float) = Path().apply { moveTo(p[0], p[1]); for (i in 2 until p.size step 2) lineTo(p[i], p[i + 1]); close() }

    /** MapLibre expects the shape's edge at alpha 191 with an 8 pixel falloff. */
    private fun field(src: Bitmap): Bitmap {
        val a = IntArray(PX * PX).also { src.getPixels(it, 0, PX, 0, 0, PX, PX) }; val out = IntArray(PX * PX)
        for (y in 0 until PX) for (x in 0 until PX) {
            val inside = a[y * PX + x] ushr 24 > 127
            var best = FIELD.toFloat()
            for (dy in -FIELD..FIELD) for (dx in -FIELD..FIELD) {
                val nx = x + dx; val ny = y + dy
                if ((nx in 0 until PX && ny in 0 until PX && a[ny * PX + nx] ushr 24 > 127) != inside) best = min(best, hypot(dx.toFloat(), dy.toFloat()))
            }
            out[y * PX + x] = Color.argb((255 * (.75f - (if (inside) .5f - best else best - .5f) / FIELD)).toInt().coerceIn(0, 255), 255, 255, 255)
        }
        return Bitmap.createBitmap(out, PX, PX, Bitmap.Config.ARGB_8888).apply { density = 160 * PX / BASE_DP.toInt() }
    }
}
