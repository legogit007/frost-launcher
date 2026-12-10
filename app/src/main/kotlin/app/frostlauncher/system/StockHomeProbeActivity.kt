package app.frostlauncher.system

import android.app.Activity

/**
 * Opens and closes at once, without drawing anything, so that whatever screen was in front
 * comes back and the TV reports it.
 *
 * Some TVs bind the Home button service only after their own home screen is already showing, so
 * no "window opened" event reaches Frost after a restart. Shortly after each boot the service
 * starts this once ([BootCheck]); if the TV's own home is what comes back, the service opens Frost
 * over it. An input or app the TV resumed at boot is left alone.
 */
class StockHomeProbeActivity : Activity() {

    override fun onResume() {
        super.onResume()
        window.decorView.post { finish() }
    }
}
