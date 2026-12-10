package app.frostlauncher.feature.home

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import app.frostlauncher.core.designsystem.GlassDefaults
import app.frostlauncher.core.designsystem.GlassLayout
import app.frostlauncher.core.designsystem.GlassMotion
import app.frostlauncher.core.designsystem.GlassPanel
import app.frostlauncher.core.designsystem.GlassVariant
import app.frostlauncher.core.designsystem.LocalHomeGridMetrics
import com.kyant.backdrop.Backdrop
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/**
 * The dock: a clear glass platter behind the first row of apps that refracts the Featured row
 * above it and catches light along its edges. It follows the first row as the grid scrolls.
 *
 * Positioned with a layout offset, not a draw-time translation, because the glass samples the
 * backdrop by layout position; a translated platter would refract the wrong region.
 *
 * While it slides off the bottom for the full-screen Featured row and back ([dropPx]), the
 * platter is drawn without glass: its dimming and rim only. Moving glass re-blurs the artwork
 * every frame, which on an entry-level Google TV device took the transition's 90th percentile
 * frame from ~31 to ~88 ms. Clear glass is barely blurred, so in motion the two look alike.
 *
 * While it scrolls with the grid it keeps its glass, refraction and all, but not its blur: that
 * alone cost about 6% of a scroll's frames on the same device.
 *
 * The glass refracts the background as it shows around the dock, scroll dimming included. Its own
 * dimming ([dimmed]) makes up only what that dimming doesn't, so the dock is never brighter than
 * the background around it (no clear window over a dimmed background) and looks the same at rest
 * as before: see [dockDimmingShare].
 *
 * @param backgroundDim the black laid over the background behind the dock, 0 to 1.
 * @param isBackgroundBlurred whether the background behind the dock is blurred (or blurring), far
 *   more than the glass's own blur, or changing to another show (sliding or fading): the glass
 *   then goes without its blur, as while scrolling.
 * @param dropPx how far below its place the dock is drawn, in pixels.
 */
@Composable
fun GlassDock(
    backdrop: Backdrop,
    gridState: LazyGridState,
    modifier: Modifier = Modifier,
    dimmed: Boolean = false,
    backgroundDim: () -> Float = { 0f },
    isBackgroundBlurred: () -> Boolean = { false },
    dropPx: () -> Float = { 0f },
) {
    // Clear glass suits surfaces floating over photos and video, and the dock floats over
    // full-screen Featured media with bold, bright tiles on it.
    val metrics = LocalHomeGridMetrics.current
    val shape = remember(metrics) { RoundedCornerShape(metrics.dockCornerRadius) }
    val currentDropPx by rememberUpdatedState(dropPx)
    val currentBackgroundDim by rememberUpdatedState(backgroundDim)
    val currentIsBackgroundBlurred by rememberUpdatedState(isBackgroundBlurred)
    val dimming = remember { { dockDimmingShare(currentBackgroundDim()) } }
    val isSliding by remember { derivedStateOf { currentDropPx() > 0f } }
    // While the grid scrolls, and over the blurred art, the glass goes without its blur (see
    // GlassPanel). Once it can have it again, the blur returns in a few steps rather than all at once, each too small to see; each step
    // costs one frame of blurring, where a smooth fade would cost every frame.
    var blurAmount by remember { mutableFloatStateOf(1f) }
    LaunchedEffect(gridState) {
        snapshotFlow {
            gridState.isScrollInProgress || currentIsBackgroundBlurred()
        }.collectLatest { goesWithoutBlur ->
            if (goesWithoutBlur) {
                blurAmount = 0f
                return@collectLatest
            }
            if (blurAmount == 1f) return@collectLatest
            for (step in 1..GlassMotion.GLASS_BLUR_RETURN_STEPS) {
                delay(GlassMotion.GLASS_BLUR_RETURN_STEP_MILLIS)
                blurAmount = glassBlurReturnAmount(step)
            }
        }
    }
    val platter = modifier
        .offset {
            val firstRowTop = gridState.firstRowTop() ?: return@offset IntOffset.Zero
            IntOffset(0, firstRowTop - GlassLayout.dockTopInset.roundToPx())
        }
        .graphicsLayer {
            alpha = if (gridState.firstRowTop() == null) 0f else 1f
            translationY = currentDropPx()
        }
        .padding(horizontal = GlassLayout.dockSideInset)
        .fillMaxWidth()
        .height(metrics.dockHeight)
    if (isSliding) {
        Box(
            modifier = platter
                .clip(shape)
                .then(
                    if (dimmed) {
                        Modifier.drawBehind {
                            drawRect(GlassDefaults.clearDimming, alpha = dimming())
                        }
                    } else {
                        Modifier
                    },
                )
                .border(GlassDefaults.rimWidth, GlassDefaults.rim, shape),
        )
    } else {
        GlassPanel(
            backdrop = backdrop,
            shape = shape,
            variant = GlassVariant.Clear,
            dimmed = dimmed,
            dimming = dimming,
            blurAmount = { blurAmount },
            modifier = platter,
        ) {}
    }
}

/**
 * Share of the dock's blur shown at [step] (1 to [GlassMotion.GLASS_BLUR_RETURN_STEPS]) of its
 * return. A blur changes the picture most as it starts, so the steps grow (by the square): each
 * changes the glass about as much as the next, measured on the device.
 */
internal fun glassBlurReturnAmount(step: Int): Float {
    val progress = step.toFloat() / GlassMotion.GLASS_BLUR_RETURN_STEPS
    return (progress * progress).coerceIn(0f, 1f)
}

/**
 * Share of the dock's own dimming to draw over a background already dimmed by [backgroundDim].
 *
 * Over the undimmed Featured art the dock dims it fully, to [GlassDefaults.clearDimming]. As the
 * background dims, the dock's own dimming gives way, so the dock never ends up darker than its
 * resting level nor brighter than its surroundings: it shows `min(resting, background)` of the
 * art's brightness.
 */
internal fun dockDimmingShare(backgroundDim: Float): Float {
    val ownDim = GlassDefaults.clearDimming.alpha
    val background = 1f - backgroundDim.coerceIn(0f, 1f)
    if (background <= 0f) return 0f
    // The dock shows background × (1 − ownDim × share); solve for the resting level.
    return ((1f - (1f - ownDim) / background) / ownDim).coerceIn(0f, 1f)
}

/**
 * Top of the first row measured from the top of the grid, or null once it has scrolled out of
 * view. Item offsets start after the content padding (the Featured row), which the layout reports
 * as a negative viewport start offset.
 */
private fun LazyGridState.firstRowTop(): Int? = layoutInfo.let { info ->
    info.visibleItemsInfo.firstOrNull { it.index == 0 }?.offset?.y?.minus(info.viewportStartOffset)
}
