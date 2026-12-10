package app.frostlauncher.system

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class DoublePressTest {

    private val doublePress = DoublePress(timeoutMillis = 300)

    private fun press(down: Long, up: Long): Boolean {
        doublePress.onDown(down)
        return doublePress.onPress(up)
    }

    @Test
    fun singlePress_isNotADoublePress() {
        assertThat(press(down = 1_000, up = 1_100)).isFalse()
    }

    @Test
    fun secondPressSoonAfter_isADoublePress() {
        press(down = 1_000, up = 1_100)

        assertThat(press(down = 1_350, up = 1_420)).isTrue()
    }

    @Test
    fun secondPressTooLate_startsANewSequence() {
        press(down = 1_000, up = 1_100)

        assertThat(press(down = 1_401, up = 1_480)).isFalse()
        assertThat(press(down = 1_600, up = 1_650)).isTrue()
    }

    @Test
    fun thirdPress_afterADoublePress_isSingle() {
        press(down = 1_000, up = 1_100)
        press(down = 1_200, up = 1_250)

        assertThat(press(down = 1_300, up = 1_350)).isFalse()
    }

    @Test
    fun hold_breaksTheSequence() {
        press(down = 1_000, up = 1_100)
        doublePress.onDown(1_200)
        doublePress.onHold()

        assertThat(press(down = 1_900, up = 1_950)).isFalse()
    }

    @Test
    fun holdAfterAPress_thenPress_isSingle() {
        press(down = 1_000, up = 1_100)
        doublePress.onDown(1_150)
        doublePress.onHold()

        assertThat(press(down = 1_300, up = 1_350)).isFalse()
    }
}
