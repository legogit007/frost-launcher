package app.frostlauncher.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import app.frostlauncher.data.settings.WallpaperStyle
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import java.io.File

/**
 * What fills the background when nothing is featured: one of the launcher's own gradient
 * wallpapers, or the user's photo. Gradients are rasterized once into an offscreen layer, so the
 * GPU composites one texture per frame instead of re-shading several full-screen gradients.
 *
 * @param photo the user's photo, used with [WallpaperStyle.Photo]; if it is missing or can't be
 *   decoded, the default gradient shows instead.
 * @param photoVersion changes when the photo file is replaced, so the cached image is refreshed.
 */
@Composable
fun HomeWallpaper(
    style: WallpaperStyle,
    modifier: Modifier = Modifier,
    photo: File? = null,
    photoVersion: Long = 0,
) {
    var photoFailed by remember(photo, photoVersion) { mutableStateOf(false) }
    if (style == WallpaperStyle.Photo && photo != null && !photoFailed) {
        val context = LocalPlatformContext.current
        Box(modifier = modifier.background(Color.Black)) {
            AsyncImage(
                model = remember(photo, photoVersion) {
                    ImageRequest.Builder(context)
                        .data(photo)
                        .memoryCacheKey("wallpaper-$photoVersion")
                        .diskCacheKey("wallpaper-$photoVersion")
                        .build()
                },
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onError = { photoFailed = true },
                modifier = Modifier.fillMaxSize(),
            )
            Spacer(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithCache {
                        val scrim = bottomScrim()
                        onDrawBehind { drawRect(scrim) }
                    },
            )
        }
    } else {
        val palette = (style.takeUnless { it == WallpaperStyle.Photo } ?: WallpaperStyle.DeepBlue)
            .palette
        GradientWallpaper(palette = palette, modifier = modifier)
    }
}

@Composable
private fun GradientWallpaper(palette: WallpaperPalette, modifier: Modifier = Modifier) {
    Spacer(
        modifier = modifier
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithCache {
                val base = Brush.verticalGradient(listOf(palette.top, palette.bottom))
                val glows = palette.glows.map { glow ->
                    Brush.radialGradient(
                        colors = listOf(glow.color, Color.Transparent),
                        center = Offset(size.width * glow.x, size.height * glow.y),
                        radius = size.maxDimension * glow.radius,
                    )
                }
                val scrim = bottomScrim()
                onDrawBehind {
                    drawRect(base)
                    glows.forEach { drawRect(it) }
                    drawRect(scrim)
                }
            },
    )
}

/** Keeps the grid legible where it overlaps the lower half. */
private fun bottomScrim() = Brush.verticalGradient(
    0.5f to Color.Transparent,
    1f to Color.Black.copy(alpha = 0.55f),
)

/** A soft light in the wallpaper; position and radius are fractions of the screen. */
private class Glow(val color: Color, val x: Float, val y: Float, val radius: Float)

private class WallpaperPalette(val top: Color, val bottom: Color, val glows: List<Glow>)

private val WallpaperStyle.palette: WallpaperPalette
    get() = when (this) {
        WallpaperStyle.DeepBlue, WallpaperStyle.Photo -> DeepBlue
        WallpaperStyle.Aurora -> Aurora
        WallpaperStyle.Sunset -> Sunset
        WallpaperStyle.Graphite -> Graphite
    }

private val DeepBlue = WallpaperPalette(
    top = Color(0xFF0C1330),
    bottom = Color(0xFF04050C),
    glows = listOf(
        Glow(Color(0xFF2F62FF).copy(alpha = 0.55f), x = 0.18f, y = 0.22f, radius = 0.55f),
        Glow(Color(0xFF19B5C9).copy(alpha = 0.35f), x = 0.86f, y = 0.12f, radius = 0.45f),
        Glow(Color(0xFF7A3CFF).copy(alpha = 0.40f), x = 0.62f, y = 0.78f, radius = 0.50f),
    ),
)

private val Aurora = WallpaperPalette(
    top = Color(0xFF041A1C),
    bottom = Color(0xFF02070A),
    glows = listOf(
        Glow(Color(0xFF1ED6A0).copy(alpha = 0.45f), x = 0.25f, y = 0.18f, radius = 0.55f),
        Glow(Color(0xFF2A8CFF).copy(alpha = 0.35f), x = 0.80f, y = 0.30f, radius = 0.45f),
        Glow(Color(0xFF8A4DFF).copy(alpha = 0.30f), x = 0.55f, y = 0.85f, radius = 0.50f),
    ),
)

private val Sunset = WallpaperPalette(
    top = Color(0xFF2A0E1E),
    bottom = Color(0xFF0B0408),
    glows = listOf(
        Glow(Color(0xFFFF7A3D).copy(alpha = 0.50f), x = 0.20f, y = 0.25f, radius = 0.55f),
        Glow(Color(0xFFFF3D7F).copy(alpha = 0.40f), x = 0.82f, y = 0.15f, radius = 0.45f),
        Glow(Color(0xFF6A2DB8).copy(alpha = 0.35f), x = 0.60f, y = 0.80f, radius = 0.50f),
    ),
)

private val Graphite = WallpaperPalette(
    top = Color(0xFF1A1C20),
    bottom = Color(0xFF060607),
    glows = listOf(
        Glow(Color(0xFF8A93A6).copy(alpha = 0.30f), x = 0.20f, y = 0.20f, radius = 0.55f),
        Glow(Color(0xFF5B6475).copy(alpha = 0.30f), x = 0.85f, y = 0.15f, radius = 0.45f),
        Glow(Color(0xFF3A4150).copy(alpha = 0.35f), x = 0.60f, y = 0.80f, radius = 0.50f),
    ),
)
