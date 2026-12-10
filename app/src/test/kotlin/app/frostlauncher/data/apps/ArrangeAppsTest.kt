package app.frostlauncher.data.apps

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ArrangeAppsTest {

    private val a = LaunchableApp("a", "Main", "A")
    private val b = LaunchableApp("b", "Main", "B")
    private val c = LaunchableApp("c", "Main", "C")

    private val settings = LaunchableApp(
        packageName = "launcher",
        activityName = "Settings",
        label = "Frost Settings",
        isRemovable = false,
        isLauncherSettings = true,
    )

    @Test
    fun settingsTile_goesLastWithoutASavedOrder() {
        assertThat(arrangeApps(listOf(settings, a, b), saved = null))
            .containsExactly(a, b, settings).inOrder()
    }

    @Test
    fun settingsTile_goesAfterNewAppsWhenTheOrderDoesntPlaceIt() {
        assertThat(arrangeApps(listOf(settings, a, b, c), saved = listOf(b.id, a.id)))
            .containsExactly(b, a, c, settings).inOrder()
    }

    @Test
    fun settingsTile_staysWhereTheUserPutIt() {
        assertThat(arrangeApps(listOf(settings, a, b), saved = listOf(a.id, settings.id, b.id)))
            .containsExactly(a, settings, b).inOrder()
    }

    @Test
    fun withoutASavedOrder_keepsTheGivenOrder() {
        assertThat(arrangeApps(listOf(a, b, c), saved = null)).containsExactly(a, b, c).inOrder()
    }

    @Test
    fun followsTheSavedOrder() {
        assertThat(arrangeApps(listOf(a, b, c), saved = listOf(c.id, a.id, b.id)))
            .containsExactly(c, a, b).inOrder()
    }

    @Test
    fun newApps_goAtTheEnd() {
        assertThat(arrangeApps(listOf(a, b, c), saved = listOf(c.id, a.id)))
            .containsExactly(c, a, b).inOrder()
    }

    @Test
    fun uninstalledApps_areSkipped() {
        assertThat(arrangeApps(listOf(a, c), saved = listOf(c.id, b.id, a.id)))
            .containsExactly(c, a).inOrder()
    }
}
