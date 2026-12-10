package app.frostlauncher.data.system

import java.time.Clock
import java.time.Instant
import kotlin.time.Duration
import kotlin.time.toJavaDuration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Puts the TV in standby after a chosen time: Quick Settings' Sleep Timer. */
interface SleepTimer {

    /** When the TV will go to sleep, or null while no timer is running. */
    val endTime: StateFlow<Instant?>

    /** Starts the timer, replacing any running one. */
    fun start(duration: Duration)

    fun cancel()
}

/**
 * Counts down in [scope], which must outlive the UI: Quick Settings closes as soon as a time is
 * chosen. The launcher's process stays alive while the Home button service is bound.
 */
class CoroutineSleepTimer(
    private val scope: CoroutineScope,
    private val clock: Clock,
    private val onExpire: () -> Unit,
) : SleepTimer {

    private val _endTime = MutableStateFlow<Instant?>(null)
    override val endTime: StateFlow<Instant?> = _endTime.asStateFlow()

    private var countdown: Job? = null

    override fun start(duration: Duration) {
        countdown?.cancel()
        _endTime.value = clock.instant().plus(duration.toJavaDuration())
        countdown = scope.launch {
            delay(duration)
            _endTime.value = null
            onExpire()
        }
    }

    override fun cancel() {
        countdown?.cancel()
        countdown = null
        _endTime.value = null
    }
}
