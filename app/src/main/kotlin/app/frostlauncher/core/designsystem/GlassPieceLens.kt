package app.frostlauncher.core.designsystem

import android.os.Build
import androidx.annotation.ChecksSdkIntAtLeast
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.kyant.backdrop.BackdropEffectScope
import com.kyant.backdrop.effects.runtimeShaderEffect
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Lens and edge light for a group of glass shapes drawn as one surface ([GlassContainer]).
 *
 * The backdrop library's lens and highlight only understand a single rounded rectangle, so a
 * combined outline would get neither. This one-pass shader finds the nearest shape's edge for
 * each pixel (the union of rounded-rectangle distance fields), bends the backdrop inward there
 * like the library's lens, and adds a rim of light facing a fixed light from above. Its cost
 * doesn't grow with the number of controls beyond a short loop, so a whole panel of controls
 * stays one glass surface.
 *
 * Needs Android 13 (runtime shaders); older versions draw the container's plain rim instead.
 */
internal fun BackdropEffectScope.pieceLens(pieces: List<GlassPiece>) {
    if (!isPieceLensSupported() || pieces.isEmpty()) return
    val refractionHeight = GlassDefaults.pieceRefractionHeight.toPx()
    val refractionAmount = GlassDefaults.pieceRefractionAmount.toPx()
    // Like the library's lens: the lens bends inward, so it needs less of the blur's margin.
    padding = (padding - refractionHeight).coerceAtLeast(0f)

    val rects = FloatArray(MAX_PIECES * 4)
    val radii = FloatArray(MAX_PIECES)
    for (index in 0..<MAX_PIECES) {
        val piece = pieces.getOrNull(index)
        if (piece == null) {
            // An empty slot: a point far away, never the nearest edge.
            rects[index * 4] = FAR_AWAY
            rects[index * 4 + 1] = FAR_AWAY
            continue
        }
        val bounds = piece.bounds
        rects[index * 4] = bounds.center.x
        rects[index * 4 + 1] = bounds.center.y
        rects[index * 4 + 2] = bounds.width / 2
        rects[index * 4 + 3] = bounds.height / 2
        radii[index] = piece.cornerRadius(this)
    }
    val angle = Math.toRadians(GlassDefaults.LIGHT_ANGLE_DEGREES.toDouble())

    runtimeShaderEffect(SHADER_KEY, PIECE_LENS_SHADER, "content") {
        setFloatUniform("offset", -padding, -padding)
        setFloatUniform("rects", rects)
        setFloatUniform("radii", radii)
        setFloatUniform("refractionHeight", refractionHeight)
        setFloatUniform("refractionAmount", refractionAmount)
        setFloatUniform("lightDirection", cos(angle).toFloat(), sin(angle).toFloat())
        setFloatUniform("rimWidth", GlassDefaults.pieceRimWidth.toPx())
        setFloatUniform("rimAlpha", GlassDefaults.PIECE_RIM_ALPHA)
        setFloatUniform("backRimAlpha", GlassDefaults.PIECE_BACK_RIM_ALPHA)
    }
}

/** Whether [pieceLens] draws anything on this device. */
@ChecksSdkIntAtLeast(api = Build.VERSION_CODES.TIRAMISU)
internal fun isPieceLensSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

/** The largest corner radius [this] piece's shape has at its size, in pixels. */
private fun GlassPiece.cornerRadius(density: Density): Float {
    val outline = shape.createOutline(bounds.size, LayoutDirection.Ltr, density)
    val maxRadius = min(bounds.width, bounds.height) / 2
    return when (outline) {
        is Outline.Rounded -> outline.roundRect.topLeftCornerRadius.x.coerceAtMost(maxRadius)

        is Outline.Rectangle -> 0f

        // Circles and capsules come through as rounded rectangles; anything else is treated
        // as a capsule, the closest common shape.
        is Outline.Generic -> maxRadius
    }
}

/** Room for every control Quick Settings shows at once (10 in the grid, 5 in its menu). */
internal const val MAX_PIECES = 12

private const val FAR_AWAY = -1_000_000f
private const val SHADER_KEY = "FrostPieceLens"

private val PIECE_LENS_SHADER = """
uniform shader content;

uniform float2 offset;
uniform float4 rects[$MAX_PIECES];
uniform float radii[$MAX_PIECES];
uniform float refractionHeight;
uniform float refractionAmount;
uniform float2 lightDirection;
uniform float rimWidth;
uniform float rimAlpha;
uniform float backRimAlpha;

float sdRoundedRect(float2 p, float2 halfSize, float radius) {
    float2 q = abs(p) - (halfSize - float2(radius));
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - radius;
}

// The outward direction of a rounded rectangle's edge, as in the library's lens.
float2 edgeNormal(float2 p, float2 halfSize, float radius) {
    float2 q = abs(p) - (halfSize - float2(radius));
    if (q.x >= 0.0 || q.y >= 0.0) {
        return sign(p) * normalize(max(q, 0.0) + float2(1e-4));
    }
    float alongX = step(q.y, q.x);
    return sign(p) * float2(alongX, 1.0 - alongX);
}

half4 main(float2 coord) {
    float2 p = coord + offset;

    float nearest = 1e9;
    float2 local = float2(0.0);
    float2 halfSize = float2(1.0);
    float radius = 0.0;
    for (int i = 0; i < $MAX_PIECES; i++) {
        float2 c = p - rects[i].xy;
        float d = sdRoundedRect(c, rects[i].zw, radii[i]);
        if (d < nearest) {
            nearest = d;
            local = c;
            halfSize = rects[i].zw;
            radius = radii[i];
        }
    }

    float depth = -nearest;
    if (depth >= refractionHeight || depth < 0.0) {
        return content.eval(coord);
    }

    float gradRadius = min(radius * 1.5, min(halfSize.x, halfSize.y));
    float2 normal = edgeNormal(local, halfSize, gradRadius);

    // Circular profile: strongest right at the edge, none at refractionHeight inside it.
    float x = 1.0 - depth / refractionHeight;
    float bend = (1.0 - sqrt(max(1.0 - x * x, 0.0))) * refractionAmount;
    half4 color = content.eval(coord - normal * bend);

    // A thin rim of light, brightest where the edge faces the light, fainter opposite it.
    float facing = dot(normal, lightDirection);
    float light = max(facing, 0.0) * rimAlpha + max(-facing, 0.0) * backRimAlpha;
    float rim = 1.0 - smoothstep(0.0, rimWidth, depth);
    color.rgb += half3(rim * light) * color.a;
    return color;
}
""".trimIndent()
