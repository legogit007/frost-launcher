package app.frostlauncher.data.apps

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.net.toUri
import app.frostlauncher.data.watchnext.WatchNextItem
import java.net.URISyntaxException

/** Opens apps and resumes what the user was watching in them. */
interface AppLauncher {

    /** Opens [app], or does nothing if it no longer exists (for example, just uninstalled). */
    fun launch(app: LaunchableApp)

    /** Resumes [item] in the app that published it, or opens that app if it gave no link. */
    fun resume(item: WatchNextItem)

    /**
     * Opens [link] in [packageName] only, never in another app that takes the same link. The
     * app's task starts afresh, closing whatever was open in it: an app already running would
     * otherwise just come to the front without the link (seen with Nuvio 1.1.1).
     *
     * @return false if that app couldn't open it (for example, just uninstalled).
     */
    fun openLink(packageName: String, link: String): Boolean
}

/** Starts activities with intents. */
class IntentAppLauncher(private val context: Context) : AppLauncher {

    override fun launch(app: LaunchableApp) {
        start(
            Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
                .setClassName(app.packageName, app.activityName)
                .addFlags(Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED),
            description = app.id,
        )
    }

    override fun resume(item: WatchNextItem) {
        val intent = item.intentUri?.let(::parseIntent)
            ?: context.packageManager.getLeanbackLaunchIntentForPackage(item.packageName)
            ?: return
        // The link is data another app published. Only let it open that same app.
        val target = intent.component?.packageName ?: intent.`package`
        if (target != null && target != item.packageName) {
            Log.w(TAG, "Ignoring resume link for ${item.packageName} that targets $target")
            return
        }
        intent.selector = null
        // Another app's link must not pass on access to anything Frost can read.
        intent.clipData = null
        intent.flags = intent.flags and URI_GRANT_FLAGS.inv()
        start(intent.setPackage(item.packageName), description = "${item.packageName}#${item.id}")
    }

    override fun openLink(packageName: String, link: String): Boolean = start(
        Intent(Intent.ACTION_VIEW, link.toUri())
            .setPackage(packageName)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK),
        description = "$packageName link",
    )

    private fun parseIntent(uri: String): Intent? = try {
        Intent.parseUri(uri, Intent.URI_INTENT_SCHEME)
    } catch (e: URISyntaxException) {
        Log.w(TAG, "Unreadable resume link", e)
        null
    } catch (e: IllegalArgumentException) {
        // Typed extras such as `i.n=abc` throw NumberFormatException, not URISyntaxException.
        Log.w(TAG, "Unreadable resume link", e)
        null
    }

    /** Returns false if nothing could open [intent]. */
    private fun start(intent: Intent, description: String): Boolean = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: ActivityNotFoundException) {
        // Packages refresh on the package-removed broadcast; nothing to show the user.
        Log.w(TAG, "Couldn't open $description", e)
        false
    } catch (e: SecurityException) {
        // The target activity isn't exported or needs a permission we don't hold.
        Log.w(TAG, "Not allowed to open $description", e)
        false
    }

    private companion object {
        const val TAG = "IntentAppLauncher"
        const val URI_GRANT_FLAGS = Intent.FLAG_GRANT_READ_URI_PERMISSION or
            Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
            Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or
            Intent.FLAG_GRANT_PREFIX_URI_PERMISSION
    }
}
