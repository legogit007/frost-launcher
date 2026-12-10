package app.frostlauncher.feature.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.frostlauncher.core.designsystem.GlassLayout
import app.frostlauncher.core.designsystem.GlassMotion
import app.frostlauncher.core.designsystem.HomeGridMetrics
import app.frostlauncher.core.designsystem.LocalHomeGridMetrics
import app.frostlauncher.core.designsystem.pt
import app.frostlauncher.core.designsystem.rememberReduceMotion
import app.frostlauncher.data.apps.AppArtwork
import app.frostlauncher.data.apps.LaunchableApp
import app.frostlauncher.feature.homebutton.HomeButtonDisclosure
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

/**
 * The home screen wired to its [HomeViewModel].
 *
 * @param homePresses increments each time Home is pressed while the launcher is showing.
 * @param isQuickSettingsOpen hides the time capsule, whose place Quick Settings' header takes.
 */
@Composable
fun HomeRoute(
    homePresses: Int,
    isQuickSettingsOpen: Boolean,
    modifier: Modifier = Modifier,
    state: HomeScreenState = rememberHomeScreenState(),
    viewModel: HomeViewModel = viewModel(factory = HomeViewModel.Factory),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isHomeButtonEnabled by viewModel.isHomeButtonEnabled.collectAsStateWithLifecycle()
    val showHomeButtonPrompt by viewModel.showHomeButtonPrompt.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val columns = LocalHomeGridMetrics.current.columns

    // The launcher is the root: Back and Home both return to the top instead of leaving. Home
    // also closes an app's menu and keeps an arrangement being edited.
    BackHandler { scope.launch { state.returnToTop() } }
    LaunchedEffect(homePresses) {
        if (homePresses == 0) return@LaunchedEffect
        state.menu = null
        if (state.isEditing) {
            state.isLeavingForTop = true
            viewModel.saveEditing()
            // Return only once the kept order is on screen, so the first app is the right one.
            viewModel.uiState.first { (it as? HomeUiState.Ready)?.editingAppId == null }
            withFrameNanos {}
        }
        state.returnToTop()
    }

    HomeScreen(
        uiState = uiState,
        onAppClick = viewModel::onAppClick,
        onResumeClick = viewModel::onResumeClick,
        loadArtwork = viewModel::loadArtwork,
        onEditHomeScreen = viewModel::startEditing,
        onHideApp = viewModel::onHideApp,
        onDeleteApp = viewModel::onDeleteApp,
        onOpenInStore = viewModel::onOpenInStore,
        onMoveEditing = { offset -> viewModel.moveEditing(offset, columns) },
        onSaveEditing = viewModel::saveEditing,
        onCancelEditing = viewModel::cancelEditing,
        modifier = modifier,
        state = state,
        showHomeButtonNotice = !isHomeButtonEnabled,
        showClock = !isQuickSettingsOpen,
        showHomeButtonPrompt = showHomeButtonPrompt && !isQuickSettingsOpen,
        isQuickSettingsOpen = isQuickSettingsOpen,
        onHomeButtonPromptAgree = viewModel::onHomeButtonPromptAgree,
        onHomeButtonPromptNotNow = viewModel::onHomeButtonPromptNotNow,
    )
}

/**
 * The home screen: the Featured row (Continue watching, or the wallpaper when there is nothing
 * to resume) fills the screen behind a grid of apps whose first row sits on a glass dock. Pressing
 * up from the dock enters the full-screen Featured row, where the dock slides away and Resume
 * appears. With the dock up, the Featured row moves on to the next show by itself every few
 * seconds ([FeaturedAutoAdvance]), unless the user turned that off.
 *
 * Holding Select on an app opens its menu ([AppMenu]). In Edit Home Screen the held app moves
 * with the remote; Select keeps the new arrangement and Back puts it back.
 *
 * @param showHomeButtonNotice whether to say, under the clock, that the Home button service is off.
 * @param showClock whether to show the time capsule and anything under it.
 * @param showHomeButtonPrompt whether to show the Home button disclosure over everything.
 * @param isQuickSettingsOpen Quick Settings covers the home screen: the Featured row holds still.
 */
@Composable
fun HomeScreen(
    uiState: HomeUiState,
    onAppClick: (LaunchableApp) -> Unit,
    onResumeClick: (ContinueWatchingItem) -> Unit,
    loadArtwork: (LaunchableApp) -> Flow<AppArtwork?>,
    modifier: Modifier = Modifier,
    onEditHomeScreen: (LaunchableApp) -> Unit = {},
    onHideApp: (LaunchableApp) -> Unit = {},
    onDeleteApp: (LaunchableApp) -> Unit = {},
    onOpenInStore: (LaunchableApp) -> Unit = {},
    onMoveEditing: (offset: Int) -> Unit = {},
    onSaveEditing: () -> Unit = {},
    onCancelEditing: () -> Unit = {},
    state: HomeScreenState = rememberHomeScreenState(),
    showHomeButtonNotice: Boolean = false,
    showClock: Boolean = true,
    showHomeButtonPrompt: Boolean = false,
    isQuickSettingsOpen: Boolean = false,
    onHomeButtonPromptAgree: () -> Unit = {},
    onHomeButtonPromptNotNow: () -> Unit = {},
) {
    val ready = uiState as? HomeUiState.Ready
    val look = ready?.look ?: HomeLook()
    val metrics = LocalHomeGridMetrics.current
    SideEffect { state.columns = metrics.columns }
    val continueWatching =
        rememberShowArt(rememberRecommendationArt(ready?.continueWatching.orEmpty()))
    val shelfIndex = state.featuredIndex.coerceIn(0, (continueWatching.size - 1).coerceAtLeast(0))
    val editingAppId = ready?.editingAppId
    SideEffect { state.isEditing = editingAppId != null }
    val isShelfVisible = (state.isTopRowFocused && editingAppId == null) || state.isFeaturedFocused
    // The dock refracts the background as it shows (blur and dimming included); the clock and the
    // other glass at the top refract only the art, which stays still while they fade away.
    val shelfBackdrop = rememberLayerBackdrop()
    val artBackdrop = rememberLayerBackdrop()
    val menu = state.menu
    val menuBackdrop = rememberLayerBackdrop()

    // Once focus leaves the first row, the Featured row recedes behind the grid. An open app menu
    // dims everything but itself and the held app.
    val backgroundDim by animateFloatAsState(
        targetValue = 1f - (1f - if (isShelfVisible) 0f else SCROLLED_BACKGROUND_DIM) *
            (1f - if (menu != null) MENU_BACKGROUND_DIM else 0f),
        animationSpec = GlassMotion.dimSpring,
        label = "backgroundDim",
    )
    // While the carousel has focus, the dock slides off the bottom to reveal the artwork.
    val stepAside by animateFloatAsState(
        targetValue = if (state.isFeaturedFocused) 1f else 0f,
        animationSpec = GlassMotion.stepAsideSpec,
        label = "stepAside",
    )
    val featuredSlide = remember { FeaturedSlide() }
    // True while the Featured art fades from one photo to another (an app's update, or moving on
    // with reduced motion).
    var isFeaturedArtFading by remember { mutableStateOf(false) }
    val reduceMotion = rememberReduceMotion()
    val scope = rememberCoroutineScope()
    // Full screen starts with the artwork alone. Select shows the show's summary and buttons;
    // moving between shows while it shows keeps it a little longer; then it fades away.
    var featuredDetails by remember { mutableStateOf(FeaturedDetailsRequest()) }
    var isFeaturedMoreInfoOpen by remember { mutableStateOf(false) }
    val showFeaturedDetails = featuredDetails.isShown && state.isFeaturedFocused
    LaunchedEffect(featuredDetails, state.isFeaturedFocused, isFeaturedMoreInfoOpen) {
        if (!state.isFeaturedFocused) {
            // Leaving full screen: it starts clean next time.
            if (featuredDetails.isShown) featuredDetails = FeaturedDetailsRequest()
            return@LaunchedEffect
        }
        // More Info is reading time: the summary under it stays until it closes.
        if (!featuredDetails.isShown || isFeaturedMoreInfoOpen) return@LaunchedEffect
        delay(featuredDetails.holdMillis)
        featuredDetails = FeaturedDetailsRequest()
    }
    val featuredDetailsAlpha by animateFloatAsState(
        targetValue = if (showFeaturedDetails) 1f else 0f,
        animationSpec = GlassMotion.featuredDetailsFadeSpec,
        label = "featuredDetails",
    )
    val backgroundBlur by animateFloatAsState(
        targetValue = if (isShelfVisible) 0f else 1f,
        animationSpec = GlassMotion.dimSpring,
        label = "backgroundBlur",
    )
    val isBlurFading by remember { derivedStateOf { backgroundBlur > 0f && backgroundBlur < 1f } }
    val isBlurred by remember { derivedStateOf { backgroundBlur >= 1f } }
    val shelfAlpha by animateFloatAsState(
        targetValue = if (isShelfVisible) 1f else 0f,
        animationSpec = GlassMotion.dimSpring,
        label = "shelfAlpha",
    )
    val clockAlpha by animateFloatAsState(
        targetValue = if (showClock) 1f else 0f,
        animationSpec = GlassMotion.dimSpring,
        label = "clockAlpha",
    )
    // The dock's glass is the costliest thing on screen. Once fully stepped aside it leaves
    // composition: a transparent glass layer still renders its blur and refraction every frame.
    val isDockHidden by remember { derivedStateOf { stepAside >= 1f } }

    // Moves to [target] in the Featured row, sliding the show in from [direction] (1 = from the
    // right). The slide starts first, so no frame shows the new show without it.
    fun showFeatured(target: Int, direction: Int) {
        val from = continueWatching.getOrNull(shelfIndex)
        if (from != null && !reduceMotion) {
            featuredSlide.start(scope = scope, from = from, direction = direction)
        }
        state.featuredIndex = target
    }
    val autoAdvances = look.autoAdvanceFeatured && continueWatching.size > 1
    // The shows whose pages are built ahead of a slide; moving on by itself goes from the last
    // show back to the first.
    val featuredNeighbors = neighborsOf(continueWatching, shelfIndex, wrapNext = autoAdvances)
    FeaturedAutoAdvance(
        // Only on the home screen as it rests: the dock up, nothing open over it.
        isActive = autoAdvances && state.isAtDock && !state.isFeaturedFocused && menu == null &&
            !showHomeButtonPrompt && !isQuickSettingsOpen,
        state = state,
        selectedIndex = shelfIndex,
        onAdvance = {
            showFeatured(nextFeaturedIndex(shelfIndex, continueWatching.size), direction = 1)
        },
    )

    LaunchedEffect(state.inputCount) {
        delay(GlassMotion.IDLE_TIMEOUT_MILLIS)
        state.isIdle = true
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onPreviewKeyEvent {
                state.onUserInput()
                false
            },
    ) {
        // Everything under an open app menu, recorded so the menu's glass can refract the apps
        // beneath it as well as the background. Recorded only while a menu is open.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (menu != null) Modifier.layerBackdrop(menuBackdrop) else Modifier),
        ) {
            // What the dock refracts: the background exactly as it shows around the dock, blur
            // and dimming included. Anything that changes here makes the dock's glass redraw that
            // frame, so only the scroll's blur and dimming fade here, while the dock moves (and
            // redraws) anyway. The glass at the top refracts only the art inside ([artBackdrop]),
            // which these fades leave alone.
            val selected = continueWatching.getOrNull(shelfIndex)
            Box(modifier = Modifier.fillMaxSize().layerBackdrop(shelfBackdrop)) {
                Box(modifier = Modifier.fillMaxSize().layerBackdrop(artBackdrop)) {
                    if (selected != null) {
                        FeaturedArtwork(
                            item = selected,
                            blurred = isBlurred,
                            slide = featuredSlide,
                            neighbors = featuredNeighbors,
                            onFadingChange = { isFeaturedArtFading = it },
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        HomeWallpaper(
                            style = look.wallpaper,
                            photo = look.wallpaperPhoto,
                            photoVersion = look.photoVersion,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
                // Once the grid scrolls, the art blurs (a copy blurred once, when it loads), fading
                // in over the sharp art; once it is complete the art itself switches, unseen under
                // the opaque copy, and the copy goes. At rest one image is drawn. Outside the
                // backdrop the glass would show the sharp art through the fading blur, then snap.
                if (selected != null && isBlurFading) {
                    FeaturedArtwork(
                        item = selected,
                        blurred = true,
                        backed = false,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                alpha = backgroundBlur
                                compositingStrategy = CompositingStrategy.ModulateAlpha
                            },
                    )
                }
                // One opaque rectangle, so fading it per draw blends exactly like fading a
                // composited layer, without rendering a full-screen offscreen layer every frame
                // it is dimmed. Outside the backdrop the glass would stay bright over the dimmed
                // background, like a window cut into it.
                Spacer(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = backgroundDim
                            compositingStrategy = CompositingStrategy.ModulateAlpha
                        }
                        .background(Color.Black),
                )
            }
            if (selected != null) {
                // Behind the full-screen details only; once they fade the artwork is clean. Above
                // the backdrop: it fades while the Resume button's glass sits still.
                FeaturedScrim(
                    alpha = { stepAside * featuredDetailsAlpha },
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (ready != null && ready.apps.isNotEmpty()) {
                val dockDrop = with(LocalDensity.current) {
                    (
                        GlassLayout.screenHeight - metrics.firstRowTop + GlassLayout.dockTopInset +
                            DOCK_DROP_CLEARANCE
                        ).toPx()
                }
                if (!isDockHidden) {
                    GlassDock(
                        backdrop = shelfBackdrop,
                        gridState = state.gridState,
                        // Clear glass over bright content gets a dimming layer. Show artwork is an
                        // arbitrary photo, so assume it may be bright; the wallpaper is dark and
                        // already scrimmed at the bottom, so it needs none.
                        dimmed = selected != null,
                        backgroundDim = { backgroundDim },
                        // Over the blurred art its own slight blur can't be seen: it goes, and
                        // with it the costliest pass, while the art blurs and stays blurred. The
                        // wallpaper never blurs. Nor can it be seen over art sliding past or fading
                        // to another photo, which would otherwise be re-blurred every frame.
                        isBackgroundBlurred = {
                            selected != null && (
                                backgroundBlur > 0f || featuredSlide.from != null ||
                                    isFeaturedArtFading
                                )
                        },
                        // Slides off the bottom with its row; see GlassDock for how it stays cheap.
                        dropPx = { stepAside * dockDrop },
                    )
                }
                if (!isDockHidden) {
                    val overlayAlpha = { shelfAlpha * (1f - stepAside) }
                    FeaturedHomeOverlay(
                        item = selected,
                        modifier = Modifier.graphicsLayer { alpha = overlayAlpha() },
                    )
                    val cornerAlpha = { overlayAlpha() * clockAlpha }
                    if (look.showClock) {
                        HomeClock(
                            backdrop = artBackdrop,
                            look = look,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .graphicsLayer { alpha = cornerAlpha() },
                        )
                    }
                    if (showHomeButtonNotice) {
                        HomeButtonNotice(
                            backdrop = artBackdrop,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .graphicsLayer { alpha = cornerAlpha() },
                        )
                    }
                }
                if (continueWatching.isNotEmpty()) {
                    PrefetchFeaturedArtwork(continueWatching)
                    FeaturedCarousel(
                        items = continueWatching,
                        selectedIndex = shelfIndex,
                        onSelectedIndexChange = { target ->
                            showFeatured(target, direction = if (target > shelfIndex) 1 else -1)
                        },
                        onResume = onResumeClick,
                        onMoveDown = state::restoreFocus,
                        focusRequester = state.featuredFocusRequester,
                        slide = featuredSlide,
                        isDetailsShown = showFeaturedDetails,
                        detailsAlpha = { featuredDetailsAlpha },
                        onMoreInfoChange = { isFeaturedMoreInfoOpen = it },
                        neighbors = featuredNeighbors,
                        onShowDetails = {
                            featuredDetails = featuredDetails.shownFor(
                                GlassMotion.FEATURED_DETAILS_SELECT_HOLD_MILLIS,
                            )
                        },
                        onDetailsActivity = { movedShow ->
                            if (featuredDetails.isShown) {
                                featuredDetails = featuredDetails.shownFor(
                                    if (movedShow) {
                                        GlassMotion.FEATURED_DETAILS_MOVE_HOLD_MILLIS
                                    } else {
                                        GlassMotion.FEATURED_DETAILS_SELECT_HOLD_MILLIS
                                    },
                                )
                            }
                        },
                        // Shown only in full screen; it stays composed so the dock can focus it.
                        modifier = Modifier
                            .graphicsLayer { alpha = stepAside }
                            .onFocusChanged { state.isFeaturedFocused = it.hasFocus },
                    )
                }
                if (selected != null) {
                    // Stays put going full screen; it fades only as the grid scrolls away.
                    // Drawn over the carousel, so More Info's dimming leaves it bright.
                    FeaturedTitle(
                        item = selected,
                        slide = featuredSlide,
                        neighbors = featuredNeighbors,
                        modifier = Modifier.graphicsLayer {
                            alpha = shelfAlpha
                            compositingStrategy = CompositingStrategy.ModulateAlpha
                        },
                    )
                }
                AppGrid(
                    apps = ready.apps,
                    metrics = metrics,
                    showAppNames = look.showAppNames,
                    state = state,
                    hasFeatured = continueWatching.isNotEmpty(),
                    editingAppId = editingAppId,
                    onAppClick = onAppClick,
                    onAppLongClick = { app, anchor -> state.menu = AppMenuRequest(app, anchor) },
                    onMoveEditing = onMoveEditing,
                    onSaveEditing = onSaveEditing,
                    onCancelEditing = onCancelEditing,
                    loadArtwork = loadArtwork,
                    // The dock row and the rows under it slide off the bottom with the dock.
                    modifier = Modifier.graphicsLayer {
                        translationY = stepAside * dockDrop
                    },
                )
                // The disclosure keeps focus while it shows; the grid takes it once it's answered.
                LaunchedEffect(Unit) {
                    if (!showHomeButtonPrompt) state.firstTileFocusRequester.requestFocus()
                }
            }
        }
        if (menu != null) {
            fun closeMenuThen(action: (LaunchableApp) -> Unit) {
                state.menu = null
                state.restoreFocus()
                action(menu.app)
            }
            AppMenu(
                request = menu,
                backdrop = menuBackdrop,
                onEditHomeScreen = if (look.canEditOrder) {
                    { closeMenuThen(onEditHomeScreen) }
                } else {
                    null
                },
                onHideApp = { closeMenuThen(onHideApp) },
                onDeleteApp = { closeMenuThen(onDeleteApp) },
                onOpenInStore = { closeMenuThen(onOpenInStore) },
                onDismiss = {
                    state.menu = null
                    state.restoreFocus()
                },
            )
        }
        if (showHomeButtonPrompt) {
            HomeButtonDisclosure(
                backdrop = artBackdrop,
                onAgree = onHomeButtonPromptAgree,
                onNotNow = {
                    onHomeButtonPromptNotNow()
                    state.restoreFocus()
                },
            )
        }
    }
}

@Composable
private fun AppGrid(
    apps: List<LaunchableApp>,
    metrics: HomeGridMetrics,
    showAppNames: Boolean,
    state: HomeScreenState,
    hasFeatured: Boolean,
    editingAppId: String?,
    onAppClick: (LaunchableApp) -> Unit,
    onAppLongClick: (LaunchableApp, anchor: Rect) -> Unit,
    onMoveEditing: (offset: Int) -> Unit,
    onSaveEditing: () -> Unit,
    onCancelEditing: () -> Unit,
    loadArtwork: (LaunchableApp) -> Flow<AppArtwork?>,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    // With the dock up, the second row sits 31 pt higher than the grid spacing gives.
    val rowLift by animateFloatAsState(
        targetValue = if (state.isAtDock) 1f else 0f,
        animationSpec = GlassMotion.scrollSpring,
        label = "secondRowLift",
    )
    val columns = metrics.columns
    val placement = remember(density, metrics) {
        with(density) {
            HomeRowPlacement(
                topRowTop = metrics.firstRowTop.toPx(),
                scrolledDockRowTop = GlassLayout.scrolledDockRowTop.toPx(),
                rowPitch = metrics.rowPitch.toPx(),
                lowestRowTop = (
                    GlassLayout.screenHeight - GlassLayout.safeAreaVertical -
                        AppTileMetrics.labelAreaHeight - metrics.tileHeight
                    ).toPx(),
            )
        }
    }
    val bringIntoViewSpec = remember(state, placement, columns) {
        HomeBringIntoViewSpec(
            placement = placement,
            focusedRow = { state.focusedIndex / columns },
            isEditing = { state.isEditing },
            rowTop = { row -> state.gridState.rowTop(row, placement.rowPitch) },
        )
    }
    val lastRow = (apps.size - 1) / columns

    // The held app keeps focus while it moves, so nothing asks to bring it into view: follow it
    // here. When editing ends, its (kept or restored) place is brought into view the usual way.
    var heldAppId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(apps, editingAppId) {
        val id = editingAppId ?: heldAppId ?: return@LaunchedEffect
        heldAppId = editingAppId
        // Home ended editing and is taking the grid back to the top.
        if (editingAppId == null && state.isLeavingForTop) return@LaunchedEffect
        val index = apps.indexOfFirst { it.id == id }
        if (index < 0) return@LaunchedEffect
        state.focusedIndex = index
        withFrameNanos {} // Let the grid lay out the new order first.
        val row = index / columns
        val top = state.gridState.rowTop(row, placement.rowPitch) ?: return@LaunchedEffect
        state.gridState.animateScrollBy(top - placement.targetTop(row, top, state.isEditing))
    }
    var isSelectPressed by remember { mutableStateOf(false) }

    CompositionLocalProvider(LocalBringIntoViewSpec provides bringIntoViewSpec) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            state = state.gridState,
            contentPadding = PaddingValues(
                start = GlassLayout.appGridSideMargin,
                end = GlassLayout.appGridSideMargin,
                top = metrics.firstRowTop,
                // Room for the dock row to scroll up to its place at the top even when the grid
                // has a single row (the space under the last row stays empty).
                bottom = GlassLayout.screenHeight + GlassLayout.secondRowLift -
                    GlassLayout.scrolledDockRowTop - metrics.tileHeight -
                    AppTileMetrics.labelAreaHeight,
            ),
            horizontalArrangement = Arrangement.spacedBy(GlassLayout.appGridColumnSpacing),
            // Each item reserves room for its label; the rest of the row gap goes between items.
            verticalArrangement = Arrangement.spacedBy(
                GlassLayout.appGridRowSpacing - AppTileMetrics.labelAreaHeight,
            ),
            modifier = modifier
                .fillMaxSize()
                .extendBelowScreen(GlassLayout.secondRowLift)
                .focusRequester(state.gridFocusRequester)
                .focusRestorer()
                .onPreviewKeyEvent { event ->
                    if (editingAppId != null) {
                        return@onPreviewKeyEvent handleEditKey(
                            event = event,
                            isSelectPressed = isSelectPressed,
                            columns = columns,
                            onSelectPressedChange = { isSelectPressed = it },
                            onMove = onMoveEditing,
                            onSave = onSaveEditing,
                            onCancel = onCancelEditing,
                        )
                    }
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (event.key) {
                        // Up from the dock enters the full-screen Featured row. Explicit, because
                        // the carousel is transparent until then.
                        Key.DirectionUp -> (hasFeatured && state.isAtDock).also { enters ->
                            if (enters) state.featuredFocusRequester.requestFocus()
                        }

                        // Down from the last row stays put. Otherwise focus search finds the
                        // transparent carousel's Resume button below the grid.
                        Key.DirectionDown ->
                            state.focusedIndex / columns >= lastRow

                        else -> false
                    }
                },
        ) {
            itemsIndexed(apps, key = { _, app -> app.id }) { index, app ->
                val menuAppId = state.menu?.app?.id
                AppTile(
                    app = app,
                    loadArtwork = loadArtwork,
                    onClick = { onAppClick(app) },
                    onLongClick = { anchor -> onAppLongClick(app, anchor) },
                    isIdle = state.isIdle,
                    // Edit Home Screen names the held app even in the dock row.
                    showLabel = (showAppNames && index >= columns) || app.id == editingAppId,
                    isHeld = app.id == menuAppId,
                    dimmed = menuAppId != null && app.id != menuAppId,
                    modifier = Modifier
                        // Others slide aside as the held app moves. Only while editing: the
                        // animation gives each tile a layer of its own.
                        .then(
                            if (editingAppId != null) {
                                Modifier.animateItem(
                                    fadeInSpec = null,
                                    fadeOutSpec = null,
                                    placementSpec = GlassMotion.reorderSpring,
                                )
                            } else {
                                Modifier
                            },
                        )
                        .then(
                            if (index >= columns) {
                                Modifier.graphicsLayer {
                                    translationY = -GlassLayout.secondRowLift.toPx() * rowLift
                                }
                            } else {
                                Modifier
                            },
                        )
                        .then(
                            if (index == 0) {
                                Modifier.focusRequester(state.firstTileFocusRequester)
                            } else {
                                Modifier
                            },
                        )
                        .onFocusChanged { if (it.hasFocus) state.focusedIndex = index },
                )
            }
        }
    }
}

/**
 * Scrolls the grid so the focused row lands where [HomeRowPlacement] puts it.
 *
 * The focused row's position comes from the grid's layout ([rowTop]), not from the focused tile's
 * bounds: those include the tile's focus scale and the second row's lift while they animate.
 */
private class HomeBringIntoViewSpec(
    private val placement: HomeRowPlacement,
    private val focusedRow: () -> Int,
    private val isEditing: () -> Boolean,
    /** Top of a row in the viewport, laid out, or null before the grid has items. */
    private val rowTop: (row: Int) -> Float?,
) : BringIntoViewSpec {

    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
        val row = focusedRow()
        val top = rowTop(row) ?: return 0f
        return top - placement.targetTop(row, top, isEditing())
    }
}

/**
 * Where the focused row sits in the viewport. The first row rests under the Featured row. Once
 * focus leaves it, the grid scrolls so the dock row sits at the top with the rows below it in
 * view.
 *
 * Edit Home Screen shows the whole grid, so there the dock row goes to the top even while an
 * app in it is being moved.
 *
 * Further down than that layout can show, the grid scrolls only as far as needed: the focused row
 * stays between the dock row's place at the top and [lowestRowTop], above the bottom safe area with
 * room for its name.
 *
 * All values are viewport positions of a row's top edge, in pixels. Placing the first row at
 * [topRowTop] (the content padding above it) is a scroll offset of zero.
 */
internal class HomeRowPlacement(
    val topRowTop: Float,
    val scrolledDockRowTop: Float,
    val rowPitch: Float,
    val lowestRowTop: Float,
) {

    /** Target top of [row] given that it is now at [currentTop]. */
    fun targetTop(row: Int, currentTop: Float, isEditing: Boolean = false): Float {
        if (row == 0 && !isEditing) return topRowTop
        val withDockAtTop = scrolledDockRowTop + row * rowPitch
        return if (withDockAtTop <= lowestRowTop) {
            withDockAtTop
        } else {
            currentTop.coerceIn(scrolledDockRowTop, lowestRowTop)
        }
    }
}

/**
 * The remote in Edit Home Screen: the D-pad moves the held app, Select keeps the arrangement, Back
 * puts it back.
 * Select acts on release, and only if pressed here. Every key the grid would otherwise act on is
 * consumed, so focus stays on the held app and nothing launches.
 */
private fun handleEditKey(
    event: KeyEvent,
    isSelectPressed: Boolean,
    columns: Int,
    onSelectPressedChange: (Boolean) -> Unit,
    onMove: (offset: Int) -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit,
): Boolean {
    val isDown = event.type == KeyEventType.KeyDown
    val offset = when (event.key) {
        Key.DirectionLeft -> -1
        Key.DirectionRight -> 1
        Key.DirectionUp -> -columns
        Key.DirectionDown -> columns
        else -> null
    }
    if (offset != null) {
        if (isDown) onMove(offset)
        return true
    }
    return when (event.key) {
        Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
            if (isDown && event.nativeKeyEvent.repeatCount == 0) {
                onSelectPressedChange(true)
            } else if (event.type == KeyEventType.KeyUp && isSelectPressed) {
                onSelectPressedChange(false)
                onSave()
            }
            true
        }

        Key.Back -> {
            if (event.type == KeyEventType.KeyUp) onCancel()
            true
        }

        else -> false
    }
}

/**
 * Measures the grid [extra] taller than the screen, hanging below it. The second row starts just
 * below the screen and is lifted into view while the dock row has focus; a lazy grid lays out
 * only rows inside its viewport, so without this the lifted row would not exist.
 */
private fun Modifier.extendBelowScreen(extra: Dp): Modifier = layout { measurable, constraints ->
    val extraPx = extra.roundToPx()
    val height = constraints.maxHeight + extraPx
    val placeable = measurable.measure(constraints.copy(minHeight = height, maxHeight = height))
    layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(0, 0) }
}

/**
 * Laid-out top of [row] in the viewport, from any visible item: rows are evenly spaced. Item
 * offsets start after the content padding, which the layout reports as a negative viewport start.
 */
private fun LazyGridState.rowTop(row: Int, rowPitchPx: Float): Float? = layoutInfo.let { info ->
    val item = info.visibleItemsInfo.firstOrNull() ?: return null
    item.offset.y - info.viewportStartOffset + (row - item.row) * rowPitchPx
}

/** Behind the scrolled grid, the Featured art keeps about 65% of its brightness. */
private const val SCROLLED_BACKGROUND_DIM = 0.35f

/** An open app menu leaves the rest at about 70% brightness. */
private const val MENU_BACKGROUND_DIM = 0.3f

/**
 * Whether the full-screen Featured row's summary shows, and for how long without input. Each
 * request is a new value (its [generation]), so asking again restarts the time.
 */
private data class FeaturedDetailsRequest(
    val isShown: Boolean = false,
    val holdMillis: Long = 0L,
    val generation: Int = 0,
) {
    fun shownFor(millis: Long) = FeaturedDetailsRequest(true, millis, generation + 1)
}

/** Beyond the screen's bottom edge, the dock and its row slide this much further: their shadows. */
private val DOCK_DROP_CLEARANCE = 40.pt

@Preview(widthDp = 960, heightDp = 540)
@Composable
private fun HomeScreenPreview() {
    HomeScreen(
        uiState = HomeUiState.Ready(
            apps = List(12) { LaunchableApp("com.example.app$it", "Main", "App $it") },
            continueWatching = emptyList(),
        ),
        onAppClick = {},
        onResumeClick = {},
        loadArtwork = { flowOf(null) },
    )
}
