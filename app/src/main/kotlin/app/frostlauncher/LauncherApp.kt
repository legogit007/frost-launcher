package app.frostlauncher

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.frostlauncher.feature.appswitcher.AppSwitcherCoordinator
import app.frostlauncher.feature.appswitcher.AppSwitcherRoute
import app.frostlauncher.feature.appswitcher.AppSwitcherViewModel
import app.frostlauncher.feature.home.HomeRoute
import app.frostlauncher.feature.home.rememberHomeScreenState
import app.frostlauncher.feature.quicksettings.QuickSettingsCoordinator
import app.frostlauncher.feature.quicksettings.QuickSettingsRoute
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter

/**
 * The launcher's root: the home screen, with Quick Settings floating above it and, after a double
 * press of Home, the recent-apps switcher over everything. The home screen is recorded into a
 * backdrop layer that Quick Settings' glass samples, and while the switcher is open, into a layer
 * its home screen card draws.
 *
 * @param homePresses increments each time Home is pressed while the launcher is showing.
 */
@Composable
fun LauncherApp(
    homePresses: Int,
    quickSettings: QuickSettingsCoordinator,
    appSwitcher: AppSwitcherCoordinator,
) {
    val homeState = rememberHomeScreenState()
    val backdrop = rememberLayerBackdrop()
    val isQuickSettingsOpen by quickSettings.isOpenInLauncher.collectAsStateWithLifecycle()
    val switcherRequest by appSwitcher.request.collectAsStateWithLifecycle()
    val switcherViewModel: AppSwitcherViewModel = viewModel(factory = AppSwitcherViewModel.Factory)
    val switcherState by switcherViewModel.uiState.collectAsStateWithLifecycle()
    val homeLayer = rememberGraphicsLayer()
    // Once the switcher's opaque background covers the home screen, it isn't drawn in place;
    // it is only recorded for the switcher's home screen card.
    var isHomeCovered by remember { mutableStateOf(false) }

    // Back from App info or anywhere else: apps force stopped meanwhile leave the switcher.
    LifecycleResumeEffect(switcherViewModel) {
        switcherViewModel.refresh()
        onPauseOrDispose {}
    }
    // When the switcher closes, hand focus back to the tile that had it.
    LaunchedEffect(appSwitcher, homeState) {
        appSwitcher.request
            .drop(1)
            .filter { it == null }
            .collect { homeState.restoreFocus() }
    }

    LifecycleResumeEffect(quickSettings) {
        quickSettings.isLauncherResumed = true
        onPauseOrDispose {
            quickSettings.isLauncherResumed = false
            quickSettings.closeInLauncher()
        }
    }
    // Home closes Quick Settings first; HomeRoute also returns the grid to the top.
    LaunchedEffect(homePresses) { quickSettings.closeInLauncher() }
    // When Quick Settings closes, hand focus back to the tile that had it.
    LaunchedEffect(quickSettings, homeState) {
        quickSettings.isOpenInLauncher
            .drop(1)
            .filter { isOpen -> !isOpen }
            .collect { homeState.restoreFocus() }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawWithContent {
                    if (switcherRequest == null) {
                        drawContent()
                    } else {
                        homeLayer.record { this@drawWithContent.drawContent() }
                        if (!isHomeCovered) drawLayer(homeLayer)
                    }
                },
        ) {
            HomeRoute(
                homePresses = homePresses,
                isQuickSettingsOpen = isQuickSettingsOpen,
                state = homeState,
                modifier = Modifier.layerBackdrop(backdrop),
            )
        }
        AnimatedVisibility(
            visible = isQuickSettingsOpen,
            enter = slideInHorizontally(panelSpring) { it / PANEL_TRAVEL_DIVISOR } + fadeIn(),
            exit = slideOutHorizontally(panelSpring) { it / PANEL_TRAVEL_DIVISOR } + fadeOut(),
        ) {
            BackHandler { quickSettings.closeInLauncher() }
            QuickSettingsRoute(
                backdrop = backdrop,
                onDismiss = quickSettings::closeInLauncher,
                // Read as focus moves, so the grid can take focus back as soon as it closes.
                holdsFocus = { quickSettings.isOpenInLauncher.value },
            )
        }
        switcherRequest?.let { request ->
            key(request) {
                AppSwitcherRoute(
                    request = request,
                    state = switcherState,
                    viewModel = switcherViewModel,
                    coordinator = appSwitcher,
                    homeLayer = homeLayer,
                    onCovering = { isHomeCovered = it },
                )
            }
        }
    }
}

/** By eye: the panel glides in from a quarter of the screen width away. */
private const val PANEL_TRAVEL_DIVISOR = 4

private val panelSpring = spring<IntOffset>(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = Spring.StiffnessMediumLow,
    visibilityThreshold = IntOffset.VisibilityThreshold,
)
