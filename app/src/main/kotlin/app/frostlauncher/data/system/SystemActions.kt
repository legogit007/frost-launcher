package app.frostlauncher.data.system

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.app.SearchManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.util.Log

/** Device-level actions offered by Quick Settings. */
interface SystemActions {

    /** Puts the TV in standby. Does nothing unless the Home button service is enabled. */
    fun sleep()

    /**
     * Quick Settings' Power Off: standby where Android lets the service do that (Android 9 and
     * later), else the system's power menu.
     */
    fun powerOff() = sleep()

    fun openSettings()

    fun openNetworkSettings()

    fun openSoundSettings()

    fun openAccessibilitySettings()

    /** Opens Google TV's accessory pairing, asking for the Nearby devices permission first. */
    fun openBluetoothPairing()

    /** Opens Google TV's search, the screen the remote's Assistant button opens. */
    fun openSearch()

    /** Opens Google TV's search for [query], which lists the apps that have it. */
    fun searchFor(query: String)

    /** Opens the Google Home panel that Google TV shows for smart home devices. */
    fun openGoogleHome()

    /** Whether this TV has the Google Home panel (Google TV); elsewhere its tab is left out. */
    val hasGoogleHome: Boolean get() = true

    /** Opens Android's accessibility settings, where the Home button service is turned on. */
    fun openHomeButtonSettings()
}

/**
 * Opens system screens through intents and sleeps through the accessibility service: a
 * sideloaded app has no other permitted way to turn the screen off.
 *
 * TVs differ in which screens they have (Google TV's accessory pairing and Google Home panel
 * aren't on other Android TVs or Fire TV), so each screen falls back to a more general one, and
 * finally to the TV's own Settings. Activities are started and caught, not looked up first:
 * starting needs no package visibility, a lookup would.
 *
 * @param requestBluetoothPermission shows the system's Nearby devices permission prompt, which
 *   needs an Activity; [openBluetoothPairing] calls it until the permission is granted.
 */
class AndroidSystemActions(
    private val context: Context,
    private val requestBluetoothPermission: () -> Unit,
) : SystemActions {

    /** Set while the Home button service is connected. */
    var accessibilityService: AccessibilityService? = null

    override fun sleep() {
        // The lock-screen action exists from Android 9; before that there is no permitted way
        // for a sideloaded app to put the TV in standby, so the Sleep Timer can't either.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            Log.w(TAG, "Sleep unavailable before Android 9")
            return
        }
        val performed = accessibilityService
            ?.performGlobalAction(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN)
            ?: false
        if (!performed) Log.w(TAG, "Sleep unavailable: Home button service not connected")
    }

    override fun powerOff() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            sleep()
            return
        }
        val performed = accessibilityService
            ?.performGlobalAction(AccessibilityService.GLOBAL_ACTION_POWER_DIALOG)
            ?: false
        if (!performed) Log.w(TAG, "Power menu unavailable: Home button service not connected")
    }

    override fun openSettings() {
        start(Settings.ACTION_SETTINGS)
    }

    override fun openNetworkSettings() = startSettings(
        Settings.ACTION_WIFI_SETTINGS,
        Settings.ACTION_WIRELESS_SETTINGS,
    )

    override fun openSoundSettings() = startSettings(Settings.ACTION_SOUND_SETTINGS)

    override fun openAccessibilitySettings() = startSettings(Settings.ACTION_ACCESSIBILITY_SETTINGS)

    override fun openBluetoothPairing() {
        if (!hasActivity(ACTION_CONNECT_INPUT)) {
            // No Google TV pairing screen (other Android TVs, Fire TV): the TV's Bluetooth
            // settings, which ask for no permission.
            startSettings(Settings.ACTION_BLUETOOTH_SETTINGS)
            return
        }
        // Google TV's pairing screen is guarded by BLUETOOTH_CONNECT, which exists from
        // Android 12; before that there's nothing to ask for.
        val granted = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) {
            requestBluetoothPermission()
        } else if (!start(ACTION_CONNECT_INPUT)) {
            startSettings(Settings.ACTION_BLUETOOTH_SETTINGS)
        }
    }

    override fun openSearch() {
        // The Assistant's search on Google TV; Android's global search elsewhere.
        if (!start(Intent.ACTION_ASSIST)) start(ACTION_GLOBAL_SEARCH)
    }

    override fun searchFor(query: String) {
        val search = Intent(ACTION_GLOBAL_SEARCH).putExtra(SearchManager.QUERY, query)
        // Without a search that takes a query, the search screen itself.
        if (!start(search, ACTION_GLOBAL_SEARCH)) openSearch()
    }

    override fun openGoogleHome() {
        start(ACTION_OPEN_SMART_HOME)
    }

    override val hasGoogleHome: Boolean by lazy { hasActivity(ACTION_OPEN_SMART_HOME) }

    override fun openHomeButtonSettings() = openAccessibilitySettings()

    /** Opens the first of [actions] this TV has, or else the TV's own Settings. */
    private fun startSettings(vararg actions: String) {
        if (actions.none(::start)) start(Settings.ACTION_SETTINGS)
    }

    private fun start(action: String): Boolean = start(Intent(action), action)

    /**
     * Whether an activity answers [action]. Only for actions listed in the manifest's
     * `<queries>`, which make the answering apps visible.
     */
    private fun hasActivity(action: String): Boolean {
        val intent = Intent(action)
        val packageManager = context.packageManager
        val match = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.resolveActivity(
                intent,
                PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()),
            )
        } else {
            @Suppress("DEPRECATION")
            packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        }
        return match != null
    }

    /** Returns false if nothing could open [intent]. */
    private fun start(intent: Intent, description: String): Boolean = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: ActivityNotFoundException) {
        Log.w(TAG, "No activity for $description", e)
        false
    } catch (e: SecurityException) {
        Log.w(TAG, "Not allowed to open $description", e)
        false
    }

    private companion object {
        const val TAG = "AndroidSystemActions"

        /** Android's global search ([SearchManager.INTENT_ACTION_GLOBAL_SEARCH]). */
        const val ACTION_GLOBAL_SEARCH = SearchManager.INTENT_ACTION_GLOBAL_SEARCH

        /** Google TV's "Pair accessory" screen (TV Settings' AddAccessoryActivity). */
        const val ACTION_CONNECT_INPUT = "com.google.android.intent.action.CONNECT_INPUT"

        /**
         * Google TV's Google Home panel (SmartHomeMainActivity in the system's dreamx package),
         * exported with no permission.
         */
        const val ACTION_OPEN_SMART_HOME =
            "com.google.android.libraries.tv.smarthome.intent.action.OPEN_SMART_HOME"
    }
}
