package app.frostlauncher.feature.appswitcher

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import app.frostlauncher.R
import app.frostlauncher.core.designsystem.GlassColors
import app.frostlauncher.core.designsystem.GlassLayout
import app.frostlauncher.core.designsystem.GlassTypography
import app.frostlauncher.core.designsystem.rememberReduceMotion
import app.frostlauncher.data.apps.AppArtwork
import app.frostlauncher.data.apps.LaunchableApp
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filter

/**
 * The recent-apps switcher, opened by pressing Home twice. Each app opened since the TV started is
 * a large card, newest nearest the home screen card at the right end; older apps stack behind
 * to the left. It opens on the app Home was pressed in.
 *
 * Left and Right move along the row. Select opens the focused app (or, on the home screen card,
 * stays home). Up swipes the focused app away: it opens the app's App info page, where the user
 * can press Force stop; an app that was stopped leaves the row when the launcher comes back.
 * Back leaves without changing apps: it returns to the app Home was pressed in.
 *
 * @param homeLayer the home screen as it is drawn. The home screen card shows a picture of it,
 *   retaken each time the row comes to rest (live, the card would re-render the dock's glass
 *   every frame it moves), and the live home screen only until the first picture is ready.
 * @param onCovering true once the switcher's opaque background covers the whole screen, so what
 *   is under it needn't be drawn; false as it leaves.
 * @param closingApp the app being swiped away; its card rises off the screen and stays up while
 *   its App info page is open.
 */
@Composable
fun AppSwitcher(
    apps: List<LaunchableApp>,
    initialPackage: String?,
    homeLayer: GraphicsLayer,
    onCovering: (Boolean) -> Unit,
    closingApp: String?,
    loadArtwork: (LaunchableApp) -> Flow<AppArtwork?>,
    onOpenApp: (LaunchableApp) -> Unit,
    onCloseApp: (LaunchableApp) -> Unit,
    onStayHome: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // The cards, oldest first, and the home screen last.
    val cards: List<LaunchableApp?> = remember(apps) { apps + null }
    val homeIndex = cards.lastIndex
    // Null is the home screen card. Focus starts on the app Home was pressed in.
    var focusedPackage by remember { mutableStateOf(initialPackage) }
    // When the focused card leaves the row (stopped from App info), focus goes to the card that
    // takes its place, which is newer.
    val lastFocused = remember { IntArray(1) { homeIndex } }
    val focusedIndex = cards.indexOfFirst { it?.packageName == focusedPackage }
        .takeIf { it >= 0 }
        ?: lastFocused[0].coerceIn(0, homeIndex)
    SideEffect { lastFocused[0] = focusedIndex }

    val reduceMotion = rememberReduceMotion()
    val position = remember { Animatable(focusedIndex.toFloat()) }
    LaunchedEffect(focusedIndex) {
        if (reduceMotion) {
            position.snapTo(focusedIndex.toFloat())
        } else {
            position.animateTo(focusedIndex.toFloat(), rowSpring)
        }
    }
    val appear = remember { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(Unit) {
        appear.animateTo(1f, appearSpring)
        onCovering(true)
    }
    DisposableEffect(Unit) { onDispose { onCovering(false) } }
    var homeSnapshot by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(Unit) {
        snapshotFlow { position.isRunning || appear.isRunning }
            .filter { moving -> !moving }
            .collectLatest {
                // Once settled, so the picture is the home screen as it now looks.
                delay(SNAPSHOT_SETTLE_MILLIS)
                homeSnapshot = runCatching { homeLayer.toImageBitmap() }.getOrNull()
            }
    }

    var isSelectPressed by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
    val density = LocalDensity.current
    val cardWidthPx = with(density) { AppSwitcherMetrics.cardWidth.toPx() }
    val firstStepPx = with(density) { AppSwitcherMetrics.firstStackStep.toPx() }
    val stepPx = with(density) { AppSwitcherMetrics.stackStep.toPx() }
    val focusedApp = cards[focusedIndex]
    val homeLabel = stringResource(R.string.app_switcher_home)

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { alpha = appear.value.coerceIn(0f, 1f) }
            .background(BACKGROUND)
            .semantics { contentDescription = focusedApp?.label ?: homeLabel }
            .focusRequester(focusRequester)
            .onPreviewKeyEvent { event ->
                val isDown = event.type == KeyEventType.KeyDown
                val isFirstDown = isDown && event.nativeKeyEvent.repeatCount == 0
                when (event.key) {
                    Key.DirectionLeft -> {
                        if (isDown && closingApp == null && focusedIndex > 0) {
                            focusedPackage = cards[focusedIndex - 1]?.packageName
                        }
                        true
                    }

                    Key.DirectionRight -> {
                        if (isDown && closingApp == null && focusedIndex < homeIndex) {
                            focusedPackage = cards[focusedIndex + 1]?.packageName
                        }
                        true
                    }

                    Key.DirectionUp -> {
                        if (isFirstDown && closingApp == null && focusedApp != null) {
                            onCloseApp(focusedApp)
                        }
                        true
                    }

                    Key.DirectionDown -> true

                    Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                        if (isFirstDown) {
                            isSelectPressed = true
                        } else if (event.type == KeyEventType.KeyUp && isSelectPressed) {
                            isSelectPressed = false
                            if (closingApp == null) {
                                if (focusedApp != null) onOpenApp(focusedApp) else onStayHome()
                            }
                        }
                        true
                    }

                    Key.Back -> {
                        if (event.type == KeyEventType.KeyUp) onBack()
                        true
                    }

                    else -> false
                }
            }
            .focusable(),
    ) {
        cards.forEachIndexed { index, app ->
            key(app?.packageName) {
                SwitcherCard(
                    app = app,
                    homeLayer = homeLayer,
                    homeSnapshot = { homeSnapshot },
                    isClosing = app != null && app.packageName == closingApp,
                    loadArtwork = loadArtwork,
                    placement = {
                        cardPlacement(
                            distance = index - position.value,
                            cardWidthPx = cardWidthPx,
                            firstStackStepPx = firstStepPx,
                            stackStepPx = stepPx,
                        )
                    },
                    appear = { appear.value },
                    reduceMotion = reduceMotion,
                )
            }
        }
    }
}

/** One card and, above it, its app's small artwork and name (the home screen card has none). */
@Composable
private fun SwitcherCard(
    app: LaunchableApp?,
    homeLayer: GraphicsLayer,
    homeSnapshot: () -> ImageBitmap?,
    isClosing: Boolean,
    loadArtwork: (LaunchableApp) -> Flow<AppArtwork?>,
    placement: () -> CardPlacement,
    appear: () -> Float,
    reduceMotion: Boolean,
) {
    val artwork by produceState<AppArtwork?>(initialValue = null, app?.id, app?.updatedAt) {
        if (app != null) loadArtwork(app).collect { value = it }
    }
    // Swiping away: the card rises off the top of the screen while App info opens.
    val lift = remember { Animatable(0f) }
    LaunchedEffect(isClosing) {
        val target = if (isClosing) 1f else 0f
        if (reduceMotion) lift.snapTo(target) else lift.animateTo(target, liftSpec)
    }
    val density = LocalDensity.current
    val labelHeight = AppSwitcherMetrics.labelIconHeight + AppSwitcherMetrics.labelGap
    val cardTop = (GlassLayout.screenHeight - AppSwitcherMetrics.cardHeight) / 2
    val travelPx = with(density) { (cardTop + AppSwitcherMetrics.cardHeight).toPx() }

    Column(
        modifier = Modifier
            .offset(x = AppSwitcherMetrics.focusedLeft, y = cardTop - labelHeight)
            .graphicsLayer {
                val at = placement()
                // Opening, the row settles from slightly larger, as if stepping back from the app.
                val settle = 1f + APPEAR_SCALE * (1f - appear())
                translationX = at.offsetX
                translationY = -lift.value * travelPx
                scaleX = at.scale * settle
                scaleY = at.scale * settle
                transformOrigin = TransformOrigin(0f, 0.5f)
            },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.height(AppSwitcherMetrics.labelIconHeight),
        ) {
            if (app != null) {
                Spacer(Modifier.width(AppSwitcherMetrics.labelInset))
                CardArtwork(
                    artwork = artwork,
                    shape = RoundedCornerShape(AppSwitcherMetrics.labelIconCornerRadius),
                    modifier = Modifier.size(
                        AppSwitcherMetrics.labelIconWidth,
                        AppSwitcherMetrics.labelIconHeight,
                    ),
                )
                Spacer(Modifier.width(AppSwitcherMetrics.labelTextGap))
                BasicText(
                    text = app.label,
                    style = GlassTypography.headline,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .width(LABEL_TEXT_WIDTH)
                        .graphicsLayer { alpha = placement().nameAlpha },
                )
            }
        }
        Spacer(Modifier.height(AppSwitcherMetrics.labelGap))
        val cardModifier = Modifier
            .size(AppSwitcherMetrics.cardWidth, AppSwitcherMetrics.cardHeight)
            .drawWithContent {
                drawContent()
                val dim = placement().dim
                if (dim > 0f) drawRect(Color.Black, alpha = dim)
            }
        if (app == null) {
            HomeCard(homeLayer, homeSnapshot, cardModifier)
        } else {
            CardArtwork(
                artwork = artwork,
                shape = RoundedCornerShape(AppSwitcherMetrics.cardCornerRadius),
                modifier = cardModifier,
            )
        }
    }
}

/** The home screen, drawn small: what Home and Select on this card go back to. */
@Composable
private fun HomeCard(
    homeLayer: GraphicsLayer,
    homeSnapshot: () -> ImageBitmap?,
    modifier: Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(AppSwitcherMetrics.cardCornerRadius))
            .drawWithContent {
                val snapshot = homeSnapshot()
                if (snapshot != null) {
                    drawImage(
                        image = snapshot,
                        dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
                        filterQuality = FilterQuality.Medium,
                    )
                } else {
                    val factor = size.width / GlassLayout.screenWidth.toPx()
                    scale(factor, pivot = Offset.Zero) {
                        drawLayer(homeLayer)
                    }
                }
                drawContent()
            },
    )
}

/**
 * An app's artwork filling a card: its TV banner fitted on its tile colour, or its icon centred
 * at half the height, as on the home screen.
 */
@Composable
private fun CardArtwork(
    artwork: AppArtwork?,
    shape: RoundedCornerShape,
    modifier: Modifier = Modifier,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(shape)
            .background(artwork?.tileColor?.let(::Color) ?: GlassColors.neutralTile),
    ) {
        val bitmap = remember(artwork) { artwork?.icon?.asImageBitmap() }
        if (artwork != null && bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                filterQuality = FilterQuality.High,
                modifier = if (artwork.fillsTile) {
                    Modifier.fillMaxSize()
                } else {
                    Modifier.fillMaxHeight(ICON_FRACTION).aspectRatio(1f)
                },
            )
        }
    }
}

/** Near-black, so the cards stand out the way the apps themselves would. */
private val BACKGROUND = Color(0xFF0C0D0E)

/** How long the row must be still before the home screen card's picture is retaken. */
private const val SNAPSHOT_SETTLE_MILLIS = 300L

/** The row opens at this much extra scale and settles. */
private const val APPEAR_SCALE = 0.06f

/** An icon (an app without a banner) is half the card's height. */
private const val ICON_FRACTION = 0.5f

/** Long names stop short of the next card's label. */
private val LABEL_TEXT_WIDTH: Dp = AppSwitcherMetrics.cardWidth / 2

private val rowSpring = spring<Float>(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = Spring.StiffnessMediumLow,
)

private val appearSpring = spring<Float>(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = Spring.StiffnessMedium,
)

private val liftSpec = tween<Float>(durationMillis = LIFT_MILLIS.toInt())
