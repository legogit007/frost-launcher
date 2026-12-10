package app.frostlauncher.feature.home

import androidx.compose.animation.core.animate
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.clearAndSetSemantics
import app.frostlauncher.core.designsystem.GlassMotion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Moving between shows in the full-screen Featured row. The next show slides in over the one
 * before, from the side it lies on: its leading edge crosses the screen while its artwork moves
 * only part of that way, so the picture is mostly uncovered in place; its title and details travel
 * with the edge. The show before drifts a little the other way as it is covered.
 *
 * Everything is a draw-time clip and translation, so a slide never relayouts, recomposes or
 * renders anything offscreen.
 */
@Stable
class FeaturedSlide {

    /** The show being covered, while a slide runs; null otherwise. */
    var from by mutableStateOf<ContinueWatchingItem?>(null)
        private set

    /** 1 when the next show comes in from the right, -1 when the previous one comes from the left. */
    var direction by mutableIntStateOf(1)
        private set

    /** 0 as the slide starts, 1 once the new show covers the screen. */
    var progress by mutableFloatStateOf(1f)
        private set

    private var job: Job? = null
    private var generation = 0

    /**
     * Slides from [from] to the show that becomes current in the same frame. Call it before
     * making the new show current, so no frame shows the new show without the slide. A slide
     * already running is replaced by this one.
     */
    fun start(scope: CoroutineScope, from: ContinueWatchingItem, direction: Int) {
        job?.cancel()
        val token = ++generation
        this.from = from
        this.direction = direction
        progress = 0f
        job = scope.launch {
            try {
                animate(0f, 1f, animationSpec = GlassMotion.featuredSlideSpec) { value, _ ->
                    progress = value
                }
            } finally {
                // A newer slide has taken over; leave its state alone.
                if (generation == token) {
                    this@FeaturedSlide.from = null
                    progress = 1f
                }
            }
        }
    }
}

/**
 * Where everything is drawn [progress] of the way through a slide across a screen [width] pixels
 * wide, moving in [direction] (1 = the next show enters from the right).
 *
 * The new show covers the screen from [edge] to the side it enters from; the show before keeps
 * the rest. Shifts are horizontal, in pixels.
 */
internal data class SlideFrame(
    val edge: Float,
    val direction: Int,
    val incomingArtShift: Float,
    val incomingContentShift: Float,
    val outgoingArtShift: Float,
    val outgoingContentShift: Float,
)

internal fun slideFrame(progress: Float, direction: Int, width: Float): SlideFrame {
    val p = progress.coerceIn(0f, 1f)
    val remaining = width * (1f - p)
    val covered = width * p
    return SlideFrame(
        edge = if (direction > 0) remaining else covered,
        direction = direction,
        incomingArtShift = direction * remaining * INCOMING_ART_TRAVEL,
        incomingContentShift = direction * remaining,
        outgoingArtShift = -direction * covered * OUTGOING_ART_DRIFT,
        outgoingContentShift = -direction * covered * OUTGOING_CONTENT_DRIFT,
    )
}

/** Clips to the part of the screen this side of the slide's edge and shifts what is drawn. */
internal fun Modifier.featuredSlideLayer(
    slide: FeaturedSlide?,
    incoming: Boolean,
    isArtwork: Boolean,
): Modifier = drawWithContent {
    val from = slide?.from
    if (from == null) {
        drawContent()
        return@drawWithContent
    }
    val frame = slideFrame(slide.progress, slide.direction, size.width)
    val shift = when {
        incoming && isArtwork -> frame.incomingArtShift
        incoming -> frame.incomingContentShift
        isArtwork -> frame.outgoingArtShift
        else -> frame.outgoingContentShift
    }
    // The incoming show holds the side it enters from; the one before holds the other.
    val holdsRight = incoming == (frame.direction > 0)
    val left = if (holdsRight) frame.edge else 0f
    val right = if (holdsRight) size.width else frame.edge
    clipRect(left = left, top = 0f, right = right, bottom = size.height) {
        translate(left = shift) { this@drawWithContent.drawContent() }
    }
}

/**
 * Draws [content] for [item] and, while a slide runs, for the show it is covering. Each show
 * keeps its own composition (keyed by id) as it changes from incoming to outgoing, so nothing
 * reloads mid-slide.
 *
 * While no slide runs, the [neighbors] (the shows either side) are composed too but not drawn,
 * so a slide starts with its page already built: building it in the slide's first frame took
 * that frame past 40 ms on an entry-level Google TV device.
 */
@Composable
internal fun FeaturedPages(
    item: ContinueWatchingItem,
    slide: FeaturedSlide?,
    modifier: Modifier = Modifier,
    neighbors: List<ContinueWatchingItem> = emptyList(),
    content: @Composable BoxScope.(page: ContinueWatchingItem) -> Unit,
) {
    val from = slide?.from?.takeIf { it.item.id != item.item.id }
    val drawn = listOfNotNull(from, item)
    val hidden = if (from == null) {
        neighbors.filter { neighbor -> drawn.none { it.item.id == neighbor.item.id } }
    } else {
        emptyList()
    }
    Box(modifier = modifier.fillMaxSize()) {
        (hidden + drawn).forEach { page ->
            val isHidden = page !in drawn
            key(page.item.id) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (isHidden) {
                                Modifier
                                    .clearAndSetSemantics {}
                                    .drawWithContent {}
                            } else {
                                Modifier.featuredSlideLayer(
                                    slide,
                                    incoming = page === item,
                                    isArtwork = false,
                                )
                            },
                        ),
                ) {
                    content(page)
                }
            }
        }
    }
}

/**
 * The shows either side of [index] in [items]. With [wrapNext], the first show counts as the one
 * after the last, so a slide from the last show back to the first starts with its page built.
 */
internal fun neighborsOf(
    items: List<ContinueWatchingItem>,
    index: Int,
    wrapNext: Boolean = false,
): List<ContinueWatchingItem> {
    val next = items.getOrNull(index + 1)
        ?: items.firstOrNull()?.takeIf { wrapNext && index > 0 && index == items.lastIndex }
    return listOfNotNull(items.getOrNull(index - 1), next).distinctBy { it.item.id }
}

/** The incoming artwork moves this share of the edge's travel: it is mostly uncovered in place. */
private const val INCOMING_ART_TRAVEL = 0.3f

/** The covered artwork drifts this share of the screen the other way. */
private const val OUTGOING_ART_DRIFT = 0.1f

/** The covered show's title and details drift this share of the screen the other way. */
private const val OUTGOING_CONTENT_DRIFT = 0.45f
