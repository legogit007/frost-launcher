package app.frostlauncher.data.system

import com.google.common.truth.Truth.assertThat
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CoroutineSleepTimerTest {

    private val start = Instant.parse("2026-11-27T21:00:00Z")
    private var sleeps = 0

    private fun TestScope.timer() = CoroutineSleepTimer(
        scope = backgroundScope,
        clock = Clock.fixed(start, ZoneOffset.UTC),
        onExpire = { sleeps++ },
    )

    @Test
    fun start_reportsWhenTheTvWillSleep() = runTest {
        val timer = timer()

        timer.start(30.minutes)

        assertThat(timer.endTime.value).isEqualTo(Instant.parse("2026-11-27T21:30:00Z"))
    }

    @Test
    fun timer_sleepsTheTvWhenItRunsOut() = runTest {
        val timer = timer()
        timer.start(15.minutes)

        advanceTimeBy(15.minutes.inWholeMilliseconds - 1)
        assertThat(sleeps).isEqualTo(0)

        advanceTimeBy(1)
        runCurrent()
        assertThat(sleeps).isEqualTo(1)
        assertThat(timer.endTime.value).isNull()
    }

    @Test
    fun cancel_stopsTheCountdown() = runTest {
        val timer = timer()
        timer.start(15.minutes)

        timer.cancel()
        advanceTimeBy(15.minutes.inWholeMilliseconds + 1)

        assertThat(sleeps).isEqualTo(0)
        assertThat(timer.endTime.value).isNull()
    }

    @Test
    fun start_replacesARunningTimer() = runTest {
        val timer = timer()
        timer.start(15.minutes)

        timer.start(60.minutes)
        advanceTimeBy(15.minutes.inWholeMilliseconds + 1)

        assertThat(sleeps).isEqualTo(0)
        assertThat(timer.endTime.value).isEqualTo(Instant.parse("2026-11-27T22:00:00Z"))
    }
}
