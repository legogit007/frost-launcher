package app.frostlauncher.profiling

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.frostlauncher.FrostApplication

/**
 * Toggles Quick Settings over the launcher, as holding Home does. Only in the build that
 * generates the Baseline Profile: injected key events skip the Home button service.
 */
class QuickSettingsToggleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val coordinator = (context.applicationContext as FrostApplication)
            .container.quickSettingsCoordinator
        if (coordinator.isLauncherResumed) coordinator.toggleInLauncher()
    }
}
