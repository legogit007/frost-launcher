package app.frostlauncher.core.designsystem

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp

/** Layout metrics for the home screen, on the 1920×1080 pt design canvas. */
object GlassLayout {

    val screenWidth: Dp = 1920.pt
    val screenHeight: Dp = 1080.pt

    /** Primary content stays 80 pt from the sides of the screen. */
    val safeAreaHorizontal: Dp = 80.pt

    /** Primary content stays 60 pt from the top and bottom of the screen. */
    val safeAreaVertical: Dp = 60.pt

    /** Column counts the home grid offers; [DEFAULT_GRID_COLUMNS] is the design reference. */
    val GRID_COLUMN_CHOICES: List<Int> = listOf(4, 5, 6)
    const val DEFAULT_GRID_COLUMNS = 6

    /** From each screen edge to the first and last tile. */
    const val APP_GRID_SIDE_MARGIN_PT = 90f
    val appGridSideMargin: Dp = APP_GRID_SIDE_MARGIN_PT.pt

    /** Between tiles in a row. */
    const val APP_GRID_COLUMN_SPACING_PT = 48f
    val appGridColumnSpacing: Dp = APP_GRID_COLUMN_SPACING_PT.pt

    /** Between grid rows; whole points keep tiles on whole pixels on a 1080p TV. */
    val appGridRowSpacing: Dp = 110.pt

    /** Tiles are landscape, 5:3. */
    const val APP_TILE_ASPECT_RATIO = 5f / 3f

    /** Android icon height as a fraction of tile height, for apps without a TV banner. */
    const val APP_TILE_ICON_FRACTION = 0.5f

    /**
     * With the dock showing, the second row starts 79 pt below the dock row rather than the
     * [appGridRowSpacing] gap, so 26 pt of it peeks above the screen edge.
     */
    val secondRowLift: Dp = 31.pt

    /** The dock platter reaches 39 pt above the first row of tiles and 41 pt below it. */
    val dockTopInset: Dp = 39.pt
    val dockBottomInset: Dp = 41.pt

    /** From the dock's edge to the screen's edge. */
    val dockSideInset: Dp = 46.pt

    /** The show's title art, aligned with the tiles' left edge. */
    val featuredTitleTop: Dp = 83.pt

    /** The time and profile capsule. */
    val clockTop: Dp = 57.pt
    val clockEnd: Dp = 58.pt
    val clockHeight: Dp = 60.pt

    /** A round profile picture, 5 pt inside the capsule's right end. */
    val clockAvatarSize: Dp = 50.pt
    val clockAvatarInset: Dp = 5.pt

    /** The time starts 24 pt inside the capsule and ends 12 pt before the picture. */
    val clockTimeStartPadding: Dp = 24.pt
    val clockTimeAvatarSpacing: Dp = 12.pt

    /** Featured artwork fills the screen; it is decoded at the design canvas size in pixels. */
    val featuredArtworkWidth: Dp = 1920.pt
    val featuredArtworkHeight: Dp = 1080.pt

    /**
     * Once focus leaves the dock row, the grid scrolls so the dock row's tiles start 99 pt from
     * the top, with the rows below it in view.
     */
    val scrolledDockRowTop: Dp = 99.pt
}

/**
 * The parts of the home grid that depend on how many columns it has. Tiles share the width left
 * between the side margins, and the dock row keeps its bottom edge in the same place, so the
 * Featured row above it gives up or gains the difference.
 *
 * With [GlassLayout.DEFAULT_GRID_COLUMNS] columns, tiles are 250×150 pt.
 */
@Immutable
class HomeGridMetrics(val columns: Int) {

    private val tileWidthPt: Float = (
        1920f - 2 * GlassLayout.APP_GRID_SIDE_MARGIN_PT -
            (columns - 1) * GlassLayout.APP_GRID_COLUMN_SPACING_PT
        ) / columns
    private val tileHeightPt: Float = tileWidthPt * 3f / 5f
    private val tileCornerPt: Float = tileWidthPt * TILE_CORNER_PT / TILE_REFERENCE_WIDTH_PT

    val tileWidth: Dp = tileWidthPt.pt
    val tileHeight: Dp = tileHeightPt.pt

    /** 29 pt on a 250 pt tile, scaled with the tile. */
    val tileCornerRadius: Dp = tileCornerPt.pt
    val tileShape = RoundedCornerShape(tileCornerRadius)

    /** Top of the dock row: its tiles end 105 pt above the screen's bottom edge. */
    val firstRowTop: Dp = (DOCK_ROW_BOTTOM_PT - tileHeightPt).pt

    val dockHeight: Dp = GlassLayout.dockTopInset + tileHeight + GlassLayout.dockBottomInset

    /**
     * 57 pt with 29 pt tile corners: concentric with a focused tile (its radius at focus scale
     * plus the gap to the dock's edge), scaled with the tile.
     */
    val dockCornerRadius: Dp = (tileCornerPt * DOCK_CORNER_PT / TILE_CORNER_PT).pt

    /** The "press up for full screen" hint sits 88 pt above the dock platter. */
    val featuredHintTop: Dp = firstRowTop - GlassLayout.dockTopInset - FEATURED_HINT_ABOVE_DOCK

    /** Distance from one row's top to the next. */
    val rowPitch: Dp = tileHeight + GlassLayout.appGridRowSpacing

    override fun equals(other: Any?): Boolean = other is HomeGridMetrics && other.columns == columns

    override fun hashCode(): Int = columns

    private companion object {
        const val TILE_REFERENCE_WIDTH_PT = 250f
        const val TILE_CORNER_PT = 29f
        const val DOCK_CORNER_PT = 57f
        const val DOCK_ROW_BOTTOM_PT = 975f
        val FEATURED_HINT_ABOVE_DOCK = 88.pt
    }
}

/** The home grid's metrics for the user's column choice. */
val LocalHomeGridMetrics = staticCompositionLocalOf {
    HomeGridMetrics(GlassLayout.DEFAULT_GRID_COLUMNS)
}
