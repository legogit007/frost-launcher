package app.frostlauncher.core.designsystem

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.node.LayoutAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.toSize
import com.kyant.backdrop.Backdrop

/**
 * Draws a group of glass shapes as one surface, for performance. Content marks where glass shows
 * with [GlassContainerScope.glassShape]; the backdrop is sampled and blurred once for all of them.
 *
 * Measured on an entry-level Google TV device: ten separate Quick Settings glass surfaces took
 * 22–24 ms a frame while focus moved; one container takes 16 ms.
 *
 * The library's lens and edge light only understand one rounded rectangle, so the container
 * draws its own ([pieceLens]): every shape's edge bends the backdrop and catches the light, in
 * one pass. Below Android 13, where that shader can't run, a thin rim marks each edge instead.
 *
 * @param backdrop what the glass samples, or null for [GlassPanel]'s opaque fallback.
 */
@Composable
fun GlassContainer(
    backdrop: Backdrop?,
    modifier: Modifier = Modifier,
    content: @Composable GlassContainerScope.() -> Unit,
) {
    val scope = remember { GlassContainerScope() }
    val shape = scope.unionShape
    Box(modifier = modifier.then(GlassContainerElement(scope))) {
        // The backdrop library builds its clip layer from the first outline it sees and keeps
        // it, so a new set of shapes needs a new glass node. Shapes change only when controls
        // come or go, not while they animate.
        key(shape) {
            GlassPanel(
                backdrop = backdrop,
                shape = shape,
                modifier = Modifier
                    .matchParentSize()
                    .then(
                        // GlassPanel's opaque fallback already draws this rim, and the piece
                        // lens draws its own edge light.
                        if (effectiveBackdrop(backdrop) != null && !isPieceLensSupported()) {
                            Modifier.border(GlassDefaults.rimWidth, GlassDefaults.rim, shape)
                        } else {
                            Modifier
                        },
                    ),
            ) {}
        }
        scope.content()
    }
}

/** Lets [GlassContainer] content mark the shapes its glass fills. */
@Stable
class GlassContainerScope internal constructor() {

    internal var coordinates: LayoutCoordinates? = null
    private val pieces = mutableStateMapOf<Modifier.Node, GlassPiece>()

    internal val unionShape: Shape get() = UnionShape(pieces.values.toList())

    /**
     * Fills this element's bounds, before any later transformation such as a focus scale, with
     * the container's glass in [shape].
     */
    fun Modifier.glassShape(shape: Shape): Modifier =
        this then GlassPieceElement(this@GlassContainerScope, shape)

    internal fun place(node: Modifier.Node, piece: GlassPiece) {
        pieces[node] = piece
    }

    internal fun remove(node: Modifier.Node) {
        pieces.remove(node)
    }
}

internal data class GlassPiece(val bounds: Rect, val shape: Shape)

/**
 * Every piece's outline in one path. Value equality lets the glass reuse its cached outline;
 * [GlassPanel] reads [pieces] for the lens.
 */
internal data class UnionShape(val pieces: List<GlassPiece>) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val union = Path()
        for (piece in pieces) {
            val outline = piece.shape.createOutline(piece.bounds.size, layoutDirection, density)
            union.addPath(Path().apply { addOutline(outline) }, piece.bounds.topLeft)
        }
        return Outline.Generic(union)
    }
}

private class GlassContainerElement(private val scope: GlassContainerScope) :
    ModifierNodeElement<GlassContainerNode>() {
    override fun create() = GlassContainerNode(scope)

    override fun update(node: GlassContainerNode) {
        node.scope = scope
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "glassContainer"
    }

    override fun equals(other: Any?) = other is GlassContainerElement && other.scope == scope

    override fun hashCode() = scope.hashCode()
}

/** Records the container's coordinates; Compose places a parent before its children. */
private class GlassContainerNode(var scope: GlassContainerScope) :
    Modifier.Node(),
    LayoutAwareModifierNode {
    override fun onPlaced(coordinates: LayoutCoordinates) {
        scope.coordinates = coordinates
    }
}

private class GlassPieceElement(private val scope: GlassContainerScope, private val shape: Shape) :
    ModifierNodeElement<GlassPieceNode>() {
    override fun create() = GlassPieceNode(scope, shape)

    override fun update(node: GlassPieceNode) {
        node.scope = scope
        node.shape = shape
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "glassShape"
        properties["shape"] = shape
    }

    override fun equals(other: Any?) =
        other is GlassPieceElement && other.scope == scope && other.shape == shape

    override fun hashCode() = 31 * scope.hashCode() + shape.hashCode()
}

private class GlassPieceNode(var scope: GlassContainerScope, var shape: Shape) :
    Modifier.Node(),
    LayoutAwareModifierNode {

    override fun onPlaced(coordinates: LayoutCoordinates) {
        val container = scope.coordinates?.takeIf { it.isAttached } ?: return
        val topLeft = container.localPositionOf(coordinates, Offset.Zero)
        scope.place(this, GlassPiece(Rect(topLeft, coordinates.size.toSize()), shape))
    }

    override fun onDetach() {
        scope.remove(this)
    }
}
