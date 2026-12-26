package app.seamate.ui

import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.*
import androidx.compose.ui.unit.dp

/** The app's own line icons, drawn on a 24 unit grid. */
object Icons {
    private fun icon(name: String, vararg paths: String) = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        paths.forEach { addPath(PathParser().parsePathString(it).toNodes(), stroke = SolidColor(Color.Black), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) }
    }.build()
    private fun ring(x: Float, y: Float, r: Float) = "M${x - r},${y}a$r,$r 0 1,0 ${2 * r},0a$r,$r 0 1,0 ${-2 * r},0"

    val Locate = icon("locate", ring(12f, 12f, 6f), "M12,2V6M12,18V22M2,12H6M18,12H22")
    val Legend = icon("legend", ring(12f, 12f, 9f), "M12,11V16", "M12,8V8.01")
    val Search = icon("search", ring(11f, 11f, 6.5f), "M16,16L21,21")
    val Back = icon("back", "M20,12H4M11,5L4,12L11,19")
    val Near = icon("near", "M9,6H21M9,12H21M9,18H21", "M4,6V6.01M4,12V12.01M4,18V18.01")
    val Close = icon("close", "M6,6L18,18M18,6L6,18")
    val Sources = icon("sources", "M4,6A8,3 0 1,0 20,6A8,3 0 1,0 4,6", "M4,6V18A8,3 0 0,0 20,18V6", "M4,12A8,3 0 0,0 20,12")
    val Buoy = icon("buoy", "M9,9H15L18,18H6Z", "M12,9V5", ring(12f, 4f, 1.2f), "M3,21Q6,19 9,21T15,21T21,21")
}
