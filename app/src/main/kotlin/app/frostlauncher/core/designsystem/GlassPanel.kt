package app.frostlauncher.core.designsystem

import android.os.Build
import androidx.annotation.ChecksSdkIntAtLeast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.colorControls
import com.kyant.backdrop.effects.lens

/** The two kinds of glass. They are never mixed on one element. */
enum class GlassVariant {
    /**
     * Blurs and adjusts the luminosity of what's behind it to keep text legible. For surfaces
     * with a lot of text: menus, panels, Quick Settings.
     */
    Regular,

    /**
     * Highly translucent, so rich content behind it stays prominent. Only for surfaces over
     * photos and video whose own content is bold and bright, like the dock and the Featured
     * row's buttons.
     */
    Clear,
}

/**
 * A glass surface for controls and navigation that float above content. Keep glass out of the
 * content itself, and use it sparingly: every surface costs GPU time.
 *
 * @param dimmed for [GlassVariant.Clear] only: adds a dark layer, for content underneath that
 *   may be bright. Leave it off over content that is already dark.
 * @param dimming for a [dimmed] surface: how much of the dark layer to draw, 0 to 1. Read while
 *   drawing, so animating it redraws the surface without recomposing it.
 * @param blurAmount for [GlassVariant.Clear] only: how much of its blur to apply, 0 to 1. A surface
 *   moving over its backdrop redoes its effects every frame, and the blur is by far the costliest
 *   of them: on an entry-level Google TV device it cost a scrolling dock about 6% of its frames,
 *   and leaving it out cost none. Clear glass is barely blurred, so a moving surface can go
 *   without it (0) and bring it back once it stops; the refraction, edge light and dimming stay
 *   throughout.
 * @param backdrop what the glass samples. Without one (for example over another app's window,
 *   where the device can't blur), or with [GlassFrost.Solid], it draws an opaque dark material.
 */
@Composable
fun GlassPanel(
    backdrop: Backdrop?,
    shape: Shape,
    modifier: Modifier = Modifier,
    variant: GlassVariant = GlassVariant.Regular,
    dimmed: Boolean = false,
    dimming: () -> Float = { 1f },
    blurAmount: () -> Float = { 1f },
    content: @Composable BoxScope.() -> Unit,
) {
    val frost = LocalGlassFrost.current
    val sampled = effectiveBackdrop(backdrop)
    val surface = if (sampled != null) {
        val shapeProvider = remember(shape) { { shape } }
        Modifier.drawBackdrop(
            backdrop = sampled,
            shape = shapeProvider,
            effects = {
                when (variant) {
                    GlassVariant.Regular -> {
                        // One color matrix: vibrancy's saturation, plus a contrast squeeze
                        // that pulls bright backgrounds down far more than dark ones, so text
                        // stays legible without heavy frosting.
                        colorControls(
                            brightness = GlassDefaults.regularBrightness(frost),
                            contrast = GlassDefaults.regularContrast(frost),
                            saturation = GlassDefaults.REGULAR_SATURATION,
                        )
                        blur(GlassDefaults.regularBlurRadius(frost).toPx())
                    }

                    GlassVariant.Clear -> {
                        val amount = blurAmount()
                        if (amount > 0f) blur(GlassDefaults.clearBlurRadius(frost).toPx() * amount)
                    }
                }
                // Bending light at the edges is what makes glass read as glass. The library's
                // lens models one rounded rectangle; a group of shapes (GlassContainer) uses
                // the piece lens. Both need Android 13; older versions go without.
                when (shape) {
                    is CornerBasedShape -> lens(
                        refractionHeight = GlassDefaults.refractionHeight.toPx(),
                        refractionAmount = GlassDefaults.refractionAmount.toPx(),
                    )

                    is UnionShape -> pieceLens(shape.pieces)
                }
            },
            onDrawSurface = {
                when (variant) {
                    GlassVariant.Regular -> drawRect(GlassDefaults.regularTint(frost))

                    GlassVariant.Clear -> if (dimmed) {
                        val share = dimming().coerceIn(0f, 1f)
                        if (share > 0f) drawRect(GlassDefaults.clearDimming, alpha = share)
                    }
                }
            },
        )
    } else {
        Modifier
            .clip(shape)
            .background(GlassDefaults.fallbackFill)
            .border(GlassDefaults.rimWidth, GlassDefaults.rim, shape)
    }
    Box(modifier = modifier.then(surface), content = content)
}

/**
 * [backdrop], or null where glass should be solid: [GlassFrost.Solid], or before Android 12,
 * where the device can't blur (RenderEffect) and unblurred glass would leave text illegible.
 */
@Composable
@ReadOnlyComposable
internal fun effectiveBackdrop(backdrop: Backdrop?): Backdrop? = backdrop.takeUnless {
    !isGlassBlurSupported() || LocalGlassFrost.current == GlassFrost.Solid
}

/** Whether the device can blur behind glass (RenderEffect, Android 12). */
@ChecksSdkIntAtLeast(api = Build.VERSION_CODES.S)
internal fun isGlassBlurSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

/** Tuning for [GlassPanel], tuned by eye on a 1080p TV. */
object GlassDefaults {
    /** The dark layer behind clear glass over bright content. */
    val clearDimming: Color = Color.Black.copy(alpha = 0.35f)

    val refractionHeight: Dp = 16.dp
    val refractionAmount: Dp = 32.dp

    /**
     * [GlassFrost.Standard] is the reference look: light enough that the lens has detail to
     * bend and what's behind stays recognisable; the tint keeps text legible.
     */
    fun regularBlurRadius(frost: GlassFrost): Dp = when (frost) {
        GlassFrost.Light -> 6.dp
        GlassFrost.Standard, GlassFrost.Solid -> 10.dp
        GlassFrost.Frosty -> 24.dp
    }

    fun clearBlurRadius(frost: GlassFrost): Dp = when (frost) {
        GlassFrost.Light -> 1.dp
        GlassFrost.Standard, GlassFrost.Solid -> 2.dp
        GlassFrost.Frosty -> 12.dp
    }

    /** The same saturation boost as the library's vibrancy. */
    const val REGULAR_SATURATION = 1.5f

    /** Contrast around mid-grey: below 1 caps how bright the glass gets over bright content. */
    fun regularContrast(frost: GlassFrost): Float = when (frost) {
        GlassFrost.Light -> 0.85f
        GlassFrost.Standard, GlassFrost.Solid -> 0.75f
        GlassFrost.Frosty -> 0.7f
    }

    /** Offsets the contrast squeeze's lift of dark content. */
    fun regularBrightness(frost: GlassFrost): Float = when (frost) {
        GlassFrost.Light -> -0.03f
        GlassFrost.Standard, GlassFrost.Solid -> -0.05f
        GlassFrost.Frosty -> -0.06f
    }

    /** Darkens the regular variant so white text stays legible over bright wallpaper. */
    fun regularTint(frost: GlassFrost): Color = when (frost) {
        GlassFrost.Light -> Color.Black.copy(alpha = 0.16f)
        GlassFrost.Standard, GlassFrost.Solid -> Color.Black.copy(alpha = 0.22f)
        GlassFrost.Frosty -> Color.Black.copy(alpha = 0.30f)
    }

    val fallbackFill: Color = Color(0xF01C1C1E)

    /**
     * Grouped controls (GlassContainer) are smaller than panels, so their lens is shallower.
     * The height must stay within the smallest corner radius (Quick Settings' menu capsules).
     */
    val pieceRefractionHeight: Dp = 14.dp
    val pieceRefractionAmount: Dp = 24.dp

    /** The grouped controls' edge light: light from above and a little to the left. */
    const val LIGHT_ANGLE_DEGREES = -115f
    val pieceRimWidth: Dp = 1.5.dp
    const val PIECE_RIM_ALPHA = 0.55f
    const val PIECE_BACK_RIM_ALPHA = 0.18f

    /** A light edge: the fallback's border, and GlassContainer's rim below Android 13. */
    val rimWidth: Dp = 1.dp
    val rim: Brush = Brush.verticalGradient(
        listOf(Color.White.copy(alpha = 0.28f), Color.White.copy(alpha = 0.06f)),
    )
}
