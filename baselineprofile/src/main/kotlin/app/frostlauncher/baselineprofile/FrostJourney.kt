package app.frostlauncher.baselineprofile

import android.content.ComponentName
import android.content.Intent
import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until

/** The launcher under test; the Gradle plugin passes the built app's id. */
internal val targetPackage: String =
    InstrumentationRegistry.getArguments().getString("targetAppId")
        ?: error("targetAppId not passed as instrumentation runner arg")

private const val UI_TIMEOUT_MS = 10_000L

/** How long focus and Quick Settings animations get to settle between steps. */
private const val SETTLE_MS = 400L

/**
 * Starts Frost the way the remote's Home button does. A plain launcher intent (MAIN without
 * HOME) would hand over to the Home instance and finish, which isn't the path users take.
 */
internal fun MacrobenchmarkScope.startHome() {
    val home = Intent(Intent.ACTION_MAIN)
        .addCategory(Intent.CATEGORY_HOME)
        .setComponent(ComponentName(packageName, "app.frostlauncher.MainActivity"))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    startActivityAndWait(home)
}

/** Waits for the app grid (a focused tile) and the Continue watching row. */
internal fun MacrobenchmarkScope.waitForHome() {
    check(device.wait(Until.hasObject(By.pkg(targetPackage).focused(true)), UI_TIMEOUT_MS)) {
        "The app grid never took focus"
    }
    // The Featured row's Resume button: present whenever there's something to resume.
    device.wait(Until.hasObject(By.pkg(targetPackage).desc("Resume")), UI_TIMEOUT_MS)
}

/**
 * The common journey: across and down the grid (it scrolls, the dock steps its blur), back to
 * the dock, up into the full-screen Featured row and across its shows, back down, then Quick
 * Settings and out. Only D-pad moves and Back, never Select, so nothing launches or changes.
 */
internal fun MacrobenchmarkScope.browseHome() {
    repeat(4) { press(KEY_RIGHT) }
    repeat(3) { press(KEY_DOWN) }
    repeat(2) { press(KEY_LEFT) }
    repeat(3) { press(KEY_UP) }
    repeat(4) { press(KEY_LEFT) }

    // From the dock, Up enters the full-screen Featured row; Left/Right only change shows.
    press(KEY_UP, settleMs = 1_000)
    repeat(2) { press(KEY_RIGHT, settleMs = 800) }
    repeat(2) { press(KEY_LEFT, settleMs = 800) }
    press(KEY_DOWN, settleMs = 1_000)

    openQuickSettings()
    repeat(2) { press(KEY_DOWN) }
    repeat(2) { press(KEY_UP) }
    press(KEY_BACK, settleMs = 1_000)
}

/**
 * Quick Settings opens on a held Home button, which only the accessibility service sees
 * (injected keys skip it). The profiling build adds a broadcast that toggles it instead.
 */
private fun MacrobenchmarkScope.openQuickSettings() {
    device.executeShellCommand(
        "am broadcast -a $targetPackage.profiling.TOGGLE_QUICK_SETTINGS -p $targetPackage",
    )
    device.waitForIdle()
    Thread.sleep(1_000)
}

private fun MacrobenchmarkScope.press(keyCode: Int, settleMs: Long = SETTLE_MS) {
    device.pressKeyCode(keyCode)
    Thread.sleep(settleMs)
}

private const val KEY_UP = 19
private const val KEY_DOWN = 20
private const val KEY_LEFT = 21
private const val KEY_RIGHT = 22
private const val KEY_BACK = 4
