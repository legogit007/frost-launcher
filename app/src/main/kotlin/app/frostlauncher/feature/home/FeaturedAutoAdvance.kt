package app.frostlauncher.feature.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import app.frostlauncher.core.designsystem.GlassMotion
import kotlinx.coroutines.delay

/**
 * Moves the Featured row on to the next show ([onAdvance]) after
 * [GlassMotion.FEATURED_AUTO_ADVANCE_MILLIS] on the same show, while [isActive] and the home
 * screen is in front (resumed). Nothing runs otherwise: no timer while another app, the
 * screensaver or anything else covers the launcher.
 *
 * Any key press starts the time again, so a show never changes just as the user acts.
 *
 * @param selectedIndex the show now featured; a new one, however it came, gets the full time.
 */
@Composable
internal fun FeaturedAutoAdvance(
    isActive: Boolean,
    state: HomeScreenState,
    selectedIndex: Int,
    onAdvance: () -> Unit,
) {
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val runs = isActive && lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
    val currentOnAdvance by rememberUpdatedState(onAdvance)
    // Read here, not by the home screen, so a key press recomposes only this.
    val inputCount = state.inputCount
    LaunchedEffect(runs, inputCount, selectedIndex) {
        if (!runs) return@LaunchedEffect
        delay(GlassMotion.FEATURED_AUTO_ADVANCE_MILLIS)
        currentOnAdvance()
    }
}

/** The show after [index] among [count], back to the first after the last. */
internal fun nextFeaturedIndex(index: Int, count: Int): Int =
    if (count <= 0) 0 else (index + 1).mod(count)
