package app.frostlauncher.feature.quicksettings

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Decides where Quick Settings appears. Over the launcher it is drawn inside the launcher's own
 * window, so its glass can sample the home screen. Over any other app it is an
 * accessibility overlay, which can't see the app beneath it (this device has cross-window blur
 * disabled) and so uses an opaque fallback material.
 */
class QuickSettingsCoordinator {

    private val _isOpenInLauncher = MutableStateFlow(false)

    /** Whether Quick Settings is showing inside the launcher. */
    val isOpenInLauncher: StateFlow<Boolean> = _isOpenInLauncher.asStateFlow()

    /** Whether the launcher is the app in front. Kept current by the launcher's UI. */
    var isLauncherResumed: Boolean = false

    fun toggleInLauncher() {
        _isOpenInLauncher.value = !_isOpenInLauncher.value
    }

    fun closeInLauncher() {
        _isOpenInLauncher.value = false
    }
}
