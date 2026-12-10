package app.frostlauncher

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import app.frostlauncher.core.crash.CrashReportActivity
import app.frostlauncher.system.StockHome

class MainActivity : ComponentActivity() {

    private val container by lazy { (application as FrostApplication).container }

    /** Counts Home presses that arrive while the launcher is already showing. */
    private var homePresses by mutableIntStateOf(0)

    /** Quick Settings' Bluetooth button needs Nearby devices; once allowed, it carries on. */
    private val bluetoothPermission = registerForActivityResult(RequestPermission()) { granted ->
        if (granted) container.systemActions.openBluetoothPairing()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // After a crash, show what happened before anything that could crash again.
        if (CrashReportActivity.showInstead(this)) return
        // Opened from an app list rather than as Home: Android makes this a separate instance
        // from the one Home shows, and the next Home press would start that one, losing anything
        // in progress here (such as Edit Home Screen). Hand over to the Home instance instead.
        if (savedInstanceState == null && isAppListLaunch(intent)) {
            startActivity(homeIntent(this))
            finish()
            return
        }
        setContent {
            FrostTheme(container.settingsRepository) {
                LauncherApp(
                    homePresses = homePresses,
                    quickSettings = container.quickSettingsCoordinator,
                    appSwitcher = container.appSwitcherCoordinator,
                )
            }
        }
        // Compose covers every pixel; the window's own background would be one more full-screen
        // fill each frame. The theme's black background still shows while the launcher starts.
        window.setBackgroundDrawable(null)
        if (savedInstanceState == null) handleBluetoothPermissionRequest(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.hasCategory(Intent.CATEGORY_HOME)) {
            homePresses++
        }
        handleBluetoothPermissionRequest(intent)
    }

    private fun handleBluetoothPermissionRequest(intent: Intent) {
        if (intent.action == ACTION_REQUEST_BLUETOOTH_PERMISSION &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        ) {
            bluetoothPermission.launch(Manifest.permission.BLUETOOTH_CONNECT)
        }
    }

    companion object {
        private const val ACTION_REQUEST_BLUETOOTH_PERMISSION =
            "app.frostlauncher.action.REQUEST_BLUETOOTH_PERMISSION"

        /**
         * Shows the Frost home screen, the way the remote's Home button does.
         *
         * Where Android's Home goes to the TV's own launcher anyway ([StockHome]), Frost opens
         * as an ordinary task: started as Home (ACTION_MAIN with CATEGORY_HOME), it would become
         * Android's home process, and Android then blocks the TV launcher's own starts, such as
         * the remote's app buttons (seen as BAL_BLOCK on Android 14). The category alone still
         * marks it as a Home press for [onNewIntent].
         */
        fun homeIntent(context: Context): Intent {
            val intent = Intent(context, MainActivity::class.java)
                .addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return if (StockHome.resolve(context) == null) {
                intent.setAction(Intent.ACTION_MAIN)
            } else {
                intent
            }
        }

        /** A launch from an app list (or `am start`): MAIN, but not as Home. */
        private fun isAppListLaunch(intent: Intent?): Boolean =
            intent?.action == Intent.ACTION_MAIN && !intent.hasCategory(Intent.CATEGORY_HOME)

        /**
         * Brings the launcher forward to show the Nearby devices prompt, which needs an Activity
         * (Quick Settings over another app is an overlay window).
         */
        fun bluetoothPermissionIntent(context: Context): Intent =
            Intent(context, MainActivity::class.java)
                .setAction(ACTION_REQUEST_BLUETOOTH_PERMISSION)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
