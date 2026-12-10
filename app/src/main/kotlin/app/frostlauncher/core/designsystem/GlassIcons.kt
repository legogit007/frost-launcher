package app.frostlauncher.core.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Original glyphs on a 24-unit grid. Drawn in white; tint with a color filter. */
object GlassIcons {

    /** A play triangle. */
    val play: ImageVector = icon("Play") {
        path(fill = SolidColor(Color.White)) {
            moveTo(7f, 4.5f)
            lineTo(19.5f, 12f)
            lineTo(7f, 19.5f)
            close()
        }
    }

    /** An upward chevron, as in the Featured row "full screen" hint. */
    val chevronUp: ImageVector = icon("Chevron up") {
        path(
            stroke = SolidColor(Color.White),
            strokeLineWidth = 2.5f,
            strokeLineCap = StrokeCap.Round,
        ) {
            moveTo(4f, 14.5f)
            lineTo(12f, 9.5f)
            lineTo(20f, 14.5f)
        }
    }

    /** A left chevron: the full-screen Featured row has a show before this one. */
    val chevronLeft: ImageVector = icon("Chevron left") {
        path(
            stroke = SolidColor(Color.White),
            strokeLineWidth = 2.5f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(14.5f, 5.5f)
            lineTo(8.5f, 12f)
            lineTo(14.5f, 18.5f)
        }
    }

    /** A right chevron: the full-screen Featured row has a show after this one. */
    val chevronRight: ImageVector = icon("Chevron right") {
        path(
            stroke = SolidColor(Color.White),
            strokeLineWidth = 2.5f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(9.5f, 5.5f)
            lineTo(15.5f, 12f)
            lineTo(9.5f, 18.5f)
        }
    }

    /** A circle broken at the top by a vertical bar, for Power Off. */
    val power: ImageVector = icon("Power") {
        stroked {
            moveTo(7.4f, 6.6f)
            arcTo(8f, 8f, 0f, isMoreThanHalf = true, isPositiveArc = false, 16.6f, 6.6f)
            moveTo(12f, 3f)
            lineTo(12f, 12f)
        }
    }

    /** Two switches, one on and one off, for Quick Settings' settings tab. */
    val controls: ImageVector = icon("Controls") {
        path(fill = SolidColor(Color.White), pathFillType = PathFillType.EvenOdd) {
            capsule(left = 3f, top = 4f, right = 21f, bottom = 11f)
            circle(centerX = 17.5f, centerY = 7.5f, radius = 2.2f)
            capsule(left = 3f, top = 13f, right = 21f, bottom = 20f)
            circle(centerX = 6.5f, centerY = 16.5f, radius = 2.2f)
        }
    }

    /** A house outline, for the Google Home panel. */
    val home: ImageVector = icon("Home") {
        stroked {
            moveTo(3.5f, 11.5f)
            lineTo(12f, 4f)
            lineTo(20.5f, 11.5f)
            moveTo(6f, 9.5f)
            lineTo(6f, 20f)
            lineTo(18f, 20f)
            lineTo(18f, 9.5f)
            moveTo(10f, 20f)
            lineTo(10f, 14.5f)
            lineTo(14f, 14.5f)
            lineTo(14f, 20f)
        }
    }

    /** Two arcs over a triangle, for choosing where audio plays. */
    val audio: ImageVector = icon("Audio") {
        stroked {
            moveTo(6.3f, 15.5f)
            arcTo(7.5f, 7.5f, 0f, isMoreThanHalf = true, isPositiveArc = true, 17.7f, 15.5f)
            moveTo(9.2f, 13.6f)
            arcTo(3.8f, 3.8f, 0f, isMoreThanHalf = true, isPositiveArc = true, 14.8f, 13.6f)
        }
        path(fill = SolidColor(Color.White)) {
            moveTo(12f, 14f)
            lineTo(17f, 21f)
            lineTo(7f, 21f)
            close()
        }
    }

    /** A dial with its needle turned back, for the Sleep Timer. */
    val timer: ImageVector = icon("Timer") {
        stroked {
            circle(centerX = 12f, centerY = 12f, radius = 8.5f)
            moveTo(12f, 12f)
            lineTo(8.6f, 8.6f)
        }
    }

    /** The Bluetooth rune. */
    val bluetooth: ImageVector = icon("Bluetooth") {
        stroked {
            moveTo(7f, 7.5f)
            lineTo(16.5f, 16f)
            lineTo(12f, 20.5f)
            lineTo(12f, 3.5f)
            lineTo(16.5f, 8f)
            lineTo(7f, 16.5f)
        }
    }

    /** A figure with open arms in a circle. */
    val accessibility: ImageVector = icon("Accessibility") {
        stroked {
            circle(centerX = 12f, centerY = 12f, radius = 9.5f)
            moveTo(7.5f, 10f)
            lineTo(16.5f, 10f)
            moveTo(12f, 10f)
            lineTo(12f, 14f)
            lineTo(9.5f, 18.5f)
            moveTo(12f, 14f)
            lineTo(14.5f, 18.5f)
        }
        path(fill = SolidColor(Color.White)) {
            circle(centerX = 12f, centerY = 6.8f, radius = 1.6f)
        }
    }

    /** A magnifying glass. */
    val search: ImageVector = icon("Search") {
        stroked {
            circle(centerX = 10.5f, centerY = 10.5f, radius = 6.5f)
            moveTo(15.3f, 15.3f)
            lineTo(20.5f, 20.5f)
        }
    }

    /** Head and shoulders, cut off by the edge of a round avatar. */
    val person: ImageVector = icon("Person") {
        path(fill = SolidColor(Color.White)) {
            circle(centerX = 12f, centerY = 9.2f, radius = 4.3f)
            moveTo(3.5f, 23f)
            arcTo(8.5f, 7.5f, 0f, isMoreThanHalf = false, isPositiveArc = true, 20.5f, 23f)
            close()
        }
    }

    /** Three arcs over a dot. */
    val wifi: ImageVector = icon("Wi-Fi") {
        for (radius in listOf(4.5f, 9f, 13.5f)) {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.2f,
                strokeLineCap = StrokeCap.Round,
            ) {
                arc(centerX = 12f, centerY = 20f, radius = radius)
            }
        }
        path(fill = SolidColor(Color.White)) {
            circle(centerX = 12f, centerY = 20f, radius = 1.6f)
        }
    }

    /** A network cable plug, for Ethernet. */
    val ethernet: ImageVector = icon("Ethernet") {
        path(fill = SolidColor(Color.White), pathFillType = PathFillType.EvenOdd) {
            moveTo(5f, 6f)
            lineTo(19f, 6f)
            lineTo(19f, 15f)
            lineTo(15.5f, 15f)
            lineTo(15.5f, 18f)
            lineTo(8.5f, 18f)
            lineTo(8.5f, 15f)
            lineTo(5f, 15f)
            close()
            for (x in listOf(8f, 11f, 14f)) {
                moveTo(x, 8.5f)
                lineTo(x + 2f, 8.5f)
                lineTo(x + 2f, 11.5f)
                lineTo(x, 11.5f)
                close()
            }
        }
    }

    /** A slashed circle, for no connection. */
    val offline: ImageVector = icon("Offline") {
        stroked {
            circle(centerX = 12f, centerY = 12f, radius = 8f)
            moveTo(6.3f, 17.7f)
            lineTo(17.7f, 6.3f)
        }
    }

    /** An eight-toothed gear. */
    val settings: ImageVector = icon("Settings") {
        path(fill = SolidColor(Color.White), pathFillType = PathFillType.EvenOdd) {
            gear(teeth = 8, outerRadius = 10.5f, innerRadius = 7.8f)
            circle(centerX = 12f, centerY = 12f, radius = 3.4f)
        }
    }

    /** A screen on a short stand, for Edit Home Screen. */
    val display: ImageVector = icon("Display") {
        stroked {
            moveTo(5f, 4.5f)
            lineTo(19f, 4.5f)
            arcTo(1.5f, 1.5f, 0f, isMoreThanHalf = false, isPositiveArc = true, 20.5f, 6f)
            lineTo(20.5f, 15f)
            arcTo(1.5f, 1.5f, 0f, isMoreThanHalf = false, isPositiveArc = true, 19f, 16.5f)
            lineTo(5f, 16.5f)
            arcTo(1.5f, 1.5f, 0f, isMoreThanHalf = false, isPositiveArc = true, 3.5f, 15f)
            lineTo(3.5f, 6f)
            arcTo(1.5f, 1.5f, 0f, isMoreThanHalf = false, isPositiveArc = true, 5f, 4.5f)
            close()
            moveTo(8.5f, 19.5f)
            lineTo(15.5f, 19.5f)
        }
    }

    /** An eye with a slash through it, for Hide App. */
    val hidden: ImageVector = icon("Hidden") {
        stroked {
            moveTo(2.5f, 12f)
            arcTo(10.5f, 8f, 0f, isMoreThanHalf = false, isPositiveArc = true, 21.5f, 12f)
            arcTo(10.5f, 8f, 0f, isMoreThanHalf = false, isPositiveArc = true, 2.5f, 12f)
            close()
            circle(centerX = 12f, centerY = 12f, radius = 3f)
            moveTo(4.5f, 19.5f)
            lineTo(19.5f, 4.5f)
        }
    }

    /** A gear in a frosted circle, for the launcher's own Settings. */
    val launcherSettings: ImageVector = icon("Launcher settings") {
        path(fill = SolidColor(Color.White), pathFillType = PathFillType.EvenOdd) {
            gear(teeth = 8, outerRadius = 7.5f, innerRadius = 5.6f)
            circle(centerX = 12f, centerY = 12f, radius = 2.4f)
        }
        stroked { circle(centerX = 12f, centerY = 12f, radius = 10f) }
    }

    /** A six-armed snowflake. */
    val snowflake: ImageVector = icon("Snowflake") {
        stroked {
            for (arm in 0..<6) {
                val angle = arm * PI / 3
                val x = 12f + 8.5f * cos(angle).toFloat()
                val y = 12f + 8.5f * sin(angle).toFloat()
                moveTo(12f, 12f)
                lineTo(x, y)
                val branch = 12f + 5f * cos(angle).toFloat() to 12f + 5f * sin(angle).toFloat()
                for (side in listOf(-1, 1)) {
                    val tip = angle + side * PI / 4
                    moveTo(branch.first, branch.second)
                    lineTo(
                        branch.first + 2.6f * cos(tip).toFloat(),
                        branch.second + 2.6f * sin(tip).toFloat(),
                    )
                }
            }
        }
    }

    /** A five-pointed star. */
    val star: ImageVector = icon("Star") {
        path(fill = SolidColor(Color.White)) {
            for (point in 0..<10) {
                val radius = if (point % 2 == 0) 9.5f else 4f
                val angle = -PI / 2 + point * PI / 5
                val x = 12f + radius * cos(angle).toFloat()
                val y = 12.6f + radius * sin(angle).toFloat()
                if (point == 0) moveTo(x, y) else lineTo(x, y)
            }
            close()
        }
    }

    /** A heart. */
    val heart: ImageVector = icon("Heart") {
        path(fill = SolidColor(Color.White)) {
            moveTo(12f, 20.5f)
            curveTo(4f, 15f, 2.5f, 11f, 3.5f, 8f)
            curveTo(4.5f, 5f, 9f, 3.8f, 12f, 7.5f)
            curveTo(15f, 3.8f, 19.5f, 5f, 20.5f, 8f)
            curveTo(21.5f, 11f, 20f, 15f, 12f, 20.5f)
            close()
        }
    }

    /** A crescent moon. */
    val moon: ImageVector = icon("Moon") {
        path(fill = SolidColor(Color.White)) {
            moveTo(15.5f, 4.2f)
            arcTo(8.5f, 8.5f, 0f, isMoreThanHalf = true, isPositiveArc = false, 15.5f, 19.8f)
            arcTo(7f, 7f, 0f, isMoreThanHalf = false, isPositiveArc = true, 15.5f, 4.2f)
            close()
        }
    }

    /** A lowercase "i" in a circle, for More Info. */
    val info: ImageVector = icon("Info") {
        stroked {
            circle(centerX = 12f, centerY = 12f, radius = 8.5f)
            moveTo(12f, 11f)
            lineTo(12f, 16.5f)
        }
        path(fill = SolidColor(Color.White)) {
            circle(centerX = 12f, centerY = 7.8f, radius = 1.3f)
        }
    }

    /** A shopping bag with a handle, for Open in Play Store. */
    val storeBag: ImageVector = icon("Store bag") {
        stroked {
            moveTo(5.5f, 8.5f)
            lineTo(18.5f, 8.5f)
            lineTo(17.6f, 19.5f)
            lineTo(6.4f, 19.5f)
            close()
            moveTo(9f, 8.5f)
            lineTo(9f, 7f)
            arcTo(3f, 3f, 0f, isMoreThanHalf = false, isPositiveArc = true, x1 = 15f, y1 = 7f)
            lineTo(15f, 8.5f)
        }
    }

    /** A circle with a horizontal bar, for Delete App. */
    val minusCircle: ImageVector = icon("Minus in circle") {
        stroked {
            circle(centerX = 12f, centerY = 12f, radius = 8.5f)
            moveTo(8f, 12f)
            lineTo(16f, 12f)
        }
    }
}

private fun icon(name: String, block: ImageVector.Builder.() -> Unit): ImageVector =
    ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply(block).build()

/** A white line drawing in the weight shared by the Quick Settings glyphs. */
private fun ImageVector.Builder.stroked(block: PathBuilder.() -> Unit) {
    path(
        stroke = SolidColor(Color.White),
        strokeLineWidth = 2.2f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
        pathBuilder = block,
    )
}

/** A 90° arc opening upward from the given center, like one band of a Wi-Fi glyph. */
private fun PathBuilder.arc(centerX: Float, centerY: Float, radius: Float) {
    val offset = radius * cos(PI / 4).toFloat()
    moveTo(centerX - offset, centerY - offset)
    arcTo(
        horizontalEllipseRadius = radius,
        verticalEllipseRadius = radius,
        theta = 0f,
        isMoreThanHalf = false,
        isPositiveArc = true,
        x1 = centerX + offset,
        y1 = centerY - offset,
    )
}

private fun PathBuilder.circle(centerX: Float, centerY: Float, radius: Float) {
    moveTo(centerX - radius, centerY)
    halfCircleTo(radius, centerX + radius, centerY)
    halfCircleTo(radius, centerX - radius, centerY)
    close()
}

/** A horizontal capsule: a rectangle with fully rounded ends. */
private fun PathBuilder.capsule(left: Float, top: Float, right: Float, bottom: Float) {
    val radius = (bottom - top) / 2
    moveTo(left + radius, top)
    lineTo(right - radius, top)
    arcTo(radius, radius, 0f, isMoreThanHalf = false, isPositiveArc = true, right - radius, bottom)
    lineTo(left + radius, bottom)
    arcTo(radius, radius, 0f, isMoreThanHalf = false, isPositiveArc = true, left + radius, top)
    close()
}

private fun PathBuilder.halfCircleTo(radius: Float, x: Float, y: Float) {
    arcTo(radius, radius, 0f, isMoreThanHalf = true, isPositiveArc = true, x1 = x, y1 = y)
}

/** A gear outline centered on the 24-unit grid; each tooth has a flat top and sloped flanks. */
private fun PathBuilder.gear(teeth: Int, outerRadius: Float, innerRadius: Float) {
    val step = 2 * PI / teeth
    fun point(angle: Double, radius: Float) =
        Pair(12f + radius * cos(angle).toFloat(), 12f + radius * sin(angle).toFloat())

    for (tooth in 0..<teeth) {
        val center = tooth * step
        val corners = listOf(
            point(center - step * 0.36, innerRadius),
            point(center - step * 0.18, outerRadius),
            point(center + step * 0.18, outerRadius),
            point(center + step * 0.36, innerRadius),
        )
        corners.forEachIndexed { index, (x, y) ->
            if (tooth == 0 && index == 0) moveTo(x, y) else lineTo(x, y)
        }
    }
    close()
}
