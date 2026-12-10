package app.frostlauncher.data.apps

import app.frostlauncher.core.designsystem.GlassLayout
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class BannerFrameTest {

    private val tile = GlassLayout.APP_TILE_ASPECT_RATIO
    private val tvBanner = 16f / 9f

    @Test
    fun tvBanner_inATile_isCentredWithThinStripsAboveAndBelow() {
        val frame = bannerFrame(tvBanner, tile, 300)!!
        assertThat(frame.width).isEqualTo(500)
        assertThat(frame.height).isEqualTo(300)
        assertThat(frame.stripsAboveAndBelow).isTrue()
        assertThat(frame.bannerLeft).isEqualTo(0)
        assertThat(frame.bannerWidth).isEqualTo(500)
        assertThat(frame.bannerHeight).isEqualTo(281)
        // 19 px of strips: 9 above, 10 below.
        assertThat(frame.bannerTop).isEqualTo(9)
        assertThat(frame.height - frame.bannerTop - frame.bannerHeight).isEqualTo(10)
    }

    @Test
    fun tvBanner_keepsItsShape() {
        val frame = bannerFrame(tvBanner, tile, 300)!!
        val aspect = frame.bannerWidth.toFloat() / frame.bannerHeight
        assertThat(aspect).isWithin(0.01f).of(tvBanner)
    }

    @Test
    fun edgeInset_skipsAThinBevel_butStaysNearTheEdge() {
        val frame = bannerFrame(tvBanner, tile, 300)!!
        // A 2 px rim in a 180 px banner is about 3 px here.
        assertThat(frame.edgeInset).isAtLeast(4)
        assertThat(frame.edgeInset).isAtMost(frame.bannerHeight / 40)
    }

    @Test
    fun bannerShapedLikeTheTile_fillsItWithoutStrips() {
        val frame = bannerFrame(tile, tile, 300)!!
        assertThat(frame.bannerWidth).isEqualTo(frame.width)
        assertThat(frame.bannerHeight).isEqualTo(frame.height)
        assertThat(frame.edgeInset).isEqualTo(0)
    }

    @Test
    fun slightlyNarrowerBanner_getsStripsAtTheSides() {
        val frame = bannerFrame(1.6f, tile, 300)!!
        assertThat(frame.stripsAboveAndBelow).isFalse()
        assertThat(frame.bannerTop).isEqualTo(0)
        assertThat(frame.bannerHeight).isEqualTo(300)
        assertThat(frame.bannerWidth).isEqualTo(480)
        assertThat(frame.bannerLeft).isEqualTo(10)
    }

    @Test
    fun bannerMuchUnlikeTheTile_isLeftToTheTileColor() {
        // Square or very wide artwork would smear if its edges were stretched this far.
        assertThat(bannerFrame(1f, tile, 300)).isNull()
        assertThat(bannerFrame(4f / 3f, tile, 300)).isNull()
        assertThat(bannerFrame(2.4f, tile, 300)).isNull()
    }

    @Test
    fun unusableSizes_giveNoFrame() {
        assertThat(bannerFrame(Float.NaN, tile, 300)).isNull()
        assertThat(bannerFrame(0f, tile, 300)).isNull()
        assertThat(bannerFrame(tvBanner, tile, 0)).isNull()
        assertThat(bannerFrame(Float.POSITIVE_INFINITY, tile, 300)).isNull()
    }
}
