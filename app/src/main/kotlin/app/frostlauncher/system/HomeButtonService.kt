package app.frostlauncher.system

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.ViewConfiguration
import android.view.accessibility.AccessibilityEvent
import app.frostlauncher.FrostApplication
import app.frostlauncher.FrostTheme
import app.frostlauncher.MainActivity
import app.frostlauncher.feature.quicksettings.QuickSettingsRoute
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Answers the remote's Home button, which the device otherwise sends to its own launcher.
 *
 * Press: go to the Frost home screen. Press twice: open the recent-apps switcher. Hold: toggle
 * Quick Settings. Only the Home key is consumed; every other key passes through untouched, so
 * Back reaches Quick Settings' own window, which leaves its Sleep Timer menu or closes. The
 * service reads no window content.
 *
 * The service hears when an app's window opens: only the event's package and class names, never
 * its content. That keeps the switcher's list of apps opened since the TV started ([RecentApps],
 * in memory only) and tells it which app Home was pressed in. Where Android sends Home to the
 * TV's own launcher ([StockHome]) and "Open Frost after restart" is on, the same events show when
 * that launcher's home screen opens, and Frost opens over it, so a restart lands on Frost too.
 */
class HomeButtonService : AccessibilityService() {

    private val container by lazy { (application as FrostApplication).container }
    private val handler = Handler(Looper.getMainLooper())
    private val overlay by lazy { AccessibilityOverlay(this) }

    private val scope = MainScope()
    private var settingsWatch: Job? = null
    private var appsWatch: Job? = null

    /** The TV's own launcher, if Home goes there, whether or not Frost opens over it. */
    private var stockHomePackage: String? = null

    /** The TV's own home screen Frost opens over, or null while that's off or not needed. */
    private var stockHome: StockHome? = null

    /**
     * Packages with a TV launch point, other than Frost: the apps the switcher can list. Null
     * until the first list arrives, a moment after Frost starts; meanwhile every app opening is
     * noted, and the switcher leaves out any that turn out to have no launch point.
     */
    @Volatile
    private var appPackages: Set<String>? = null

    /** The app in front, as far as window events tell; null for Frost or the TV's home screen. */
    private var currentApp: String? = null

    /** The app Home was last pressed in, for the switcher a second press opens. */
    private var appLeftByHome: String? = null

    private val doublePress = DoublePress(ViewConfiguration.getDoubleTapTimeout().toLong())

    /** Whether the current Home press has already acted as a hold. */
    private var holdHandled = false
    private val onHold = Runnable {
        holdHandled = true
        doublePress.onHold()
        toggleQuickSettings()
    }

    override fun onServiceConnected() {
        container.androidSystemActions.accessibilityService = this
        stockHomePackage = StockHome.resolve(this)?.packageName
        appsWatch?.cancel()
        appsWatch = scope.launch {
            container.appsRepository.getAppsStream().collect { apps ->
                appPackages = apps.mapTo(HashSet()) { it.packageName } - packageName
            }
        }
        settingsWatch?.cancel()
        settingsWatch = scope.launch {
            container.settingsRepository.settings
                .map { it.openOverStockHome }
                .distinctUntilChanged()
                .collect(::watchStockHome)
        }
    }

    override fun onUnbind(intent: Intent?): Boolean {
        settingsWatch?.cancel()
        appsWatch?.cancel()
        stockHome = null
        handler.removeCallbacks(onHold)
        overlay.dismiss()
        container.androidSystemActions.accessibilityService = null
        return super.onUnbind(intent)
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode != KeyEvent.KEYCODE_HOME) return false
        onHomeKey(event)
        return true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val eventPackage = event.packageName?.toString() ?: return
        val home = stockHome
        when {
            home != null && eventPackage == home.packageName &&
                event.className == home.activityName -> {
                currentApp = null
                goHome()
            }

            // Only an activity's window brings its app to the front. Apps also report other
            // windows (panels, dialogs), sometimes while another app is in front.
            !isActivity(eventPackage, event.className) -> Unit

            // Frost's own screens. Its Quick Settings overlay is no activity, and floats over an app.
            eventPackage == packageName -> currentApp = null

            eventPackage == stockHomePackage -> currentApp = null

            // Dialogs, the keyboard and other windows without a launch point leave it as it is.
            appPackages?.contains(eventPackage) != false -> {
                currentApp = eventPackage
                container.recentApps.onOpened(eventPackage)
            }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onInterrupt() = Unit

    /** Activities already looked up, as "package/class". */
    private val activities = HashMap<String, Boolean>()

    private fun isActivity(packageName: String, className: CharSequence?): Boolean {
        if (className == null) return false
        return activities.getOrPut("$packageName/$className") {
            val component = ComponentName(packageName, className.toString())
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    packageManager.getActivityInfo(
                        component,
                        PackageManager.ComponentInfoFlags.of(0),
                    )
                } else {
                    @Suppress("DEPRECATION")
                    packageManager.getActivityInfo(component, 0)
                }
                true
            } catch (e: PackageManager.NameNotFoundException) {
                false
            }
        }
    }

    private fun onHomeKey(event: KeyEvent) {
        when (event.action) {
            KeyEvent.ACTION_DOWN -> if (event.repeatCount == 0) {
                holdHandled = false
                doublePress.onDown(event.eventTime)
                handler.postDelayed(onHold, ViewConfiguration.getLongPressTimeout().toLong())
            }

            KeyEvent.ACTION_UP -> {
                handler.removeCallbacks(onHold)
                when {
                    holdHandled -> Unit

                    doublePress.onPress(event.eventTime) -> openAppSwitcher()

                    else -> {
                        appLeftByHome = currentApp
                        goHome()
                    }
                }
            }
        }
    }

    /**
     * The second press of a double press: the first already went home, so the switcher opens over
     * Frost's home screen, starting at the app Home was pressed in.
     */
    private fun openAppSwitcher() {
        overlay.dismiss()
        container.quickSettingsCoordinator.closeInLauncher()
        container.appSwitcherCoordinator.open(fromPackage = appLeftByHome)
        if (!container.quickSettingsCoordinator.isLauncherResumed) {
            // The first press's home screen hasn't come forward (or something covered it).
            startActivity(MainActivity.homeIntent(this))
        }
    }

    private fun toggleQuickSettings() {
        val coordinator = container.quickSettingsCoordinator
        when {
            coordinator.isLauncherResumed -> coordinator.toggleInLauncher()

            overlay.isShowing -> overlay.dismiss()

            else -> overlay.show {
                FrostTheme(container.settingsRepository) {
                    QuickSettingsRoute(backdrop = null, onDismiss = overlay::dismiss)
                }
            }
        }
    }

    /**
     * Opens Frost over the TV's own home screen while [enabled] and Home goes there. Shortly after
     * a boot, also checks once whether that home
     * screen is already showing, for TVs that bind this service after it appeared.
     */
    private fun watchStockHome(enabled: Boolean) {
        val home = if (enabled) StockHome.resolve(this) else null
        stockHome = home
        if (home != null && BootCheck(this).claim()) {
            startActivity(
                Intent(this, StockHomeProbeActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION),
            )
        }
    }

    private fun goHome() {
        overlay.dismiss()
        container.appSwitcherCoordinator.close()
        startActivity(MainActivity.homeIntent(this))
    }
}
