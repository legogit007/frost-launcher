package app.frostlauncher.feature.quicksettings

import app.frostlauncher.data.system.NetworkStatus
import app.frostlauncher.data.system.NetworkStatusRepository
import app.frostlauncher.data.system.SleepTimer
import app.frostlauncher.data.system.SystemActions
import app.frostlauncher.testing.FakeSettingsRepository
import com.google.common.truth.Truth.assertThat
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class QuickSettingsViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val networkStatusRepository = FakeNetworkStatusRepository()
    private val systemActions = FakeSystemActions()
    private val sleepTimer = FakeSleepTimer()
    private val clock = MutableClock(Instant.parse("2026-11-26T20:45:30Z"))
    private lateinit var viewModel: QuickSettingsViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        viewModel = QuickSettingsViewModel(
            networkStatusRepository = networkStatusRepository,
            systemActions = systemActions,
            sleepTimer = sleepTimer,
            clock = clock,
            settingsRepository = FakeSettingsRepository(),
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun uiState_showsCurrentTimeAndNetwork() = runTest(dispatcher) {
        collectUiState()
        networkStatusRepository.status.value = NetworkStatus.ETHERNET
        runCurrent()

        val state = viewModel.uiState.value
        assertThat(state.now.toInstant()).isEqualTo(Instant.parse("2026-11-26T20:45:30Z"))
        assertThat(state.networkStatus).isEqualTo(NetworkStatus.ETHERNET)
    }

    @Test
    fun uiState_updatesAtTheStartOfTheNextMinute() = runTest(dispatcher) {
        collectUiState()
        runCurrent()

        clock.instant = Instant.parse("2026-11-26T20:46:00Z")
        advanceTimeBy(29_999)
        assertThat(viewModel.uiState.value.now.minute).isEqualTo(45)

        advanceTimeBy(2)
        assertThat(viewModel.uiState.value.now.minute).isEqualTo(46)
    }

    @Test
    fun controls_triggerTheirSystemActions() {
        viewModel.onGoogleHomeClick()
        viewModel.onPowerOffClick()
        viewModel.onNetworkClick()
        viewModel.onAudioClick()
        viewModel.onBluetoothClick()
        viewModel.onAccessibilityClick()
        viewModel.onSettingsClick()
        viewModel.onSearchClick()

        assertThat(systemActions.performed)
            .containsExactly(
                "googleHome",
                "powerOff",
                "network",
                "sound",
                "bluetooth",
                "accessibility",
                "settings",
                "search",
            )
            .inOrder()
    }

    @Test
    fun homeButtonAgree_opensTheServiceSettings() {
        viewModel.onHomeButtonAgree()

        assertThat(systemActions.performed).containsExactly("homeButtonSettings")
    }

    @Test
    fun sleepTimerOption_startsTimerForItsDuration() {
        viewModel.onSleepTimerOptionClick(SleepTimerOption.THIRTY_MINUTES)

        assertThat(sleepTimer.started).containsExactly(30.minutes)
    }

    @Test
    fun uiState_showsWhetherSleepTimerIsRunning() = runTest(dispatcher) {
        collectUiState()
        runCurrent()
        assertThat(viewModel.uiState.value.isSleepTimerRunning).isFalse()

        viewModel.onSleepTimerOptionClick(SleepTimerOption.FIFTEEN_MINUTES)
        runCurrent()
        assertThat(viewModel.uiState.value.isSleepTimerRunning).isTrue()

        viewModel.onCancelSleepTimerClick()
        runCurrent()
        assertThat(viewModel.uiState.value.isSleepTimerRunning).isFalse()
    }

    @Test
    fun sleepTimerOptions_areListedLongestFirst() {
        assertThat(SleepTimerOption.entries.map { it.duration })
            .isInStrictOrder(Comparator.reverseOrder<Duration>())
    }

    /** Keeps the WhileSubscribed state flow active for the duration of the test. */
    private fun TestScope.collectUiState() {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect {}
        }
    }
}

private class FakeNetworkStatusRepository : NetworkStatusRepository {
    val status = MutableStateFlow(NetworkStatus.WIFI)

    override fun getNetworkStatusStream(): Flow<NetworkStatus> = status
}

private class FakeSystemActions : SystemActions {
    val performed = mutableListOf<String>()

    override fun sleep() {
        performed += "sleep"
    }

    override fun powerOff() {
        performed += "powerOff"
    }

    override fun searchFor(query: String) {
        performed += "search:$query"
    }

    override fun openSettings() {
        performed += "settings"
    }

    override fun openNetworkSettings() {
        performed += "network"
    }

    override fun openSoundSettings() {
        performed += "sound"
    }

    override fun openAccessibilitySettings() {
        performed += "accessibility"
    }

    override fun openBluetoothPairing() {
        performed += "bluetooth"
    }

    override fun openSearch() {
        performed += "search"
    }

    override fun openGoogleHome() {
        performed += "googleHome"
    }

    override fun openHomeButtonSettings() {
        performed += "homeButtonSettings"
    }
}

/** Records starts and reports a fixed end time while running; no real countdown. */
private class FakeSleepTimer : SleepTimer {
    val started = mutableListOf<Duration>()
    private val _endTime = MutableStateFlow<Instant?>(null)
    override val endTime: StateFlow<Instant?> = _endTime

    override fun start(duration: Duration) {
        started += duration
        _endTime.value = Instant.EPOCH
    }

    override fun cancel() {
        _endTime.value = null
    }
}

/** A clock the test can move forward. */
private class MutableClock(var instant: Instant) : Clock() {
    override fun instant(): Instant = instant

    override fun getZone(): ZoneId = ZoneOffset.UTC

    override fun withZone(zone: ZoneId): Clock = this
}
