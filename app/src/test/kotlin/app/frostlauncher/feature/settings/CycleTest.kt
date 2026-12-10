package app.frostlauncher.feature.settings

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class CycleTest {

    private val choices = listOf(4, 5, 6)

    @Test
    fun stepsForwardAndBack() {
        assertThat(choices.cycle(5, 1)).isEqualTo(6)
        assertThat(choices.cycle(5, -1)).isEqualTo(4)
    }

    @Test
    fun wrapsAtBothEnds() {
        assertThat(choices.cycle(6, 1)).isEqualTo(4)
        assertThat(choices.cycle(4, -1)).isEqualTo(6)
    }

    @Test
    fun unknownCurrentStartsFromTheFirst() {
        assertThat(choices.cycle(9, 1)).isEqualTo(5)
    }
}
