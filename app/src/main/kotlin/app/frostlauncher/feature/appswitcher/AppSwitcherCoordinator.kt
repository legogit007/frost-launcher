package app.frostlauncher.feature.appswitcher

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The recent-apps switcher was asked for. */
data class AppSwitcherRequest(
    /** The app that was in front when Home was pressed; null when it was the home screen. */
    val fromPackage: String?,
)

/**
 * Opens and closes the recent-apps switcher. A double press of Home opens it: the first press has
 * already brought the launcher forward, so it is drawn inside the launcher, over the home screen.
 */
class AppSwitcherCoordinator {

    private val _request = MutableStateFlow<AppSwitcherRequest?>(null)

    /** Non-null while the switcher is open. */
    val request: StateFlow<AppSwitcherRequest?> = _request.asStateFlow()

    fun open(fromPackage: String?) {
        _request.value = AppSwitcherRequest(fromPackage)
    }

    fun close() {
        _request.value = null
    }
}
