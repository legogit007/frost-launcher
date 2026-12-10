package app.frostlauncher.feature.home

import app.frostlauncher.core.designsystem.GlassDefaults
import app.frostlauncher.core.designsystem.GlassMotion
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class GlassDockTest {

    private val steps = 1..GlassMotion.GLASS_BLUR_RETURN_STEPS

    @Test
    fun blurReturn_growsEachStep_andEndsAtTheFullBlur() {
        val amounts = steps.map(::glassBlurReturnAmount)
        assertThat(amounts.first()).isGreaterThan(0f)
        assertThat(amounts).isInStrictOrder()
        // Exactly the resting blur, so the glass at rest is unchanged.
        assertThat(amounts.last()).isEqualTo(1f)
    }

    @Test
    fun blurReturn_startsWithTheSmallestStep() {
        val amounts = listOf(0f) + steps.map(::glassBlurReturnAmount)
        val increments = amounts.zipWithNext { a, b -> b - a }
        assertThat(increments).isInStrictOrder()
    }

    private val ownDim = GlassDefaults.clearDimming.alpha

    /** Share of the art's brightness the dock shows over a background dimmed by [dim]. */
    private fun dockBrightness(dim: Float) = (1f - dim) * (1f - ownDim * dockDimmingShare(dim))

    @Test
    fun dimming_overUndimmedArt_isTheFullDimming() {
        assertThat(dockDimmingShare(0f)).isEqualTo(1f)
    }

    @Test
    fun dimming_overTheScrolledBackground_isNone_soTheDockMatchesItsSurroundings() {
        // The scrolled background is dimmed by exactly the dock's own dimming.
        assertThat(dockDimmingShare(ownDim)).isWithin(1e-6f).of(0f)
        assertThat(dockDimmingShare(0.6f)).isEqualTo(0f)
    }

    @Test
    fun dock_isNeverBrighterThanTheBackground_norDarkerThanAtRest() {
        for (i in 0..100) {
            val dim = i / 100f
            val brightness = dockBrightness(dim)
            assertThat(brightness).isAtMost(1f - dim + 1e-6f)
            assertThat(brightness).isWithin(1e-5f).of(minOf(1f - ownDim, 1f - dim))
        }
    }

    @Test
    fun dimming_atAFullyBlackBackground_isNone() {
        assertThat(dockDimmingShare(1f)).isEqualTo(0f)
    }
}
