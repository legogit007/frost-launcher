package app.frostlauncher.core.designsystem

import androidx.compose.ui.unit.dp
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class HomeGridMetricsTest {

    @Test
    fun sixColumns_matchTheReferenceLayout() {
        val metrics = HomeGridMetrics(6)
        assertThat(metrics.tileWidth).isEqualTo(250.pt)
        assertThat(metrics.tileHeight).isEqualTo(150.pt)
        assertThat(metrics.tileCornerRadius).isEqualTo(29.pt)
        assertThat(metrics.firstRowTop).isEqualTo(825.pt)
        assertThat(metrics.dockHeight).isEqualTo(230.pt)
        assertThat(metrics.dockCornerRadius).isEqualTo(57.pt)
        assertThat(metrics.featuredHintTop).isEqualTo(698.pt)
        assertThat(metrics.rowPitch).isEqualTo(260.pt)
    }

    @Test
    fun everyChoice_fillsTheRowBetweenTheMargins() {
        GlassLayout.GRID_COLUMN_CHOICES.forEach { columns ->
            val metrics = HomeGridMetrics(columns)
            val rowWidth = metrics.tileWidth * columns +
                GlassLayout.appGridColumnSpacing * (columns - 1) +
                GlassLayout.appGridSideMargin * 2
            assertThat(rowWidth.value).isWithin(0.01f).of(GlassLayout.screenWidth.value)
        }
    }

    @Test
    fun everyChoice_keepsTheDockRowBottomInPlace() {
        GlassLayout.GRID_COLUMN_CHOICES.forEach { columns ->
            val metrics = HomeGridMetrics(columns)
            assertThat((metrics.firstRowTop + metrics.tileHeight).value)
                .isWithin(0.01f).of(975.pt.value)
            assertThat(metrics.featuredHintTop).isGreaterThan(0.dp)
        }
    }
}
