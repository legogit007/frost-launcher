package app.frostlauncher.feature.appswitcher

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.frostlauncher.core.designsystem.rememberReduceMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The switcher wired to its [AppSwitcherViewModel] and [AppSwitcherCoordinator], while [request]
 * is open. [state] comes from the view model, collected by the launcher all along so the cards
 * are there the moment the switcher opens.
 */
@Composable
fun AppSwitcherRoute(
    request: AppSwitcherRequest,
    state: AppSwitcherUiState,
    viewModel: AppSwitcherViewModel,
    coordinator: AppSwitcherCoordinator,
    homeLayer: GraphicsLayer,
    onCovering: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val reduceMotion = rememberReduceMotion()
    var closingApp by remember(request) { mutableStateOf<String?>(null) }

    // On opening, and on coming back from App info: stopped apps leave, a card left up drops back.
    LifecycleResumeEffect(request) {
        viewModel.refresh()
        closingApp = null
        onPauseOrDispose {}
    }

    AppSwitcher(
        apps = state.apps,
        initialPackage = request.fromPackage,
        homeLayer = homeLayer,
        onCovering = onCovering,
        closingApp = closingApp,
        loadArtwork = viewModel::loadArtwork,
        onOpenApp = { app ->
            coordinator.close()
            viewModel.open(app)
        },
        onCloseApp = { app ->
            closingApp = app.packageName
            scope.launch {
                // App info opens once the card has risen away.
                if (!reduceMotion) delay(LIFT_MILLIS)
                if (!viewModel.close(app)) closingApp = null
            }
        },
        onStayHome = coordinator::close,
        onBack = {
            coordinator.close()
            state.apps.firstOrNull { it.packageName == request.fromPackage }?.let(viewModel::open)
        },
        modifier = modifier,
    )
}

/** As long as the card takes to rise off the screen. */
internal const val LIFT_MILLIS = 280L
