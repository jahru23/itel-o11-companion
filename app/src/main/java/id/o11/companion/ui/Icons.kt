package id.o11.companion.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * Line icons (2 px stroke, round caps/joins) redrawn from the design system.
 * Kept as ImageVectors instead of pulling the huge material-icons-extended.
 */
object O11Icons {
    private fun line(name: String, pathData: String, strokeWidth: Float = 2f): ImageVector {
        val nodes = PathParser().parsePathString(pathData).toNodes()
        return ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).addPath(
            pathData = nodes,
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = strokeWidth,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ).build()
    }

    private fun filled(name: String, pathData: String): ImageVector {
        val nodes = PathParser().parsePathString(pathData).toNodes()
        return ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).addPath(
            pathData = nodes,
            fill = SolidColor(Color.Black),
        ).build()
    }

    private const val HEART = "M12 20 C5 15 3 10.5 5.5 7.5 C7.5 5 11 5.8 12 8.5 C13 5.8 16.5 5 18.5 7.5 C21 10.5 19 15 12 20 Z"

    val Home = line("Home", "M3 11 L12 3 L21 11 V20 H15 V14 H9 V20 H3 Z")
    val Watch = line("Watch", "M8.5 6 H15.5 A2 2 0 0 1 17.5 8 V16 A2 2 0 0 1 15.5 18 H8.5 A2 2 0 0 1 6.5 16 V8 A2 2 0 0 1 8.5 6 Z M9 6 L9.6 2.5 H14.4 L15 6 M9 18 L9.6 21.5 H14.4 L15 18")
    val Heart = line("Heart", HEART)
    val HeartFilled = filled("HeartFilled", HEART)
    val Bell = line("Bell", "M6 17 H18 L16 14 V10 C16 6.7 14.2 4 12 4 C9.8 4 8 6.7 8 10 V14 Z M10 20 C10.6 21.2 13.4 21.2 14 20")
    val Sliders = line("Sliders", "M4 6 H20 M4 12 H20 M4 18 H20 M8 4 V8 M15 10 V14 M11 16 V20")
    val Activity = line("Activity", "M2 12 H6 L9 5 L13 19 L16 12 H22")
    val Drop = line("Drop", "M12 3 C8 8 5 11 5 15 A7 7 0 0 0 19 15 C19 11 16 8 12 3 Z")
    val Moon = line("Moon", "M20 14.5 A8 8 0 1 1 9.5 4 A6.5 6.5 0 0 0 20 14.5 Z")
    val Clock = line("Clock", "M12 3 A9 9 0 1 0 12 21 A9 9 0 0 0 12 3 Z M12 7 V12 L15.5 14")
    val Target = line("Target", "M12 2 A10 10 0 1 0 12 22 A10 10 0 0 0 12 2 Z M12 7 A5 5 0 1 0 12 17 A5 5 0 0 0 12 7 Z")
    val User = line("User", "M4 21 C4 17 8 15 12 15 C16 15 20 17 20 21 M12 11 A4 4 0 1 0 12 3 A4 4 0 0 0 12 11 Z")
    val ChevronRight = line("ChevronRight", "M9 5 L16 12 L9 19")
    val ChevronLeft = line("ChevronLeft", "M15 5 L8 12 L15 19")
    val Pencil = line("Pencil", "M4 20 L8.5 19 L19 8.5 L15.5 5 L5 15.5 Z M13.8 6.7 L17.3 10.2", 1.8f)
    val Sync = line("Sync", "M20 12 A8 8 0 0 1 6 17 M4 12 A8 8 0 0 1 18 7 M18 3 V7 H14 M6 21 V17 H10")
    val Search = line("Search", "M11 4 A7 7 0 1 0 11 18 A7 7 0 0 0 11 4 Z M16.2 16.2 L21 21")
}
