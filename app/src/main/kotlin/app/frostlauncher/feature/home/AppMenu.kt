package app.frostlauncher.feature.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import app.frostlauncher.R
import app.frostlauncher.core.designsystem.GlassColors
import app.frostlauncher.core.designsystem.GlassIcons
import app.frostlauncher.core.designsystem.GlassLayout
import app.frostlauncher.core.designsystem.GlassMotion
import app.frostlauncher.core.designsystem.GlassPanel
import app.frostlauncher.core.designsystem.GlassTypography
import app.frostlauncher.core.designsystem.GlassVariant
import app.frostlauncher.core.designsystem.pt
import app.frostlauncher.data.apps.AppStore
import app.frostlauncher.data.apps.LaunchableApp
import com.kyant.backdrop.Backdrop
import kotlin.math.roundToInt

/** An app's long-press menu was asked for. [anchor] is its tile at rest, in root pixels. */
data class AppMenuRequest(val app: LaunchableApp, val anchor: Rect)

/**
 * An app's long-press menu: press and hold Select on a tile, then Edit Home Screen, Hide App,
 * Open in Play Store or Delete App. A glass panel opens beside the held app, refracting the apps under it ([backdrop] is
 * the whole screen beneath), with one row per action; Open in Play Store is there only for apps
 * Google Play installed; Delete App is last, in red, and is left out for apps that can't be
 * uninstalled; unavailable actions are hidden, not greyed. Move to is left
 * out until folders exist.
 *
 * The menu is one focus target that handles the remote itself: up and down move between rows,
 * Select chooses, Back closes. A row is chosen on the key's release, and only if it was also
 * pressed here, so letting go of the hold that opened the menu chooses nothing.
 */
@Composable
fun AppMenu(
    request: AppMenuRequest,
    backdrop: Backdrop,
    /** Null when the apps are sorted alphabetically, so they can't be moved. */
    onEditHomeScreen: (() -> Unit)?,
    onHideApp: () -> Unit,
    onDeleteApp: () -> Unit,
    onOpenInStore: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val items = buildList {
        if (onEditHomeScreen != null) {
            add(
                MenuItem(
                    label = stringResource(R.string.app_menu_edit_home_screen),
                    icon = GlassIcons.display,
                    isDestructive = false,
                    onClick = onEditHomeScreen,
                ),
            )
        }
        if (!request.app.isLauncherSettings) {
            add(
                MenuItem(
                    label = stringResource(R.string.app_menu_hide_app),
                    icon = GlassIcons.hidden,
                    isDestructive = false,
                    onClick = onHideApp,
                ),
            )
        }
        request.app.store?.let { store ->
            add(
                MenuItem(
                    label = stringResource(
                        when (store) {
                            AppStore.GooglePlay -> R.string.app_menu_open_in_store
                            AppStore.AmazonAppstore -> R.string.app_menu_open_in_appstore
                        },
                    ),
                    icon = GlassIcons.storeBag,
                    isDestructive = false,
                    onClick = onOpenInStore,
                ),
            )
        }
        if (request.app.isRemovable) {
            add(
                MenuItem(
                    label = stringResource(R.string.app_menu_delete_app),
                    icon = GlassIcons.minusCircle,
                    isDestructive = true,
                    onClick = onDeleteApp,
                ),
            )
        }
    }
    if (items.isEmpty()) {
        LaunchedEffect(request) { onDismiss() }
        return
    }
    var selected by remember(request) { mutableIntStateOf(0) }
    var isSelectPressed by remember(request) { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val appear = remember(request) { Animatable(0f) }
    LaunchedEffect(request) {
        focusRequester.requestFocus()
        appear.animateTo(1f, GlassMotion.focusSpring)
    }

    Box(
        modifier = modifier
            .offset { menuOffset(request.anchor, items.size) }
            .graphicsLayer {
                alpha = appear.value.coerceIn(0f, 1f)
                val scale = 0.9f + 0.1f * appear.value
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin(0f, 0f)
            },
    ) {
        GlassPanel(
            backdrop = backdrop,
            shape = AppMenuMetrics.panelShape,
            variant = GlassVariant.Regular,
            modifier = Modifier
                .width(AppMenuMetrics.panelWidth)
                .focusRequester(focusRequester)
                .onPreviewKeyEvent { event ->
                    val isDown = event.type == KeyEventType.KeyDown
                    val isFirstDown = isDown && event.nativeKeyEvent.repeatCount == 0
                    when (event.key) {
                        Key.DirectionUp -> {
                            if (isDown) selected = (selected - 1).coerceAtLeast(0)
                            true
                        }

                        Key.DirectionDown -> {
                            if (isDown) selected = (selected + 1).coerceAtMost(items.lastIndex)
                            true
                        }

                        Key.DirectionLeft, Key.DirectionRight -> true

                        Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                            if (isFirstDown) {
                                isSelectPressed = true
                            } else if (event.type == KeyEventType.KeyUp && isSelectPressed) {
                                isSelectPressed = false
                                items[selected].onClick()
                            }
                            true
                        }

                        Key.Back -> {
                            if (event.type == KeyEventType.KeyUp) onDismiss()
                            true
                        }

                        else -> false
                    }
                }
                .focusable(),
        ) {
            Column(
                modifier = Modifier.padding(
                    horizontal = AppMenuMetrics.inset,
                    vertical = AppMenuMetrics.verticalPadding,
                ),
            ) {
                items.forEachIndexed { index, item ->
                    MenuRow(item = item, isSelected = index == selected)
                }
            }
        }
    }
}

private class MenuItem(
    val label: String,
    val icon: ImageVector,
    val isDestructive: Boolean,
    val onClick: () -> Unit,
)

/**
 * One action. The selected row sits on a capsule taller than the row (74 pt on a 66 pt pitch):
 * white with dark content, or red with white content for Delete App.
 */
@Composable
private fun MenuRow(item: MenuItem, isSelected: Boolean) {
    val fill by animateFloatAsState(
        targetValue = if (isSelected) 1f else 0f,
        animationSpec = GlassMotion.focusSpring,
        label = "menuRowFill",
    )
    val amount = { fill.coerceIn(0f, 1f) }
    val restingContent =
        if (item.isDestructive) GlassColors.destructiveRed else GlassColors.primaryLabel
    val selectedFill = if (item.isDestructive) GlassColors.destructiveRed else Color.White
    val selectedContent = if (item.isDestructive) Color.White else AppMenuMetrics.selectedContent
    val contentColor = { lerp(restingContent, selectedContent, amount()) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .height(AppMenuMetrics.rowHeight)
            .drawBehind {
                val capsuleHeight = AppMenuMetrics.selectedCapsuleHeight.toPx()
                drawRoundRect(
                    color = selectedFill,
                    alpha = amount(),
                    topLeft = Offset(0f, (size.height - capsuleHeight) / 2),
                    size = Size(size.width, capsuleHeight),
                    cornerRadius = CornerRadius(capsuleHeight / 2),
                )
            }
            .semantics { contentDescription = item.label },
    ) {
        Spacer(Modifier.width(AppMenuMetrics.glyphStart))
        MenuGlyph(item.icon, contentColor)
        Spacer(Modifier.width(AppMenuMetrics.labelGap))
        BasicText(
            text = item.label,
            style = GlassTypography.caption1,
            color = { contentColor() },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun MenuGlyph(icon: ImageVector, color: () -> Color) {
    val painter = rememberVectorPainter(icon)
    Spacer(
        modifier = Modifier
            .size(AppMenuMetrics.glyphSize)
            .drawBehind {
                with(painter) { draw(size, colorFilter = ColorFilter.tint(color())) }
            },
    )
}

/**
 * Beside the held app, which is focused and so drawn at [GlassMotion.FOCUSED_SCALE]: the panel's
 * top lines up with the tile's. When it doesn't fit to the right, it opens to the left; it never
 * runs into the bottom safe area.
 */
private fun Density.menuOffset(anchor: Rect, rows: Int): IntOffset {
    val tileWidth = anchor.width * GlassMotion.FOCUSED_SCALE
    val tileHeight = anchor.height * GlassMotion.FOCUSED_SCALE
    val gap = AppMenuMetrics.gap.toPx()
    val width = AppMenuMetrics.panelWidth.toPx()
    val height = AppMenuMetrics.panelHeight(rows).toPx()
    val screenWidth = GlassLayout.screenWidth.toPx()
    val screenHeight = GlassLayout.screenHeight.toPx()
    val right = anchor.center.x + tileWidth / 2 + gap
    val x = if (right + width <= screenWidth - GlassLayout.safeAreaHorizontal.toPx()) {
        right
    } else {
        anchor.center.x - tileWidth / 2 - gap - width
    }
    val y = (anchor.center.y - tileHeight / 2)
        .coerceAtMost(screenHeight - GlassLayout.safeAreaVertical.toPx() - height)
    return IntOffset(x.roundToInt(), y.roundToInt())
}

/** Menu measurements: 471 pt wide, 243 pt tall with three rows. */
private object AppMenuMetrics {
    val panelWidth = 471.pt

    /** From the focused tile's right edge to the panel. */
    val gap = 23.pt

    /** Rows are 66 pt apart; the selected row's capsule is 74 pt tall. */
    val rowHeight = 66.pt
    val selectedCapsuleHeight = 74.pt

    /** The capsule sits 17 pt inside the panel on every side. */
    val inset = 17.pt
    val verticalPadding = inset + (selectedCapsuleHeight - rowHeight) / 2

    fun panelHeight(rows: Int) = verticalPadding * 2 + rowHeight * rows

    /** Concentric corners: the capsule's radius plus its inset. */
    val panelShape = RoundedCornerShape(selectedCapsuleHeight / 2 + inset)

    /** Glyph 35 pt wide, 16 pt inside the capsule; the label starts 67 pt inside it. */
    val glyphStart = 16.pt
    val glyphSize = 35.pt
    val textStart = 67.pt
    val labelGap = textStart - glyphStart - glyphSize

    /** Selected content is near-black, as in Quick Settings. */
    val selectedContent = Color(0xFF1C1C1E)
}
