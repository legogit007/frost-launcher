package app.frostlauncher.feature.home

import com.google.common.truth.Truth.assertThat
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Test

class DailyShuffleTest {

    private val ids = (101L..108L).toList()

    @Test
    fun sameDay_sameOrder_withEveryItemKept() {
        val once = dailyShuffle(ids, DAY) { it }
        assertThat(once).containsExactlyElementsIn(ids)
        assertThat(dailyShuffle(ids.reversed(), DAY) { it }).isEqualTo(once)
    }

    @Test
    fun itemComingOrGoing_leavesTheOthersInTheirOrder() {
        val all = dailyShuffle(ids, DAY) { it }
        val withoutOne = dailyShuffle(ids - 104L, DAY) { it }
        assertThat(withoutOne).isEqualTo(all - 104L)
        val withAnother = dailyShuffle(ids + 999L, DAY) { it }
        assertThat(withAnother - 999L).isEqualTo(all)
    }

    @Test
    fun overAMonth_theOrderChangesDaily_andEachShowGetsToLead() {
        val orders = (DAY until DAY + 30).map { day -> dailyShuffle(ids, day) { it } }
        // Consecutive days differ.
        orders.zipWithNext().forEach { (today, tomorrow) ->
            assertThat(tomorrow).isNotEqualTo(today)
        }
        assertThat(orders.map { it.first() }.toSet()).containsExactlyElementsIn(ids)
    }

    @Test
    fun emptyAndSingle_areLeftAsTheyAre() {
        assertThat(dailyShuffle(emptyList<Long>(), DAY) { it }).isEmpty()
        assertThat(dailyShuffle(listOf(7L), DAY) { it }).containsExactly(7L)
    }

    @Test
    fun localEpochDays_startsWithToday() = runTest {
        val before = LocalDate.now().toEpochDay()
        val first = localEpochDays().first()
        val after = LocalDate.now().toEpochDay()
        assertThat(first).isAtLeast(before)
        assertThat(first).isAtMost(after)
    }

    private companion object {
        const val DAY = 20_000L
    }
}
