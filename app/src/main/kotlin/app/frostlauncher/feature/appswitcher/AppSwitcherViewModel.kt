package app.frostlauncher.feature.appswitcher

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.frostlauncher.FrostApplication
import app.frostlauncher.data.apps.AppArtwork
import app.frostlauncher.data.apps.AppArtworkRepository
import app.frostlauncher.data.apps.AppInfoPages
import app.frostlauncher.data.apps.AppLauncher
import app.frostlauncher.data.apps.AppsRepository
import app.frostlauncher.data.apps.LaunchableApp
import app.frostlauncher.data.apps.RecentApps
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/** The switcher's apps, oldest first, so the newest sits next to the home screen at the end. */
data class AppSwitcherUiState(val apps: List<LaunchableApp> = emptyList())

class AppSwitcherViewModel(
    appsRepository: AppsRepository,
    private val recentApps: RecentApps,
    private val appArtworkRepository: AppArtworkRepository,
    private val appLauncher: AppLauncher,
    private val appInfoPages: AppInfoPages,
) : ViewModel() {

    val uiState: StateFlow<AppSwitcherUiState> = combine(
        appsRepository.getAppsStream(),
        recentApps.packages,
    ) { apps, recent ->
        val byPackage = apps.associateBy { it.packageName }
        // Uninstalled apps drop out here; their package stays harmlessly in the recent list.
        AppSwitcherUiState(recent.mapNotNull { byPackage[it] }.asReversed())
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        AppSwitcherUiState(),
    )

    fun loadArtwork(app: LaunchableApp): Flow<AppArtwork?> =
        appArtworkRepository.getLargeArtwork(app)

    /**
     * The switcher opened, or the launcher came back (from App info, say): apps force stopped
     * since leave the list, and Settings opening App info counts as opening an app again.
     */
    fun refresh() {
        recentApps.stopIgnoring()
        recentApps.packages.value
            .filter(appInfoPages::isStopped)
            .forEach(recentApps::remove)
    }

    fun open(app: LaunchableApp) = appLauncher.launch(app)

    /**
     * Swiping an app away: opens its App info page, where the user can press Force stop. Settings
     * showing it doesn't make Settings the newest app. False if App info couldn't open.
     */
    fun close(app: LaunchableApp): Boolean {
        val settingsPackage = appInfoPages.open(app.packageName) ?: return false
        recentApps.ignore(settingsPackage)
        return true
    }

    companion object {
        private const val STOP_TIMEOUT_MILLIS = 5_000L

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as FrostApplication).container
                AppSwitcherViewModel(
                    appsRepository = container.appsRepository,
                    recentApps = container.recentApps,
                    appArtworkRepository = container.appArtworkRepository,
                    appLauncher = container.appLauncher,
                    appInfoPages = container.appInfoPages,
                )
            }
        }
    }
}
