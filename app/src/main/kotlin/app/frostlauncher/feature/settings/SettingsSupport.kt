package app.frostlauncher.feature.settings

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.util.Log
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import app.frostlauncher.R
import app.frostlauncher.data.settings.PhotoKind

/**
 * A step of Settings that needs an Activity (a picker or a permission prompt). Settings in
 * Quick Settings hands these to [SettingsActivity], because Quick Settings over another app is
 * an overlay window, which can't show them.
 */
enum class SettingsHandoff(val category: SettingsCategory) {
    PickWallpaper(SettingsCategory.Look),
    PickAvatar(SettingsCategory.Clock),
    ContinueWatchingAccess(SettingsCategory.Home),
    OpenBackupFile(SettingsCategory.Backup),
    EnterTmdbKey(SettingsCategory.ShowDetails),
}

/** What Settings asks of the device, wherever Settings is shown. */
internal object SettingsSupport {
    private const val TAG = "SettingsSupport"
    const val BACKUP_MIME_TYPE = "application/json"
    private const val TV_STUBS_PACKAGE = "com.android.tv.frameworkpackagestubs"

    /** The licence texts shown under Open-source licenses, in order: the font, then the code. */
    private val LICENSE_ASSETS = listOf("licenses/inter-ofl.txt", "licenses/apache-2.0.txt")

    /** True if some app can actually pick an image, not just a "not supported" placeholder. */
    fun hasPhotoPicker(context: Context): Boolean =
        ActivityResultContracts.PickVisualMedia.isPhotoPickerAvailable(context) ||
            hasRealHandler(context, Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*"))

    fun hasDocumentPicker(context: Context): Boolean = hasRealHandler(
        context,
        Intent(Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType(BACKUP_MIME_TYPE),
    )

    /** Opens the privacy policy in a browser; false if the device has none. */
    fun openPrivacyPolicy(context: Context): Boolean {
        val intent = Intent(Intent.ACTION_VIEW, privacyPolicyUrl(context).toUri())
        if (!hasRealHandler(context, intent)) return false
        // From an Activity the browser opens in its task, as before; from elsewhere it needs one.
        if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(intent)
            true
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "No browser", e)
            false
        }
    }

    fun canOpenPrivacyPolicy(context: Context): Boolean = hasRealHandler(
        context,
        Intent(Intent.ACTION_VIEW, privacyPolicyUrl(context).toUri()),
    )

    fun privacyPolicyUrl(context: Context): String = context.getString(R.string.privacy_policy_url)

    fun versionName(context: Context): String = try {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
    } catch (e: PackageManager.NameNotFoundException) {
        ""
    }

    fun licenseText(context: Context): String = LICENSE_ASSETS.joinToString("\n\n") { asset ->
        context.assets.open(asset).bufferedReader().use { it.readText().trimEnd() }
    }

    /**
     * Android TV builds often answer document and content intents with a placeholder that only
     * says the action isn't supported; that doesn't count.
     */
    private fun hasRealHandler(context: Context, intent: Intent): Boolean {
        val resolved = context.packageManager
            .resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
            ?: return false
        return resolved.activityInfo.packageName != TV_STUBS_PACKAGE
    }
}

/**
 * The [SettingsHost] for Settings inside Quick Settings. Anything that opens another screen
 * dismisses Quick Settings first, so that screen isn't covered; pickers and prompts continue in
 * [SettingsActivity].
 */
@Composable
internal fun rememberQuickSettingsHost(onDismiss: () -> Unit): SettingsHost {
    val context = LocalContext.current.applicationContext
    return remember(context, onDismiss) {
        fun handOff(step: SettingsHandoff) {
            onDismiss()
            context.startActivity(SettingsActivity.handoffIntent(context, step))
        }
        SettingsHost(
            pickPhoto = if (SettingsSupport.hasPhotoPicker(context)) {
                { kind ->
                    handOff(
                        when (kind) {
                            PhotoKind.Wallpaper -> SettingsHandoff.PickWallpaper
                            PhotoKind.Avatar -> SettingsHandoff.PickAvatar
                        },
                    )
                }
            } else {
                null
            },
            openBackupFile = if (SettingsSupport.hasDocumentPicker(context)) {
                { handOff(SettingsHandoff.OpenBackupFile) }
            } else {
                null
            },
            requestContinueWatchingAccess = { handOff(SettingsHandoff.ContinueWatchingAccess) },
            openPrivacyPolicy = {
                if (SettingsSupport.canOpenPrivacyPolicy(context)) {
                    onDismiss()
                    SettingsSupport.openPrivacyPolicy(context)
                }
            },
            privacyPolicyUrl = SettingsSupport.privacyPolicyUrl(context),
            versionName = SettingsSupport.versionName(context),
            licenseText = { SettingsSupport.licenseText(context) },
            close = onDismiss,
            enterTmdbKey = { handOff(SettingsHandoff.EnterTmdbKey) },
        )
    }
}
