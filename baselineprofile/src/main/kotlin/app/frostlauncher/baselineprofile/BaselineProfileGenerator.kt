package app.frostlauncher.baselineprofile

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Records the code Frost runs on a cold start (the Startup Profile, also used to lay out the
 * dex) and while browsing the home screen (added to the Baseline Profile).
 *
 * Run with `./gradlew :app:generateBaselineProfile` on a connected Android TV (Android 13+ or
 * rooted). Output: app/src/release/generated/baselineProfiles/.
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {

    @get:Rule
    val rule = BaselineProfileRule()

    /** Cold start to a settled home screen: the Startup Profile, and part of the Baseline. */
    @Test
    fun startup() = rule.collect(
        packageName = targetPackage,
        includeInStartupProfile = true,
    ) {
        pressHome()
        startHome()
        waitForHome()
    }

    /** Browsing the home screen and Quick Settings: Baseline Profile only. */
    @Test
    fun browse() = rule.collect(packageName = targetPackage) {
        pressHome()
        startHome()
        waitForHome()
        browseHome()
    }
}
