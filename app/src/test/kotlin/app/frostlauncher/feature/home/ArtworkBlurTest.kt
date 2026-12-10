package app.frostlauncher.feature.home

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ArtworkBlurTest {

    @Test
    fun kernel_isNormalisedAndSymmetric() {
        val kernel = gaussianKernel(5.4f)
        assertThat(kernel.size).isEqualTo(2 * 17 + 1)
        assertThat(kernel.sum().toDouble()).isWithin(1e-5).of(1.0)
        for (i in kernel.indices) {
            assertThat(kernel[i]).isEqualTo(kernel[kernel.size - 1 - i])
        }
    }

    @Test
    fun uniformImage_staysUniform() {
        val colour = 0xFF336699.toInt()
        val out = gaussianBlur(IntArray(20 * 10) { colour }, 20, 10, 3f)
        assertThat(out.toSet()).containsExactly(colour)
    }

    @Test
    fun edge_spreadsLikeAGaussian() {
        // Black left half, white right half: a Gaussian edge is 50% at the edge, and pixel 36's
        // centre is 4.5 px = 1.125 sigma inside it, where the normal CDF is 0.8697.
        val width = 64
        val pixels = IntArray(width) { x -> if (x < 32) 0xFF000000.toInt() else -1 }
        val out = gaussianBlur(pixels, width, 1, 4f)
        val red = out.map { it shr 16 and 0xFF }
        assertThat(red[0]).isEqualTo(0)
        assertThat(red[63]).isEqualTo(255)
        // Pixel 32 is the first white one: its centre is half a pixel past the edge.
        assertThat((red[31] + red[32]) / 2.0).isWithin(2.0).of(127.5)
        assertThat(red[36].toDouble()).isWithin(3.0).of(255 * 0.8697)
    }

    @Test
    fun zeroSigma_returnsACopy() {
        val pixels = intArrayOf(1, 2, 3)
        val out = gaussianBlur(pixels, 3, 1, 0f)
        assertThat(out.toList()).containsExactly(1, 2, 3).inOrder()
        assertThat(out).isNotSameInstanceAs(pixels)
    }
}
