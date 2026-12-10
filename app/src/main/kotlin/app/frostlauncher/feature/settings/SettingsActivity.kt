package app.frostlauncher.feature.settings

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.frostlauncher.FrostApplication
import app.frostlauncher.FrostTheme
import app.frostlauncher.core.crash.CrashReportActivity
import app.frostlauncher.data.settings.PhotoKind
import app.frostlauncher.data.settings.WallpaperStyle

/**
 * The launcher's full-screen Settings. It opens from its tile on the home screen, from the
 * device's app list, and from the gear on the launcher's page in Android's app settings.
 *
 * Settings in Quick Settings hands it the steps that need an Activity ([SettingsHandoff]),
 * through a private alias so that other apps can't start them.
 */
class SettingsActivity : ComponentActivity() {

    private val container by lazy { (application as FrostApplication).container }
    private val viewModel: SettingsViewModel by viewModels { SettingsViewModel.Factory }

    private var pendingPhoto: PhotoKind? = null

    private val photoPicker =
        registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            pendingPhoto?.let { viewModel.onPhotoPicked(it, uri) }
            pendingPhoto = null
        }

    private val backupPicker =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            uri?.let(viewModel::restore)
        }

    private val accessPrompt =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            viewModel.refreshAccess()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (CrashReportActivity.showInstead(this)) return
        pendingPhoto = savedInstanceState?.getString(KEY_PENDING_PHOTO)
            ?.let { name -> PhotoKind.entries.firstOrNull { it.name == name } }
        val handoff = handoff(intent)
        val host = SettingsHost(
            pickPhoto = if (SettingsSupport.hasPhotoPicker(this)) ::pickPhoto else null,
            openBackupFile = if (SettingsSupport.hasDocumentPicker(this)) {
                ::openBackupFile
            } else {
                null
            },
            requestContinueWatchingAccess = ::requestContinueWatchingAccess,
            openPrivacyPolicy = { SettingsSupport.openPrivacyPolicy(this) },
            privacyPolicyUrl = SettingsSupport.privacyPolicyUrl(this),
            versionName = SettingsSupport.versionName(this),
            licenseText = { SettingsSupport.licenseText(this) },
            close = ::finish,
        )
        setContent {
            FrostTheme(container.settingsRepository) {
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                SettingsScreen(
                    uiState = uiState,
                    viewModel = viewModel,
                    host = host,
                    wallpaperPhoto = container.photoStore.file(PhotoKind.Wallpaper).takeIf {
                        uiState.settings.wallpaper == WallpaperStyle.Photo
                    },
                    navigation = rememberSettingsNavigation(
                        initialCategory = handoff?.category ?: SettingsCategory.Apps,
                        initialSubPage = if (handoff == SettingsHandoff.EnterTmdbKey) {
                            SubPage.TmdbKey
                        } else {
                            null
                        },
                    ),
                )
            }
        }
        // Only on first creation: after a configuration change the step has already run.
        if (savedInstanceState == null && handoff != null) run(handoff, host)
    }

    override fun onResume() {
        super.onResume()
        // Access may have changed in Android's settings while Frost was in the background.
        viewModel.refreshAccess()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        pendingPhoto?.let { outState.putString(KEY_PENDING_PHOTO, it.name) }
    }

    private fun run(handoff: SettingsHandoff, host: SettingsHost) {
        when (handoff) {
            SettingsHandoff.PickWallpaper -> host.pickPhoto?.invoke(PhotoKind.Wallpaper)

            SettingsHandoff.PickAvatar -> host.pickPhoto?.invoke(PhotoKind.Avatar)

            SettingsHandoff.ContinueWatchingAccess -> requestContinueWatchingAccess()

            SettingsHandoff.OpenBackupFile -> host.openBackupFile?.invoke()

            // Opened as the first page (see rememberSettingsNavigation above).
            SettingsHandoff.EnterTmdbKey -> Unit
        }
    }

    private fun pickPhoto(kind: PhotoKind) {
        pendingPhoto = kind
        try {
            photoPicker.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
            )
        } catch (e: ActivityNotFoundException) {
            // The picker was there when Settings opened (hasPhotoPicker) but is gone now.
            Log.w(TAG, "No photo picker", e)
            pendingPhoto = null
        }
    }

    private fun openBackupFile() {
        try {
            backupPicker.launch(arrayOf(SettingsSupport.BACKUP_MIME_TYPE))
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "No document picker", e)
        }
    }

    private fun requestContinueWatchingAccess() {
        accessPrompt.launch(viewModel.continueWatchingPermission)
    }

    /** The step Quick Settings handed over, if this launch came through the private alias. */
    private fun handoff(intent: Intent?): SettingsHandoff? {
        if (intent?.component?.className != HANDOFF_ALIAS) return null
        val name = intent.getStringExtra(EXTRA_HANDOFF) ?: return null
        return SettingsHandoff.entries.firstOrNull { it.name == name }
    }

    companion object {
        private const val TAG = "SettingsActivity"
        private const val KEY_PENDING_PHOTO = "pendingPhoto"
        private const val EXTRA_HANDOFF = "app.frostlauncher.extra.SETTINGS_HANDOFF"

        /** The non-exported alias in the manifest; only Frost itself can start it. */
        private const val HANDOFF_ALIAS = "app.frostlauncher.feature.settings.SettingsHandoff"

        fun intent(context: Context): Intent = Intent(context, SettingsActivity::class.java)

        /**
         * Opens Settings on [step]'s category and runs it. Starts afresh even if Settings is
         * already open in the background, so the step always runs.
         */
        fun handoffIntent(context: Context, step: SettingsHandoff): Intent = Intent()
            .setComponent(ComponentName(context.packageName, HANDOFF_ALIAS))
            .putExtra(EXTRA_HANDOFF, step.name)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
    }
}
