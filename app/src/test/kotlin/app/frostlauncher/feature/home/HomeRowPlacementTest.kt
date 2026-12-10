package app.frostlauncher.feature.home

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class HomeRowPlacementTest {

    // A 1080p TV's values: 1 pt = 1 px. Lowest top = 1080 − 60 safe area − 60 name − 150 tile.
    private val placement = HomeRowPlacement(
        topRowTop = 825f,
        scrolledDockRowTop = 99f,
        rowPitch = 260f,
        lowestRowTop = 810f,
    )

    @Test
    fun dockRow_restsUnderTheFeatured() {
        assertThat(placement.targetTop(row = 0, currentTop = 359f)).isEqualTo(825f)
    }

    @Test
    fun editingInTheDockRow_putsTheDockRowAtTheTop() {
        assertThat(placement.targetTop(row = 0, currentTop = 825f, isEditing = true)).isEqualTo(99f)
    }

    @Test
    fun rowsThatFitBelowTheDockRow_putTheDockRowAtTheTop() {
        assertThat(placement.targetTop(row = 1, currentTop = 1085f)).isEqualTo(359f)
        assertThat(placement.targetTop(row = 2, currentTop = 1345f)).isEqualTo(619f)
    }

    @Test
    fun deeperRow_belowTheScreen_scrollsUpOnlyToTheLowestPlace() {
        // Row 3 with the dock at the top would sit at 879, under the safe area.
        assertThat(placement.targetTop(row = 3, currentTop = 879f)).isEqualTo(810f)
    }

    @Test
    fun deeperRow_alreadyInView_staysPut() {
        assertThat(placement.targetTop(row = 4, currentTop = 550f)).isEqualTo(550f)
    }

    @Test
    fun deeperRow_aboveTheTop_scrollsDownToTheDockRowsPlace() {
        assertThat(placement.targetTop(row = 4, currentTop = -161f)).isEqualTo(99f)
    }

    @Test
    fun returningToAShallowRow_bringsTheDockRowBack() {
        assertThat(placement.targetTop(row = 2, currentTop = 100f)).isEqualTo(619f)
    }
}
