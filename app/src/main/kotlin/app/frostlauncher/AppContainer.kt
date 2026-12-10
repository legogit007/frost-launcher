package app.frostlauncher

import android.content.ComponentName
import android.content.Context
import app.frostlauncher.data.apps.AndroidAppInfoPages
import app.frostlauncher.data.apps.AppArtworkRepository
import app.frostlauncher.data.apps.AppInfoPages
import app.frostlauncher.data.apps.AppLauncher
import app.frostlauncher.data.apps.AppOrderRepository
import app.frostlauncher.data.apps.AppUninstaller
import app.frostlauncher.data.apps.AppsRepository
import app.frostlauncher.data.apps.DeviceStorePages
import app.frostlauncher.data.apps.IntentAppLauncher
import app.frostlauncher.data.apps.IntentAppUninstaller
import app.frostlauncher.data.apps.PackageManagerAppArtworkRepository
import app.frostlauncher.data.apps.PackageManagerAppsRepository
import app.frostlauncher.data.apps.RecentApps
import app.frostlauncher.data.apps.SharedAppsRepository
import app.frostlauncher.data.apps.SharedPreferencesAppOrderRepository
import app.frostlauncher.data.apps.StorePages
import app.frostlauncher.data.recommendations.RecommendationsRepository
import app.frostlauncher.data.recommendations.tmdbRecommendationsRepository
import app.frostlauncher.data.settings.BackupStore
import app.frostlauncher.data.settings.DownloadsBackupStore
import app.frostlauncher.data.settings.FilePhotoStore
import app.frostlauncher.data.settings.PhotoStore
import app.frostlauncher.data.settings.SettingsRepository
import app.frostlauncher.data.settings.SharedPreferencesSettingsRepository
import app.frostlauncher.data.showdetails.ShowDetailsRepository
import app.frostlauncher.data.showdetails.onlineShowDetailsRepository
import app.frostlauncher.data.system.AccessibilityHomeButtonStatusRepository
import app.frostlauncher.data.system.AndroidSystemActions
import app.frostlauncher.data.system.ConnectivityNetworkStatusRepository
import app.frostlauncher.data.system.CoroutineSleepTimer
import app.frostlauncher.data.system.HomeButtonStatusRepository
import app.frostlauncher.data.system.NetworkStatusRepository
import app.frostlauncher.data.system.SleepTimer
import app.frostlauncher.data.system.SystemActions
import app.frostlauncher.data.watchnext.TvProviderWatchNextRepository
import app.frostlauncher.data.watchnext.WatchNextRepository
import app.frostlauncher.feature.appswitcher.AppSwitcherCoordinator
import app.frostlauncher.feature.quicksettings.QuickSettingsCoordinator
import app.frostlauncher.system.HomeButtonService
import java.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** App-wide dependencies, created once. Manual injection suits an app this size. */
class AppContainer(context: Context) {

    /** Work that must outlive any screen, such as the sleep timer. */
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val storePages: StorePages = DeviceStorePages(context)
    val appsRepository: AppsRepository = SharedAppsRepository(
        PackageManagerAppsRepository(
            context,
            homeActivityName = MainActivity::class.java.name,
            storePages = storePages,
        ),
        applicationScope,
    )
    val recentApps = RecentApps()
    val appInfoPages: AppInfoPages = AndroidAppInfoPages(context)
    val appSwitcherCoordinator = AppSwitcherCoordinator()
    val appArtworkRepository: AppArtworkRepository = PackageManagerAppArtworkRepository(context)
    val settingsRepository: SettingsRepository = SharedPreferencesSettingsRepository(context)
    val photoStore: PhotoStore = FilePhotoStore(context)
    val backupStore: BackupStore = DownloadsBackupStore(context)
    val appLauncher: AppLauncher = IntentAppLauncher(context)
    val appOrderRepository: AppOrderRepository = SharedPreferencesAppOrderRepository(context)
    val appUninstaller: AppUninstaller = IntentAppUninstaller(context)
    val networkStatusRepository: NetworkStatusRepository =
        ConnectivityNetworkStatusRepository(context)
    val homeButtonStatusRepository: HomeButtonStatusRepository =
        AccessibilityHomeButtonStatusRepository(
            context,
            service = ComponentName(context, HomeButtonService::class.java),
        )
    val watchNextRepository: WatchNextRepository = TvProviderWatchNextRepository(context)
    val showDetailsRepository: ShowDetailsRepository = onlineShowDetailsRepository(context)
    val recommendationsRepository: RecommendationsRepository =
        tmdbRecommendationsRepository(context, showDetailsRepository.tmdbKey)
    val quickSettingsCoordinator = QuickSettingsCoordinator()

    /** Concrete type, so the Home button service can attach itself for sleep. */
    val androidSystemActions = AndroidSystemActions(
        context = context,
        requestBluetoothPermission = {
            context.startActivity(MainActivity.bluetoothPermissionIntent(context))
        },
    )
    val systemActions: SystemActions get() = androidSystemActions

    val sleepTimer: SleepTimer = CoroutineSleepTimer(
        scope = applicationScope,
        clock = Clock.systemDefaultZone(),
        onExpire = androidSystemActions::sleep,
    )
}
