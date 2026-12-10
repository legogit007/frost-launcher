package app.frostlauncher.feature.home

import android.graphics.Bitmap
import androidx.core.graphics.scale
import coil3.size.Size
import coil3.transform.Transformation
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Crops title art to its visible pixels, then scales it down to fit [boxWidthPx]×[boxHeightPx].
 *
 * The title art box is sized to a logo's visible edges. Some apps serve title art as a wide canvas
 * with the logo at its left and transparent space around it, so without trimming the logo would
 * sit lower and smaller than other apps' logos.
 */
internal class TitleArtTrimTransformation(
    private val boxWidthPx: Int,
    private val boxHeightPx: Int,
) : Transformation() {

    override val cacheKey: String = "TitleArtTrim(${boxWidthPx}x$boxHeightPx)"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val width = input.width
        val height = input.height
        val pixels = IntArray(width * height)
        input.getPixels(pixels, 0, width, 0, 0, width, height)
        val bounds = visibleBounds(pixels, width, height) ?: return input
        val trimmed =
            Bitmap.createBitmap(input, bounds.left, bounds.top, bounds.width, bounds.height)
        val fit = min(boxWidthPx.toFloat() / bounds.width, boxHeightPx.toFloat() / bounds.height)
        if (fit >= 1f) return trimmed
        return trimmed.scale(
            (bounds.width * fit).roundToInt().coerceAtLeast(1),
            (bounds.height * fit).roundToInt().coerceAtLeast(1),
            filter = true,
        )
    }
}

/** A pixel rectangle: [left], [top] inclusive, [width]×[height]. */
internal data class PixelBounds(val left: Int, val top: Int, val width: Int, val height: Int)

/**
 * The smallest rectangle holding every pixel that isn't fully transparent, in ARGB [pixels]; null
 * if all are. Soft (partly transparent) edges count as visible, so antialiasing isn't cut off.
 */
internal fun visibleBounds(pixels: IntArray, width: Int, height: Int): PixelBounds? {
    var left = width
    var top = height
    var right = -1
    var bottom = -1
    for (y in 0 until height) {
        val row = y * width
        for (x in 0 until width) {
            if (pixels[row + x] ushr 24 != 0) {
                if (x < left) left = x
                if (x > right) right = x
                if (y < top) top = y
                bottom = y
            }
        }
    }
    if (right < 0) return null
    return PixelBounds(left, top, right - left + 1, bottom - top + 1)
}
