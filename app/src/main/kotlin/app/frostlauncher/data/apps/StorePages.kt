package app.frostlauncher.data.apps

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.os.Build
import android.util.Log
import androidx.core.net.toUri

/** The app stores whose app pages Frost can open. */
enum class AppStore { GooglePlay, AmazonAppstore }

/** Opens an app's page in the app store, where its updates can be checked. */
interface StorePages {

    /** The store app whose pages these are; apps it installed have a page there. */
    val storePackageName: String

    /** Which store that is, for the menu's wording. */
    val store: AppStore get() = AppStore.GooglePlay

    /** Whether the store is installed and can show app pages. */
    fun isAvailable(): Boolean

    /** Shows [app]'s page in the store, or does nothing if the store can't open. */
    fun open(app: LaunchableApp)
}

/**
 * The TV's own store's pages: Google Play on Android TV and Google TV, the Amazon Appstore on
 * Fire TV, which has no Google Play. A Play link is sent to Play itself, so another app that also
 * opens `market://` links doesn't come up instead and no chooser appears. Amazon documents
 * `amzn://apps/android?p=<package>` as the link that opens its Appstore at an app's page.
 */
class DeviceStorePages(private val context: Context) : StorePages {

    /** The store found on this TV and the app that shows its pages; looked up once. */
    private val found: Pair<AppStore, String>? by lazy {
        resolve(playIntent(context.packageName))?.let { AppStore.GooglePlay to it }
            ?: resolve(appstoreIntent(context.packageName))?.let { AppStore.AmazonAppstore to it }
    }

    override val storePackageName: String get() = found?.second ?: PLAY_STORE_PACKAGE

    override val store: AppStore get() = found?.first ?: AppStore.GooglePlay

    override fun isAvailable(): Boolean = found != null

    override fun open(app: LaunchableApp) {
        val intent = when (found?.first ?: return) {
            AppStore.GooglePlay -> playIntent(app.packageName)
            AppStore.AmazonAppstore -> appstoreIntent(app.packageName).setPackage(storePackageName)
        }
        try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: ActivityNotFoundException) {
            // The store was disabled or removed since the menu was built.
            Log.w(TAG, "Couldn't open the store page of ${app.packageName}", e)
        }
    }

    /** The package of the activity that would open [intent], or null if none would. */
    private fun resolve(intent: Intent): String? {
        val packageManager = context.packageManager
        val match: ResolveInfo? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.resolveActivity(intent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            packageManager.resolveActivity(intent, 0)
        }
        // "android" is the chooser, shown when several apps would open it: not a store.
        return match?.activityInfo?.packageName?.takeIf { it != CHOOSER_PACKAGE }
    }

    private fun playIntent(packageName: String): Intent =
        Intent(Intent.ACTION_VIEW, "market://details?id=$packageName".toUri())
            .setPackage(PLAY_STORE_PACKAGE)

    private fun appstoreIntent(packageName: String): Intent =
        Intent(Intent.ACTION_VIEW, "amzn://apps/android?p=$packageName".toUri())

    private companion object {
        const val TAG = "DeviceStorePages"
        const val PLAY_STORE_PACKAGE = "com.android.vending"
        const val CHOOSER_PACKAGE = "android"
    }
}
