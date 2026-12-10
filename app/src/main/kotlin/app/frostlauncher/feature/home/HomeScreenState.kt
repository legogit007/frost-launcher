package app.frostlauncher.feature.home

import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import app.frostlauncher.core.designsystem.GlassLayout

/** Scroll and focus state of the home screen, hoisted so Home and Back can reset it. */
@Stable
class HomeScreenState(val gridState: LazyGridState) {

    internal val firstTileFocusRequester = FocusRequester()
    internal val gridFocusRequester = FocusRequester()

    /** Index of the focused app. */
    var focusedIndex by mutableIntStateOf(0)
        internal set

    /** Columns in the grid, kept current by the home screen. */
    var columns by mutableIntStateOf(GlassLayout.DEFAULT_GRID_COLUMNS)
        internal set

    /** True while focus is in the first row, where the Featured row is fully visible. */
    val isTopRowFocused: Boolean
        get() = focusedIndex < columns

    /** True while an app is being moved in Edit Home Screen. */
    var isEditing by mutableStateOf(false)
        internal set

    /** True while focus rests in the dock row with the Featured row above it (not editing). */
    val isAtDock: Boolean
        get() = isTopRowFocused && !isEditing

    /** True while Home is ending Edit Home Screen to return to the top. */
    internal var isLeavingForTop = false

    /** The open app menu, if any. */
    var menu by mutableStateOf<AppMenuRequest?>(null)
        internal set

    /** Focus target for entering the full-screen Featured row from the dock row. */
    internal val featuredFocusRequester = FocusRequester()

    /** True while the Featured row carousel has focus; the dock steps aside to reveal it. */
    var isFeaturedFocused by mutableStateOf(false)
        internal set

    /**
     * True after a period without remote input: out-of-focus content dims and the focused tile
     * expands.
     */
    var isIdle by mutableStateOf(false)
        internal set

    /** Counts remote key presses; each one restarts the inactivity timer. */
    internal var inputCount by mutableIntStateOf(0)
        private set

    internal fun onUserInput() {
        inputCount++
        isIdle = false
    }

    /** Index of the show the Featured row carousel is presenting. */
    var featuredIndex by mutableIntStateOf(0)
        internal set

    /** Scrolls back to the Featured row and focuses the first app, as Home does. */
    suspend fun returnToTop() {
        try {
            gridState.animateScrollToItem(0)
            firstTileFocusRequester.requestFocus()
        } finally {
            isLeavingForTop = false
        }
    }

    /** Moves focus back into the grid, onto the tile that last had it. */
    fun restoreFocus() {
        gridFocusRequester.requestFocus()
    }
}

@Composable
fun rememberHomeScreenState(): HomeScreenState {
    val gridState = rememberLazyGridState()
    return remember(gridState) { HomeScreenState(gridState) }
}
