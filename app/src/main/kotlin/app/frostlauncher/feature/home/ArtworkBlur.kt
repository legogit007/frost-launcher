package app.frostlauncher.feature.home

import android.graphics.Bitmap
import androidx.core.graphics.scale
import coil3.size.Size
import coil3.transform.Transformation
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.roundToInt

/**
 * Blurs artwork once, when it's decoded, into a small bitmap that is drawn scaled up.
 *
 * A live blur (a RenderEffect) is redone by the GPU on every frame the screen redraws, and the
 * home screen redraws every frame while the focused tile sways; on an entry-level Google TV device
 * that cost ~70 ms at the 95th percentile. A heavily blurred image has no fine detail, so it loses
 * nothing at a fraction of the size: the image is halved until the blur spans a few pixels,
 * blurred, and scaled back up when drawn.
 *
 * @param sigmaPx the Gaussian blur's standard deviation in the input bitmap's pixels.
 */
internal class ArtworkBlurTransformation(private val sigmaPx: Float) : Transformation() {

    override val cacheKey: String = "ArtworkBlur(sigma=$sigmaPx)"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        var bitmap = if (input.config == Bitmap.Config.ARGB_8888) {
            input
        } else {
            input.copy(Bitmap.Config.ARGB_8888, false)
        }
        // Halving with filtering averages 2×2 blocks, so detail is removed rather than aliased.
        var sigma = sigmaPx
        while (sigma >= MIN_SIGMA_PX * 2 && bitmap.width >= 2 && bitmap.height >= 2) {
            bitmap = bitmap.scale(bitmap.width / 2, bitmap.height / 2, filter = true)
            sigma /= 2
        }
        val width = bitmap.width
        val height = bitmap.height
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        val blurred = gaussianBlur(pixels, width, height, sigma)
        return Bitmap.createBitmap(blurred, width, height, Bitmap.Config.ARGB_8888)
    }

    private companion object {
        /** Smallest blur, in the reduced image, that still hides its pixels when scaled up. */
        const val MIN_SIGMA_PX = 3f
    }
}

/**
 * Separable Gaussian blur of ARGB pixels, each channel on its own; edges repeat the border pixel,
 * as the screen's edge would if the image went on.
 */
internal fun gaussianBlur(pixels: IntArray, width: Int, height: Int, sigma: Float): IntArray {
    if (sigma <= 0f) return pixels.copyOf()
    val kernel = gaussianKernel(sigma)
    val horizontal = IntArray(pixels.size)
    blurPass(pixels, horizontal, width, height, kernel, horizontal = true)
    val out = IntArray(pixels.size)
    blurPass(horizontal, out, width, height, kernel, horizontal = false)
    return out
}

/** Normalised weights for offsets −r..r, r = ⌈3σ⌉. */
internal fun gaussianKernel(sigma: Float): FloatArray {
    val radius = ceil(3 * sigma).toInt()
    val weights = FloatArray(2 * radius + 1) { i ->
        val d = (i - radius).toFloat()
        exp(-(d * d) / (2 * sigma * sigma))
    }
    val sum = weights.sum()
    for (i in weights.indices) weights[i] /= sum
    return weights
}

private fun blurPass(
    src: IntArray,
    dst: IntArray,
    width: Int,
    height: Int,
    kernel: FloatArray,
    horizontal: Boolean,
) {
    val radius = kernel.size / 2
    val lines = if (horizontal) height else width
    val length = if (horizontal) width else height
    for (line in 0 until lines) {
        for (i in 0 until length) {
            var a = 0f
            var r = 0f
            var g = 0f
            var b = 0f
            for (k in kernel.indices) {
                val j = (i + k - radius).coerceIn(0, length - 1)
                val p = if (horizontal) src[line * width + j] else src[j * width + line]
                val w = kernel[k]
                a += (p ushr 24 and 0xFF) * w
                r += (p shr 16 and 0xFF) * w
                g += (p shr 8 and 0xFF) * w
                b += (p and 0xFF) * w
            }
            val index = if (horizontal) line * width + i else i * width + line
            dst[index] = (a.roundToInt() shl 24) or (r.roundToInt() shl 16) or
                (g.roundToInt() shl 8) or b.roundToInt()
        }
    }
}
