package app.frostlauncher.system

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import androidx.core.content.edit

/**
 * Decides when the Home button service checks, once per boot, whether the TV's own home screen
 * is already showing ([StockHomeProbeActivity]).
 */
class BootCheck(private val context: Context) {

    private val preferences =
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)

    /**
     * True the first time it's asked within [WINDOW_MILLIS] of a boot; records that boot, so the
     * check runs at most once per boot even if Frost then crashes.
     */
    fun claim(): Boolean {
        val bootCount = Settings.Global.getInt(
            context.contentResolver,
            Settings.Global.BOOT_COUNT,
            UNKNOWN_BOOT,
        )
        val due = isDue(
            sinceBootMillis = SystemClock.elapsedRealtime(),
            bootCount = bootCount,
            lastCheckedBoot = preferences.getInt(KEY_LAST_CHECKED_BOOT, UNKNOWN_BOOT),
        )
        if (due) preferences.edit(commit = true) { putInt(KEY_LAST_CHECKED_BOOT, bootCount) }
        return due
    }

    companion object {
        /** Long enough for a slow TV to bind accessibility services after it starts. */
        const val WINDOW_MILLIS = 3 * 60 * 1000L
        private const val UNKNOWN_BOOT = -1

        /** Not in launcher_settings.xml: device state, so it stays out of backups. */
        private const val PREFERENCES = "home_button_state"
        private const val KEY_LAST_CHECKED_BOOT = "lastCheckedBoot"

        internal fun isDue(sinceBootMillis: Long, bootCount: Int, lastCheckedBoot: Int): Boolean =
            sinceBootMillis < WINDOW_MILLIS &&
                (bootCount == UNKNOWN_BOOT || bootCount != lastCheckedBoot)
    }
}
