package app.frostlauncher.system

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class BootCheckTest {

    @Test
    fun firstAskAfterANewBoot_isDue() {
        assertThat(BootCheck.isDue(sinceBootMillis = 20_000, bootCount = 8, lastCheckedBoot = 7))
            .isTrue()
    }

    @Test
    fun sameBootAgain_isNotDue() {
        assertThat(BootCheck.isDue(sinceBootMillis = 20_000, bootCount = 8, lastCheckedBoot = 8))
            .isFalse()
    }

    @Test
    fun longAfterBoot_isNotDue() {
        assertThat(
            BootCheck.isDue(
                sinceBootMillis = BootCheck.WINDOW_MILLIS,
                bootCount = 8,
                lastCheckedBoot = 7,
            ),
        ).isFalse()
    }

    @Test
    fun unknownBootCount_dueOnlySoonAfterBoot() {
        assertThat(BootCheck.isDue(sinceBootMillis = 20_000, bootCount = -1, lastCheckedBoot = -1))
            .isTrue()
        assertThat(
            BootCheck.isDue(sinceBootMillis = 10 * 60_000L, bootCount = -1, lastCheckedBoot = -1),
        ).isFalse()
    }
}
