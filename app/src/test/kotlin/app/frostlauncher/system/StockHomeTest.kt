package app.frostlauncher.system

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class StockHomeTest {

    private val own = "app.frostlauncher"

    @Test
    fun homeGoingToAnotherLauncher_isStockHome() {
        assertThat(StockHome.of("com.example.tvhome", "com.example.tvhome.Home", own))
            .isEqualTo(StockHome("com.example.tvhome", "com.example.tvhome.Home"))
    }

    @Test
    fun homeGoingToFrost_isNotStockHome() {
        assertThat(StockHome.of(own, "$own.MainActivity", own)).isNull()
    }

    @Test
    fun androidsChooser_isNotStockHome() {
        assertThat(StockHome.of("android", "com.android.internal.app.ResolverActivity", own))
            .isNull()
    }
}
