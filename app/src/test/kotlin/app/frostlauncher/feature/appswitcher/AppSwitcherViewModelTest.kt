package app.frostlauncher.feature.appswitcher

import app.frostlauncher.data.apps.AppArtwork
import app.frostlauncher.data.apps.AppArtworkRepository
import app.frostlauncher.data.apps.AppInfoPages
import app.frostlauncher.data.apps.AppLauncher
import app.frostlauncher.data.apps.AppsRepository
import app.frostlauncher.data.apps.LaunchableApp
import app.frostlauncher.data.apps.RecentApps
import app.frostlauncher.data.watchnext.WatchNextItem
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AppSwitcherViewModelTest {

    private val apps = MutableStateFlow(listOf(alpha, beta, gamma))
    private val recentApps = RecentApps()
    private val launcher = FakeAppLauncher()
    private val appInfo = FakeAppInfoPages()
    private lateinit var viewModel: AppSwitcherViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        viewModel = AppSwitcherViewModel(
            appsRepository = object : AppsRepository {
                override fun getAppsStream(): Flow<List<LaunchableApp>> = apps
            },
            recentApps = recentApps,
            appArtworkRepository = object : AppArtworkRepository {
                override fun getArtwork(app: LaunchableApp): Flow<AppArtwork?> = flowOf(null)
            },
            appLauncher = launcher,
            appInfoPages = appInfo,
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun uiState_listsRecentAppsOldestFirst() = runTest {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect {}
        }
        recentApps.onOpened(alpha.packageName)
        recentApps.onOpened(gamma.packageName)

        assertThat(viewModel.uiState.value.apps).containsExactly(alpha, gamma).inOrder()
    }

    @Test
    fun uiState_leavesOutAppsNoLongerInstalled() = runTest {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect {}
        }
        recentApps.onOpened(alpha.packageName)
        recentApps.onOpened(beta.packageName)

        apps.value = listOf(beta)

        assertThat(viewModel.uiState.value.apps).containsExactly(beta)
    }

    @Test
    fun refresh_dropsStoppedApps() {
        recentApps.onOpened(alpha.packageName)
        recentApps.onOpened(beta.packageName)
        appInfo.stopped += alpha.packageName

        viewModel.refresh()

        assertThat(recentApps.packages.value).containsExactly(beta.packageName)
    }

    @Test
    fun close_opensAppInfo_andSettingsDoesNotBecomeNewest() {
        recentApps.onOpened(alpha.packageName)

        assertThat(viewModel.close(alpha)).isTrue()
        recentApps.onOpened(FakeAppInfoPages.SETTINGS)

        assertThat(appInfo.opened).containsExactly(alpha.packageName)
        assertThat(recentApps.packages.value).containsExactly(alpha.packageName)

        viewModel.refresh()
        recentApps.onOpened(FakeAppInfoPages.SETTINGS)

        assertThat(recentApps.packages.value.first()).isEqualTo(FakeAppInfoPages.SETTINGS)
    }

    @Test
    fun close_reportsWhenAppInfoCannotOpen() {
        appInfo.canOpen = false

        assertThat(viewModel.close(alpha)).isFalse()
    }

    @Test
    fun open_launchesTheApp() {
        viewModel.open(beta)

        assertThat(launcher.launched).containsExactly(beta)
    }

    private class FakeAppLauncher : AppLauncher {
        val launched = mutableListOf<LaunchableApp>()

        override fun launch(app: LaunchableApp) {
            launched += app
        }

        override fun resume(item: WatchNextItem) = Unit

        override fun openLink(packageName: String, link: String) = false
    }

    private class FakeAppInfoPages : AppInfoPages {
        val opened = mutableListOf<String>()
        val stopped = mutableSetOf<String>()
        var canOpen = true

        override fun open(packageName: String): String? {
            if (!canOpen) return null
            opened += packageName
            return SETTINGS
        }

        override fun isStopped(packageName: String) = packageName in stopped

        companion object {
            const val SETTINGS = "com.example.settings"
        }
    }

    private companion object {
        val alpha = LaunchableApp("com.example.alpha", "com.example.alpha.Main", "Alpha")
        val beta = LaunchableApp("com.example.beta", "com.example.beta.Main", "Beta")
        val gamma = LaunchableApp("com.example.gamma", "com.example.gamma.Main", "Gamma")
    }
}
