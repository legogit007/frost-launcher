package app.frostlauncher.feature.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.layer.setOutline
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.frostlauncher.core.designsystem.GlassColors
import app.frostlauncher.core.designsystem.GlassLayout
import app.frostlauncher.core.designsystem.GlassMotion
import app.frostlauncher.core.designsystem.GlassTypography
import app.frostlauncher.core.designsystem.LocalHomeGridMetrics
import app.frostlauncher.core.designsystem.pt
import app.frostlauncher.core.designsystem.rememberReduceMotion
import app.frostlauncher.data.apps.AppArtwork
import app.frostlauncher.data.apps.LaunchableApp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/** Measurements of a tile's name label, which shows only while the tile is focused. */
internal object AppTileMetrics {
    /** Clears the tile at its focused scale. */
    val labelGap = 28.pt

    /** The label's gap plus one line of Caption 1 (32 pt leading). */
    val labelAreaHeight = labelGap + 32.pt
}

/**
 * One app on the home screen: its icon centered on a rounded tile filled with the icon's dominant
 * color. On focus the tile lifts, sways gently and catches a specular highlight, and its name
 * fades in underneath. Pressing returns it to its unfocused size.
 *
 * @param isIdle true after a period without input: out-of-focus content dims and the
 *   focused item expands.
 * @param showLabel false in the dock row, which shows no names, and when the user turned names
 *   off.
 * @param onLongClick holding Select; receives the tile's bounds at rest, in root pixels.
 * @param isHeld keeps the focused look without focus, while this app's menu is open.
 * @param dimmed true while another app's menu is open: everything but the held app and its menu
 *   dims, to about 70%.
 */
@Composable
fun AppTile(
    app: LaunchableApp,
    loadArtwork: (LaunchableApp) -> Flow<AppArtwork?>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (anchor: Rect) -> Unit = {},
    isIdle: Boolean = false,
    showLabel: Boolean = true,
    isHeld: Boolean = false,
    dimmed: Boolean = false,
) {
    val artwork by produceState<AppArtwork?>(initialValue = null, app.id, app.updatedAt) {
        // The launcher's own Settings tile draws its face itself (SettingsTileArt).
        if (!app.isLauncherSettings) loadArtwork(app).collect { value = it }
    }
    val interactionSource = remember { MutableInteractionSource() }
    val hasFocus by interactionSource.collectIsFocusedAsState()
    val isFocused = hasFocus || isHeld
    val isPressed by interactionSource.collectIsPressedAsState()
    val reduceMotion = rememberReduceMotion()
    val focusSpring = if (reduceMotion) GlassMotion.reducedFocusSpring else GlassMotion.focusSpring

    val scale by animateFloatAsState(
        targetValue = when {
            isPressed -> GlassMotion.PRESSED_SCALE
            isFocused && isIdle -> GlassMotion.FOCUSED_SCALE * GlassMotion.IDLE_EXTRA_SCALE
            isFocused -> GlassMotion.FOCUSED_SCALE
            else -> 1f
        },
        animationSpec = focusSpring,
        label = "tileScale",
    )
    val focusAmount by animateFloatAsState(
        targetValue = if (isFocused) 1f else 0f,
        animationSpec = focusSpring,
        label = "tileFocus",
    )
    val elevationAmount by animateFloatAsState(
        targetValue = when {
            isPressed -> GlassMotion.PRESSED_ELEVATION_FRACTION
            isFocused -> 1f
            else -> 0f
        },
        animationSpec = focusSpring,
        label = "tileElevation",
    )
    val idleDim by animateFloatAsState(
        targetValue = when {
            dimmed -> MENU_DIM
            isIdle && !isFocused -> GlassMotion.IDLE_DIM
            else -> 0f
        },
        animationSpec = GlassMotion.dimSpring,
        label = "tileIdleDim",
    )
    val swayPhase = remember { Animatable(0f) }
    LaunchedEffect(isFocused, reduceMotion) {
        if (isFocused && !reduceMotion) {
            swayPhase.snapTo(0f)
            swayPhase.animateTo(TWO_PI, GlassMotion.swayLoop)
        }
        // On blur the sway amplitude follows focusAmount down to zero, so the phase can rest.
    }

    val placement = remember { TilePlacement() }
    val metrics = LocalHomeGridMetrics.current
    val tileLayer = rememberGraphicsLayer()
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(GlassLayout.APP_TILE_ASPECT_RATIO)
                .onPlaced { placement.coordinates = it }
                // The lift, sway, shadow and rounded clip, on a layer set up while drawing. A
                // graphicsLayer modifier would do the same, but Compose counts each change of its
                // scale or tilt as a layout change; with any accessibility service on (the Home
                // button service is one), each sway frame then re-checked the whole screen for
                // accessibility events, about a fifth of the home screen's main-thread time at rest.
                .drawWithContent {
                    val sway = if (reduceMotion) 0f else GlassMotion.SWAY_DEGREES * focusAmount
                    tileLayer.scaleX = scale
                    tileLayer.scaleY = scale
                    tileLayer.rotationY = sin(swayPhase.value) * sway
                    tileLayer.rotationX = cos(swayPhase.value) * sway * 0.5f
                    tileLayer.cameraDistance = CAMERA_DISTANCE * density
                    tileLayer.shadowElevation =
                        GlassMotion.focusedElevation.toPx() * elevationAmount.coerceAtLeast(0f)
                    tileLayer.setOutline(
                        metrics.tileShape.createOutline(size, layoutDirection, this),
                    )
                    tileLayer.clip = true
                    tileLayer.record { this@drawWithContent.drawContent() }
                    drawLayer(tileLayer)
                }
                .background(artwork?.tileColor?.let(::Color) ?: GlassColors.neutralTile)
                .drawWithContent {
                    drawContent()
                    drawSpecularHighlight(
                        strength = focusAmount.coerceIn(0f, 1f),
                        phase = swayPhase.value,
                        cornerRadius = metrics.tileCornerRadius,
                    )
                    if (idleDim > 0f) drawRect(Color.Black, alpha = idleDim)
                }
                .semantics { contentDescription = app.label }
                .combinedClickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onLongClick = { placement.boundsInRoot()?.let(onLongClick) },
                    onClick = onClick,
                ),
        ) {
            when {
                app.isLauncherSettings -> SettingsTileArt()
                else -> artwork?.let { if (it.fillsTile) TileFillingIcon(it) else AppIcon(it) }
            }
        }
        Spacer(Modifier.height(AppTileMetrics.labelGap))
        BasicText(
            text = app.label,
            style = GlassTypography.caption1,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                // Exactly one line of Caption 1, so every row is the same, known height.
                .height(AppTileMetrics.labelAreaHeight - AppTileMetrics.labelGap)
                .graphicsLayer {
                    alpha = if (showLabel) focusAmount.coerceIn(0f, 1f) else 0f
                },
        )
    }
}

@Composable
private fun AppIcon(artwork: AppArtwork) {
    val bitmap = remember(artwork) { artwork.icon.asImageBitmap() }
    Image(
        bitmap = bitmap,
        contentDescription = null,
        filterQuality = FilterQuality.High,
        modifier = Modifier
            .fillMaxHeight(GlassLayout.APP_TILE_ICON_FRACTION)
            .aspectRatio(1f),
    )
}

/**
 * Landscape artwork (an Android TV banner) covering the tile. Banners are 16:9, a little wider
 * than the tile, so they are fitted rather than cropped (their text often runs to the edges).
 * The repository usually supplies them already shaped like the tile, their own edges stretched
 * over the thin strips above and below; those fill the tile exactly, with no seam at any tile
 * size. Others are fitted on the tile color.
 */
@Composable
private fun TileFillingIcon(artwork: AppArtwork) {
    val bitmap = remember(artwork) { artwork.icon.asImageBitmap() }
    val contentScale = remember(artwork) {
        val aspect = bitmap.width.toFloat() / bitmap.height
        val tileShaped = abs(aspect / GlassLayout.APP_TILE_ASPECT_RATIO - 1f) < TILE_SHAPE_TOLERANCE
        if (tileShaped) ContentScale.FillBounds else ContentScale.Fit
    }
    Image(
        bitmap = bitmap,
        contentDescription = null,
        contentScale = contentScale,
        filterQuality = FilterQuality.High,
        modifier = Modifier.fillMaxSize(),
    )
}

/**
 * Light catching the tile's glass surface: a soft diagonal band that drifts with the sway, and a
 * rim that is brightest along the top edge.
 */
private fun ContentDrawScope.drawSpecularHighlight(
    strength: Float,
    phase: Float,
    cornerRadius: Dp,
) {
    if (strength == 0f) return

    val bandCenter = size.width * (0.2f + 0.6f * (sin(phase) + 1f) / 2f)
    val bandHalfWidth = size.width * 0.35f
    drawRect(
        brush = Brush.linearGradient(
            0f to Color.Transparent,
            0.5f to GlassColors.specular.copy(alpha = 0.18f * strength),
            1f to Color.Transparent,
            start = Offset(bandCenter - bandHalfWidth, 0f),
            end = Offset(bandCenter + bandHalfWidth, size.height),
        ),
    )

    val rimWidth = 1.5.dp.toPx()
    val radius = cornerRadius.toPx() - rimWidth / 2f
    drawRoundRect(
        brush = Brush.verticalGradient(
            0f to GlassColors.specular.copy(alpha = 0.55f * strength),
            1f to GlassColors.specular.copy(alpha = 0.08f * strength),
        ),
        topLeft = Offset(rimWidth / 2f, rimWidth / 2f),
        size = size.copy(width = size.width - rimWidth, height = size.height - rimWidth),
        cornerRadius = CornerRadius(radius),
        style = Stroke(width = rimWidth),
    )
}

private const val TWO_PI = (2 * PI).toFloat()

/**
 * Where a tile rests, before its focus scale and sway, for placing its menu. Kept outside
 * Compose state: it is read only when the tile is held, so placement changes trigger no work.
 */
private class TilePlacement {
    var coordinates: LayoutCoordinates? = null

    fun boundsInRoot(): Rect? = coordinates?.takeIf { it.isAttached }?.boundsInRoot()
}

/** Artwork within 1% of the tile's shape (pixel rounding) is stretched to fill it exactly. */
private const val TILE_SHAPE_TOLERANCE = 0.01f

/** Other tiles keep about 70% brightness while a menu is open. */
private const val MENU_DIM = 0.3f

/** In multiples of density; keeps the sway's perspective shallow. */
private const val CAMERA_DISTANCE = 16f

@Preview(widthDp = 200, heightDp = 160, backgroundColor = 0xFF101018, showBackground = true)
@Composable
private fun AppTilePreview() {
    AppTile(
        app = LaunchableApp(packageName = "com.example", activityName = "Main", label = "Example"),
        loadArtwork = { flowOf(null) },
        onClick = {},
        modifier = Modifier.width(160.dp),
    )
}
