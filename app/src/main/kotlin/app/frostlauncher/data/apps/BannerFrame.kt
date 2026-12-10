package app.frostlauncher.data.apps

import kotlin.math.roundToInt

/**
 * How a TV banner is fitted into a frame of the tile's shape: the whole banner, centred, with the
 * thin strips its different shape leaves filled by stretching one of its own rows (or columns)
 * outwards. A gradient or picture then runs on to the tile's edge instead of stopping at a band of
 * one colour.
 *
 * The stretched row sits [edgeInset] pixels in from the banner's edge: many banners finish in a
 * thin bevel or anti-aliased line, which would otherwise be stretched into a visible bar. Those
 * outermost rows are covered by the stretch.
 *
 * All values are in pixels of the frame.
 */
internal data class BannerFrame(
    val width: Int,
    val height: Int,
    /** Where the fitted banner sits in the frame, and its size there. */
    val bannerLeft: Int,
    val bannerTop: Int,
    val bannerWidth: Int,
    val bannerHeight: Int,
    /** True if the strips are above and below the banner; false if they are at its sides. */
    val stripsAboveAndBelow: Boolean,
    /** How far in from the banner's edge the stretched row or column is. */
    val edgeInset: Int,
)

/**
 * The [BannerFrame] for a banner of [bannerAspect] (width / height) in a frame of [frameAspect]
 * and [heightPx]; null if the banner is too different in shape for its edges to be stretched
 * cleanly (each strip would be more than [MAX_STRIP_FRACTION] of the frame), or the sizes are not
 * usable. A banner that already has the frame's shape gets a frame without strips.
 */
internal fun bannerFrame(bannerAspect: Float, frameAspect: Float, heightPx: Int): BannerFrame? {
    if (!bannerAspect.isFinite() || bannerAspect <= 0f || !frameAspect.isFinite() ||
        frameAspect <= 0f || heightPx <= 0
    ) {
        return null
    }
    val width = (heightPx * frameAspect).roundToInt()
    val wider = bannerAspect >= frameAspect
    val bannerWidth =
        if (wider) width else (heightPx * bannerAspect).roundToInt().coerceAtMost(width)
    val bannerHeight =
        if (wider) (width / bannerAspect).roundToInt().coerceAtMost(heightPx) else heightPx
    if (bannerWidth <= 0 || bannerHeight <= 0) return null
    val gap = if (wider) heightPx - bannerHeight else width - bannerWidth
    val extent = if (wider) heightPx else width
    // Both strips together; each is about half.
    if (gap > 2 * extent * MAX_STRIP_FRACTION) return null
    val across = if (wider) bannerHeight else bannerWidth
    return BannerFrame(
        width = width,
        height = heightPx,
        bannerLeft = (width - bannerWidth) / 2,
        bannerTop = (heightPx - bannerHeight) / 2,
        bannerWidth = bannerWidth,
        bannerHeight = bannerHeight,
        stripsAboveAndBelow = wider,
        edgeInset = if (gap == 0) {
            0
        } else {
            (across * EDGE_INSET_FRACTION).roundToInt().coerceIn(0, (across - 1) / 2)
        },
    )
}

/**
 * Largest strip, on each side, that is filled by stretching the banner's edge. A 16:9 banner in a
 * 5:3 tile leaves about 3%; much more and anything near the banner's edge would smear.
 */
internal const val MAX_STRIP_FRACTION = 0.05f

/**
 * How far in from the banner's edge, as a share of its height (or width), the stretched row is
 * taken: past a 1–2 dp bevel or anti-aliased edge (some system banners have a 2 px light rim in
 * 180), and close enough to still match the edge's colour.
 */
internal const val EDGE_INSET_FRACTION = 0.015f
