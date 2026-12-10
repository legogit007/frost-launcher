package app.frostlauncher.data.apps

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.os.Build
import androidx.core.content.ContextCompat
import java.text.Collator
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.shareIn

/** Source of truth for the apps shown on the home screen. */
interface AppsRepository {

    /**
     * Emits every launchable TV app, sorted by label, and again whenever packages change. The
     * launcher's own Settings is one of them; the home screen itself is not.
     */
    fun getAppsStream(): Flow<List<LaunchableApp>>
}

/**
 * Shares one package query among everything that lists apps (the home screen, the Home button
 * service and the recent-apps switcher), and replays the latest list to each new subscriber, so
 * the switcher has its apps the moment it opens.
 */
class SharedAppsRepository(source: AppsRepository, scope: CoroutineScope) : AppsRepository {

    private val shared = source.getAppsStream()
        .shareIn(scope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), replay = 1)

    override fun getAppsStream(): Flow<List<LaunchableApp>> = shared

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}

/** Reads apps from [PackageManager] and watches package broadcasts for changes. */
class PackageManagerAppsRepository(
    private val context: Context,
    /** The launcher's home screen activity, which is never shown as a tile. */
    private val homeActivityName: String,
    private val storePages: StorePages,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : AppsRepository {

    private val packageManager = context.packageManager

    override fun getAppsStream(): Flow<List<LaunchableApp>> = packageChanges()
        .onStart { emit(Unit) }
        .conflate()
        .map { queryApps() }
        .flowOn(ioDispatcher)

    private fun queryApps(): List<LaunchableApp> {
        val collator = Collator.getInstance()
        val tvLaunchIntent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
        val store = storePages.store.takeIf { storePages.isAvailable() }
        return queryActivities(tvLaunchIntent)
            .asSequence()
            .map { it.activityInfo }
            .filter { it.packageName != context.packageName || it.name != homeActivityName }
            .map { info ->
                val isOwn = info.packageName == context.packageName
                LaunchableApp(
                    packageName = info.packageName,
                    activityName = info.name,
                    label = info.loadLabel(packageManager).toString(),
                    // Updated system apps also count: uninstalling one only removes its updates.
                    // The launcher never offers to uninstall itself from its own Settings tile.
                    isRemovable = !isOwn &&
                        (info.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM) == 0,
                    isLauncherSettings = isOwn,
                    updatedAt = lastUpdateTime(info.packageName),
                    store = store?.takeIf {
                        installerOf(info.packageName) == storePages.storePackageName
                    },
                )
            }
            // Some apps declare several TV launch points (an in-app purchase screen, say). Like
            // the stock launcher, show one tile per app: its main launch activity.
            .groupBy { it.packageName }
            .values
            .map { launchPoints ->
                launchPoints.firstOrNull { it.isMainLaunchPoint() } ?: launchPoints.first()
            }
            .sortedWith(compareBy(collator) { it.label })
    }

    private fun queryActivities(intent: Intent): List<ResolveInfo> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            packageManager.queryIntentActivities(intent, 0)
        }

    private fun lastUpdateTime(packageName: String): Long = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            packageManager.getPackageInfo(packageName, 0)
        }.lastUpdateTime
    } catch (e: PackageManager.NameNotFoundException) {
        // Removed while the list was being read; the removal broadcast reloads it.
        0L
    }

    /**
     * The app that installed [packageName], or last updated it for an updated system app; null
     * when it was installed some other way (adb, say) or is gone.
     */
    private fun installerOf(packageName: String): String? = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            packageManager.getInstallSourceInfo(packageName).installingPackageName
        } else {
            @Suppress("DEPRECATION")
            packageManager.getInstallerPackageName(packageName)
        }
    } catch (e: PackageManager.NameNotFoundException) {
        null
    } catch (e: IllegalArgumentException) {
        // Older releases throw this instead of NameNotFoundException for a removed package.
        null
    }

    /** True if [this] is the activity the system itself opens to launch its app on TV. */
    private fun LaunchableApp.isMainLaunchPoint(): Boolean =
        packageManager.getLeanbackLaunchIntentForPackage(packageName)
            ?.component?.className == activityName

    private fun packageChanges(): Flow<Unit> = callbackFlow {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                trySend(Unit)
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        // Package broadcasts come from the system, which reaches non-exported receivers.
        ContextCompat.registerReceiver(
            context,
            receiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        awaitClose { context.unregisterReceiver(receiver) }
    }
}
