package app.frostlauncher.data.apps

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log

/**
 * Android's App info page, where the user can force stop an app. A launcher can't stop other
 * apps itself: that permission is reserved for the system, and since Android 14
 * `killBackgroundProcesses` only reaches the caller's own processes.
 */
interface AppInfoPages {

    /**
     * Opens [packageName]'s App info page. Returns the package that shows it (the system's
     * Settings app), or null if it couldn't open.
     */
    fun open(packageName: String): String?

    /** True once [packageName] has been force stopped and not opened since (or is gone). */
    fun isStopped(packageName: String): Boolean
}

class AndroidAppInfoPages(private val context: Context) : AppInfoPages {

    private val packageManager = context.packageManager

    override fun open(packageName: String): String? {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", packageName, null),
        )
            // A task of its own, so Back from App info returns to Frost. In Settings' own task
            // (already open after using Settings), Back would land on Settings' main screen.
            .addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_MULTIPLE_TASK or
                    Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS,
            )
        val settingsPackage = resolve(intent) ?: return null
        return try {
            context.startActivity(intent)
            settingsPackage
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "No App info page for $packageName", e)
            null
        }
    }

    override fun isStopped(packageName: String): Boolean = try {
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.getApplicationInfo(
                packageName,
                PackageManager.ApplicationInfoFlags.of(0),
            )
        } else {
            @Suppress("DEPRECATION")
            packageManager.getApplicationInfo(packageName, 0)
        }
        // Set by a force stop and cleared when the app is next opened; not set when Android
        // reclaims an app's memory.
        info.flags and ApplicationInfo.FLAG_STOPPED != 0
    } catch (e: PackageManager.NameNotFoundException) {
        true
    }

    private fun resolve(intent: Intent): String? {
        val match = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.resolveActivity(intent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            packageManager.resolveActivity(intent, 0)
        }
        return match?.activityInfo?.packageName
    }

    private companion object {
        const val TAG = "AppInfoPages"
    }
}
