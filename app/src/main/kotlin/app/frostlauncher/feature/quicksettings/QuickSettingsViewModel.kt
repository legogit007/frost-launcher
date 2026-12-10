package app.frostlauncher.feature.quicksettings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.frostlauncher.FrostApplication
import app.frostlauncher.data.settings.ClockFormat
import app.frostlauncher.data.settings.SettingsRepository
import app.frostlauncher.data.system.NetworkStatus
import app.frostlauncher.data.system.NetworkStatusRepository
import app.frostlauncher.data.system.SleepTimer
import app.frostlauncher.data.system.SystemActions
import java.time.Clock
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn

/** What Quick Settings shows. */
data class QuickSettingsUiState(
    val now: ZonedDateTime,
    val networkStatus: NetworkStatus,
    val isSleepTimerRunning: Boolean,
    val clockFormat: ClockFormat = ClockFormat.System,
    /** Whether the TV has Google TV's Google Home panel, which the Home tab opens. */
    val hasGoogleHome: Boolean = true,
)

/** The Sleep Timer's choices, longest first. */
enum class SleepTimerOption(val duration: Duration) {
    TWO_HOURS(2.hours),
    ONE_HOUR(1.hours),
    THIRTY_MINUTES(30.minutes),
    FIFTEEN_MINUTES(15.minutes),
}

class QuickSettingsViewModel(
    networkStatusRepository: NetworkStatusRepository,
    private val systemActions: SystemActions,
    private val sleepTimer: SleepTimer,
    private val clock: Clock,
    settingsRepository: SettingsRepository,
) : ViewModel() {

    val uiState: StateFlow<QuickSettingsUiState> = combine(
        minuteTicks(),
        networkStatusRepository.getNetworkStatusStream(),
        sleepTimer.endTime,
        settingsRepository.settings,
    ) { now, networkStatus, sleepTimerEnd, settings ->
        QuickSettingsUiState(
            now = now,
            networkStatus = networkStatus,
            isSleepTimerRunning = sleepTimerEnd != null,
            clockFormat = settings.clockFormat,
            hasGoogleHome = systemActions.hasGoogleHome,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = QuickSettingsUiState(
            now = now(),
            networkStatus = NetworkStatus.OFFLINE,
            isSleepTimerRunning = sleepTimer.endTime.value != null,
            clockFormat = settingsRepository.settings.value.clockFormat,
            hasGoogleHome = systemActions.hasGoogleHome,
        ),
    )

    fun onPowerOffClick() = systemActions.powerOff()

    fun onNetworkClick() = systemActions.openNetworkSettings()

    fun onAudioClick() = systemActions.openSoundSettings()

    fun onSleepTimerOptionClick(option: SleepTimerOption) = sleepTimer.start(option.duration)

    fun onCancelSleepTimerClick() = sleepTimer.cancel()

    fun onBluetoothClick() = systemActions.openBluetoothPairing()

    fun onAccessibilityClick() = systemActions.openAccessibilitySettings()

    fun onSettingsClick() = systemActions.openSettings()

    fun onSearchClick() = systemActions.openSearch()

    fun onGoogleHomeClick() = systemActions.openGoogleHome()

    /** The user agreed to the Home button disclosure in Settings. */
    fun onHomeButtonAgree() = systemActions.openHomeButtonSettings()

    /** Reads the zone each time, so a time zone change shows without restarting the app. */
    private fun now(): ZonedDateTime = ZonedDateTime.now(clock.withZone(ZoneId.systemDefault()))

    /** Emits the time now, then again at the start of every minute. */
    private fun minuteTicks(): Flow<ZonedDateTime> = flow {
        while (true) {
            val now = now()
            emit(now)
            val nextMinute = now.truncatedTo(ChronoUnit.MINUTES).plusMinutes(1)
            delay(ChronoUnit.MILLIS.between(now, nextMinute))
        }
    }

    companion object {
        private const val STOP_TIMEOUT_MILLIS = 5_000L

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as FrostApplication).container
                QuickSettingsViewModel(
                    networkStatusRepository = container.networkStatusRepository,
                    systemActions = container.systemActions,
                    sleepTimer = container.sleepTimer,
                    clock = Clock.systemDefaultZone(),
                    settingsRepository = container.settingsRepository,
                )
            }
        }
    }
}
