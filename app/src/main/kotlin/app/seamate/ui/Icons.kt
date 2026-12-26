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
    val Types = icon("types", "M4,5H20L14,12.5V19L10,17V12.5Z")
    val Search = icon("search", ring(11f, 11f, 6.5f), "M16,16L21,21")
    val Back = icon("back", "M20,12H4M11,5L4,12L11,19")
    val Near = icon("near", "M9,6H21M9,12H21M9,18H21", "M4,6V6.01M4,12V12.01M4,18V18.01")
    val Close = icon("close", "M6,6L18,18M18,6L6,18")
    val Settings = icon("settings", "M10.14,5.05L10.47,2.32L13.53,2.32L13.86,5.05L15.60,5.76L17.76,4.07L19.93,6.24L18.24,8.40L18.95,10.14L21.68,10.47L21.68,13.53L18.95,13.86L18.24,15.60L19.93,17.76L17.76,19.93L15.60,18.24L13.86,18.95L13.53,21.68L10.47,21.68L10.14,18.95L8.40,18.24L6.24,19.93L4.07,17.76L5.76,15.60L5.05,13.86L2.32,13.53L2.32,10.47L5.05,10.14L5.76,8.40L4.07,6.24L6.24,4.07L8.40,5.76Z", ring(12f, 12f, 3f))
    val Buoy = icon("buoy", "M9,9H15L18,18H6Z", "M12,9V5", ring(12f, 4f, 1.2f), "M3,21Q6,19 9,21T15,21T21,21")
}
