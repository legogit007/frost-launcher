package app.frostlauncher.feature.appswitcher

import app.frostlauncher.core.designsystem.pt
import kotlin.math.abs
import kotlin.math.min

/**
 * Switcher measurements, on the 1920×1080 pt canvas (tuned on device). The focused card is a
 * 16:9 picture of the app, centred vertically and a little right of centre; older apps stack
 * behind it to the left, and the next newer card (the home screen, at the end) lies over it to
 * the right.
 */
internal object AppSwitcherMetrics {
    val cardWidth = 1404.pt
    val cardHeight = 790.pt
    val cardCornerRadius = 20.pt

    /** The focused card's left edge. */
    val focusedLeft = 329.pt

    /** The card under the focused one shows this much at its left... */
    val firstStackStep = 190.pt

    /** ...and each one under that, this much more. */
    val stackStep = 75.pt

    /** The app's small artwork and name sit this far above the card, inset by [labelInset]. */
    val labelGap = 23.pt
    val labelInset = 24.pt
    val labelIconWidth = 107.pt
    val labelIconHeight = 60.pt
    val labelIconCornerRadius = 10.pt
    val labelTextGap = 21.pt

    /** Each card under the focused one is this much smaller... */
    const val STACK_SCALE_STEP = 0.033f

    /** ...and dimmer, up to [MAX_STACK_DIM]. */
    const val FIRST_STACK_DIM = 0.5f
    const val STACK_DIM_STEP = 0.15f
    const val MAX_STACK_DIM = 0.85f

    /** The newer card at the right is a touch larger, as if nearer, and dimmed a little. */
    const val NEWER_SCALE = 1.03f
    const val NEWER_DIM = 0.25f
}

/** How a card is drawn, relative to the focused card's place. */
internal data class CardPlacement(
    /** From the focused card's left edge to this card's, in pixels. */
    val offsetX: Float,
    val scale: Float,
    /** 0 is full brightness; 1 is black. */
    val dim: Float,
    /** The app's name above the card: cards stacked under another show only their artwork. */
    val nameAlpha: Float = 1f,
)

/**
 * Where a card [distance] places to the right of the focused one sits. [distance] is fractional
 * while the row moves, and every value changes continuously, so the row glides between cards.
 */
internal fun cardPlacement(
    distance: Float,
    cardWidthPx: Float,
    firstStackStepPx: Float,
    stackStepPx: Float,
): CardPlacement {
    if (distance >= 0f) {
        val toNext = min(distance, 1f)
        return CardPlacement(
            offsetX = distance * cardWidthPx,
            scale = 1f + (AppSwitcherMetrics.NEWER_SCALE - 1f) * toNext,
            dim = AppSwitcherMetrics.NEWER_DIM * toNext,
        )
    }
    val depth = abs(distance)
    val offsetX = if (depth <= 1f) {
        -depth * firstStackStepPx
    } else {
        -firstStackStepPx - (depth - 1f) * stackStepPx
    }
    val dim = if (depth <= 1f) {
        AppSwitcherMetrics.FIRST_STACK_DIM * depth
    } else {
        AppSwitcherMetrics.FIRST_STACK_DIM + AppSwitcherMetrics.STACK_DIM_STEP * (depth - 1f)
    }
    return CardPlacement(
        offsetX = offsetX,
        scale = 1f - AppSwitcherMetrics.STACK_SCALE_STEP * depth,
        dim = dim.coerceAtMost(AppSwitcherMetrics.MAX_STACK_DIM),
        nameAlpha = (1f - depth).coerceAtLeast(0f),
    )
}
