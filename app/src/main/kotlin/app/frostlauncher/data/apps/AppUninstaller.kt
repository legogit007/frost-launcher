package app.frostlauncher.data.apps

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log

/** Removes apps from the device. */
interface AppUninstaller {

    /**
     * Asks to uninstall [app]. Android always confirms with its own dialog; a launcher can't
     * uninstall silently. The home screen updates when the package is removed.
     */
    fun uninstall(app: LaunchableApp)
}

/** Opens the system package installer's uninstall confirmation. */
class IntentAppUninstaller(private val context: Context) : AppUninstaller {

    override fun uninstall(app: LaunchableApp) {
        val intent = Intent(Intent.ACTION_DELETE, Uri.fromParts("package", app.packageName, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "No uninstaller for ${app.packageName}", e)
        }
    }

    private companion object {
        const val TAG = "IntentAppUninstaller"
    }
}
