package app.frostlauncher.data.apps

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class RecentAppsTest {

    @Test
    fun onOpened_putsTheAppFirstOnce() {
        val recent = RecentApps()

        recent.onOpened("com.example.a")
        recent.onOpened("com.example.b")
        recent.onOpened("com.example.a")

        assertThat(
            recent.packages.value,
        ).containsExactly("com.example.a", "com.example.b").inOrder()
    }

    @Test
    fun onOpened_keepsOnlyTheNewest() {
        val recent = RecentApps(maxSize = 2)

        recent.onOpened("com.example.a")
        recent.onOpened("com.example.b")
        recent.onOpened("com.example.c")

        assertThat(
            recent.packages.value,
        ).containsExactly("com.example.c", "com.example.b").inOrder()
    }

    @Test
    fun remove_dropsTheApp() {
        val recent = RecentApps()
        recent.onOpened("com.example.a")
        recent.onOpened("com.example.b")

        recent.remove("com.example.a")

        assertThat(recent.packages.value).containsExactly("com.example.b")
    }

    @Test
    fun ignore_leavesTheListAsItIsUntilStopped() {
        val recent = RecentApps()
        recent.onOpened("com.example.a")
        recent.onOpened("com.example.settings")
        recent.onOpened("com.example.b")

        recent.ignore("com.example.settings")
        recent.onOpened("com.example.settings")

        assertThat(recent.packages.value)
            .containsExactly("com.example.b", "com.example.settings", "com.example.a").inOrder()

        recent.stopIgnoring()
        recent.onOpened("com.example.settings")

        assertThat(recent.packages.value.first()).isEqualTo("com.example.settings")
    }
}
