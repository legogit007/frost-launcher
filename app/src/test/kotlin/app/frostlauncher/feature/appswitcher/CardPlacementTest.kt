package app.frostlauncher.feature.appswitcher

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class CardPlacementTest {

    private fun at(distance: Float) = cardPlacement(
        distance = distance,
        cardWidthPx = 1404f,
        firstStackStepPx = 190f,
        stackStepPx = 75f,
    )

    @Test
    fun focusedCard_isInPlaceAtFullSizeAndBrightness() {
        assertThat(at(0f)).isEqualTo(CardPlacement(offsetX = 0f, scale = 1f, dim = 0f))
    }

    @Test
    fun newerCard_liesAlongsideToTheRight() {
        val next = at(1f)

        assertThat(next.offsetX).isEqualTo(1404f)
        assertThat(next.scale).isEqualTo(AppSwitcherMetrics.NEWER_SCALE)
        assertThat(next.dim).isEqualTo(AppSwitcherMetrics.NEWER_DIM)
        assertThat(at(2f).offsetX).isEqualTo(2808f)
    }

    @Test
    fun olderCards_stackToTheLeft_smallerAndDimmer() {
        val first = at(-1f)
        val second = at(-2f)

        assertThat(first.offsetX).isEqualTo(-190f)
        assertThat(second.offsetX).isEqualTo(-265f)
        assertThat(second.scale).isLessThan(first.scale)
        assertThat(first.scale).isLessThan(1f)
        assertThat(first.dim).isEqualTo(AppSwitcherMetrics.FIRST_STACK_DIM)
        assertThat(second.dim).isGreaterThan(first.dim)
    }

    @Test
    fun stackedCards_hideTheirNames() {
        assertThat(at(0f).nameAlpha).isEqualTo(1f)
        assertThat(at(1f).nameAlpha).isEqualTo(1f)
        assertThat(at(-0.5f).nameAlpha).isEqualTo(0.5f)
        assertThat(at(-1f).nameAlpha).isEqualTo(0f)
        assertThat(at(-3f).nameAlpha).isEqualTo(0f)
    }

    @Test
    fun deepStack_dimStopsAtTheLimit() {
        assertThat(at(-10f).dim).isEqualTo(AppSwitcherMetrics.MAX_STACK_DIM)
    }

    @Test
    fun movingBetweenCards_isContinuous() {
        val epsilon = 0.0001f
        for (edge in listOf(-1f, 0f, 1f)) {
            val before = at(edge - epsilon)
            val after = at(edge + epsilon)
            assertThat(after.offsetX).isWithin(1f).of(before.offsetX)
            assertThat(after.scale).isWithin(0.001f).of(before.scale)
            assertThat(after.dim).isWithin(0.001f).of(before.dim)
            assertThat(after.nameAlpha).isWithin(0.001f).of(before.nameAlpha)
        }
    }
}
