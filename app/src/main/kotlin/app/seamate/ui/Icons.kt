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
    val Buoy = icon("buoy", "M9,9H15L18,18H6Z", "M12,9V5", ring(12f, 4f, 1.2f), "M3,21Q6,19 9,21T15,21T21,21")
}
