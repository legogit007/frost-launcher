package app.frostlauncher.core.designsystem

import android.provider.Settings
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.InfiniteRepeatableSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp

/**
 * Motion tokens, tuned by eye on a 1080p TV.
 *
 * - Focused: the item scales up, lifts with a drop shadow, catches the light and gently sways.
 * - Pressed: the item returns to its unfocused size, its shadow a little farther from the
 *   content than at rest, for instant feedback.
 * - After a period of inactivity, out-of-focus content dims and the focused item expands.
 * - The sway is meant to be almost unnoticeable.
 * - Motion is brief, cancellable and optional ([rememberReduceMotion]).
 */
object GlassMotion {

    /** A focused tile grows by a fifth. */
    const val FOCUSED_SCALE = 1.2f

    /** A pressed item is the same size as an unfocused one. */
    const val PRESSED_SCALE = 1f

    /** Shadow elevation of a focused tile. */
    val focusedElevation: Dp = 24.dp

    /**
     * Share of [focusedElevation] kept while pressed: the shadow sits a little farther away than
     * at rest and closer than when focused.
     */
    const val PRESSED_ELEVATION_FRACTION = 0.35f

    /** Peak tilt of the idle sway, in degrees. */
    const val SWAY_DEGREES = 2.5f

    /** Inactivity before out-of-focus content dims and the focused tile expands. */
    const val IDLE_TIMEOUT_MILLIS = 8_000L

    /** Extra scale on the focused tile while idle, multiplied with [FOCUSED_SCALE]. */
    const val IDLE_EXTRA_SCALE = 1.05f

    /** Black laid over out-of-focus tiles while idle. */
    const val IDLE_DIM = 0.45f

    /** Focus lift and settle, quick with a hint of overshoot. */
    val focusSpring: AnimationSpec<Float> = spring(
        dampingRatio = 0.72f,
        stiffness = Spring.StiffnessMediumLow,
    )

    /** With reduced motion nothing is elastic, so the overshoot goes. */
    val reducedFocusSpring: AnimationSpec<Float> = spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow,
    )

    /** Background dimming as focus leaves or returns to the Featured row. */
    val dimSpring: AnimationSpec<Float> = spring(stiffness = Spring.StiffnessLow)

    /** Drives the sway; a phase running 0 → 2π, read through sine. */
    val swayLoop: InfiniteRepeatableSpec<Float> = infiniteRepeatable(
        animation = tween(durationMillis = 6_400, easing = LinearEasing),
        repeatMode = RepeatMode.Restart,
    )

    /** Other apps sliding aside as Edit Home Screen moves one. */
    val reorderSpring: FiniteAnimationSpec<IntOffset> = spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow,
        visibilityThreshold = IntOffset.VisibilityThreshold,
    )

    /**
     * The dock sliding off the bottom as the Featured row goes full screen, and back. Quick, so
     * the artwork is never left waiting on it.
     */
    val stepAsideSpec: AnimationSpec<Float> = tween(
        durationMillis = 200,
        easing = FastOutSlowInEasing,
    )

    /**
     * Moving between shows in the full-screen Featured row: the next show slides in over the one
     * before, easing in and out.
     */
    val featuredSlideSpec: AnimationSpec<Float> = tween(
        durationMillis = 550,
        easing = FastOutSlowInEasing,
    )

    /** The full-screen Featured row's details fading in or out. */
    val featuredDetailsFadeSpec: AnimationSpec<Float> = tween(durationMillis = 250)

    /**
     * Select shows the full-screen Featured row's summary for this long without input, and
     * choosing between its buttons keeps it this long: time to read and decide.
     */
    const val FEATURED_DETAILS_SELECT_HOLD_MILLIS = 5_000L

    /** Moving between shows keeps a summary that is showing for this long after the move. */
    const val FEATURED_DETAILS_MOVE_HOLD_MILLIS = 2_000L

    /**
     * With the dock up, the Featured row moves on to the next show after this long on one show
     * without a key press.
     */
    const val FEATURED_AUTO_ADVANCE_MILLIS = 10_000L

    /**
     * The dock's blur returns once it stops moving in this many steps, this far apart: about a
     * quarter of a second, in steps too small to see.
     */
    const val GLASS_BLUR_RETURN_STEPS = 5
    const val GLASS_BLUR_RETURN_STEP_MILLIS = 50L

    /** Grid scrolling between rows. */
    val scrollSpring: AnimationSpec<Float> = spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow,
    )
}

/**
 * True when motion should be reduced: the user chose [MotionPreference.Reduced], or turned
 * animations off system-wide (Android's "Remove animations" sets the animator duration scale
 * to 0).
 */
@Composable
fun rememberReduceMotion(): Boolean {
    val preference = LocalMotionPreference.current
    val resolver = LocalContext.current.contentResolver
    return remember(resolver, preference) {
        preference == MotionPreference.Reduced ||
            Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}
