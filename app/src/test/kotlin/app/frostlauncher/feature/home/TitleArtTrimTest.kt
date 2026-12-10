package app.frostlauncher.feature.home

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class TitleArtTrimTest {

    private val clear = 0x00FFFFFF
    private val opaque = 0xFFFFFFFF.toInt()
    private val faint = 0x01FFFFFF

    @Test
    fun boundsCoverEveryVisiblePixel() {
        // 6×4, visible pixels at (1,1) and (4,2).
        val pixels = IntArray(24) { clear }
        pixels[1 * 6 + 1] = opaque
        pixels[2 * 6 + 4] = opaque
        assertThat(visibleBounds(pixels, 6, 4)).isEqualTo(PixelBounds(1, 1, 4, 2))
    }

    @Test
    fun partlyTransparentEdgesCountAsVisible() {
        val pixels = IntArray(9) { clear }
        pixels[0] = faint
        pixels[8] = opaque
        assertThat(visibleBounds(pixels, 3, 3)).isEqualTo(PixelBounds(0, 0, 3, 3))
    }

    @Test
    fun fullyTransparentArtHasNoBounds() {
        assertThat(visibleBounds(IntArray(12) { clear }, 4, 3)).isNull()
    }

    @Test
    fun fullyOpaqueArtKeepsItsSize() {
        assertThat(visibleBounds(IntArray(12) { opaque }, 4, 3)).isEqualTo(PixelBounds(0, 0, 4, 3))
    }
}
