package app.frostlauncher.data.apps

import android.content.ComponentName
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.DisplayMetrics
import android.util.Log
import android.util.LruCache
import androidx.annotation.ColorInt
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.core.graphics.get
import androidx.palette.graphics.Palette
import app.frostlauncher.core.designsystem.GlassLayout
import kotlin.math.abs
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext

/** An app's icon and the color its home-screen tile is filled with. */
data class AppArtwork(
    val icon: Bitmap,
    @param:ColorInt val tileColor: Int?,
    /**
     * True for landscape artwork (an Android TV banner) that covers the tile; false for a square
     * icon drawn centered on [tileColor]. For the home screen a banner usually comes already
     * shaped like the tile, its own edges stretched over the strips its 16:9 shape leaves.
     */
    val fillsTile: Boolean = false,
)

/** Loads and caches [AppArtwork]. */
interface AppArtworkRepository {

    /**
     * [app]'s artwork: may emit a quick first version and then a better one. Emits null if no
     * icon can be loaded.
     */
    fun getArtwork(app: LaunchableApp): Flow<AppArtwork?>

    /** Like [getArtwork], sharp enough to fill most of the screen (the recent-apps switcher). */
    fun getLargeArtwork(app: LaunchableApp): Flow<AppArtwork?> = getArtwork(app)
}

/**
 * Loads each app's own artwork at the highest density it ships: its Android TV banner (a
 * landscape image that suits the landscape tiles), or its launcher icon if it has no banner.
 */
class PackageManagerAppArtworkRepository(
    context: Context,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : AppArtworkRepository {

    private val packageManager = context.packageManager

    /**
     * Copies the banner and repeats its edge row exactly: no filtering, which could blend in the
     * rows beside it.
     */
    private val edgePaint = Paint().apply { isFilterBitmap = false }
    private val cache = LruCache<String, AppArtwork>(CACHE_SIZE)

    /** Large artwork is a few megabytes each; keep about a switcher's worth. */
    private val largeCache = object : LruCache<String, AppArtwork>(LARGE_CACHE_BYTES) {
        override fun sizeOf(key: String, value: AppArtwork) = value.icon.allocationByteCount
    }

    override fun getArtwork(app: LaunchableApp): Flow<AppArtwork?> = flow { emit(loadArtwork(app)) }

    override fun getLargeArtwork(app: LaunchableApp): Flow<AppArtwork?> = flow {
        // The switcher's cards are 16:9 like the banners, so they are kept as they are.
        emit(loadArtwork(app, LARGE_BANNER_HEIGHT_PX, LARGE_ICON_SIZE_PX, largeCache, null))
    }

    /** [app]'s banner, else its launcher icon; null if neither can be loaded. */
    suspend fun loadArtwork(app: LaunchableApp): AppArtwork? =
        loadArtwork(app, BANNER_HEIGHT_PX, ICON_SIZE_PX, cache, GlassLayout.APP_TILE_ASPECT_RATIO)

    /** @param frameAspect the shape to give banners (see [BannerFrame]); null keeps their own. */
    private suspend fun loadArtwork(
        app: LaunchableApp,
        bannerHeightPx: Int,
        iconSizePx: Int,
        cache: LruCache<String, AppArtwork>,
        frameAspect: Float?,
    ): AppArtwork? {
        // Keyed by install time too, so an app update shows its new banner.
        val key = "${app.id}@${app.updatedAt}"
        cache.get(key)?.let { return it }
        return withContext(ioDispatcher) {
            val info = activityInfo(app) ?: return@withContext null
            try {
                (
                    loadBanner(app, info, bannerHeightPx, frameAspect)
                        ?: loadIcon(app, info, iconSizePx)
                    )
                    ?.also { cache.put(key, it) }
            } catch (
                @Suppress("TooGenericExceptionCaught") e: RuntimeException,
            ) {
                // Another app's images: a broken drawable (an unusual Drawable subclass, a bad
                // bitmap) must cost that tile its artwork, not crash the home screen.
                Log.w(TAG, "Couldn't load the artwork of ${app.id}", e)
                null
            }
        }
    }

    private fun activityInfo(app: LaunchableApp): ActivityInfo? = try {
        val component = ComponentName(app.packageName, app.activityName)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.getActivityInfo(component, PackageManager.ComponentInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            packageManager.getActivityInfo(component, 0)
        }
    } catch (e: PackageManager.NameNotFoundException) {
        Log.w(TAG, "No activity for ${app.id}", e)
        null
    }

    /**
     * The activity's banner, or its app's (ComponentInfo falls back for us). With [frameAspect]
     * it is fitted into a frame of that shape whose strips continue the banner's own edges; the
     * tile color then only shows through transparent parts. Without, or for a banner too unlike
     * the frame, the tile color also fills the bands left by fitting it to the tile.
     */
    private fun loadBanner(
        app: LaunchableApp,
        info: ActivityInfo,
        heightPx: Int,
        frameAspect: Float?,
    ): AppArtwork? {
        val drawable = loadDrawable(app, info, info.bannerResource) ?: return null
        val intrinsicAspect = drawable.intrinsicWidth.toFloat() / drawable.intrinsicHeight
        val aspect = intrinsicAspect.takeIf { it.isFinite() && it > 0f } ?: BANNER_ASPECT_RATIO
        val frame = frameAspect?.let { bannerFrame(aspect, it, heightPx) }
        if (frame == null) {
            val banner = drawable.toBitmap(
                // A banner far taller than wide would round to no width at all.
                (heightPx * aspect).toInt().coerceAtLeast(1),
                heightPx,
                Bitmap.Config.ARGB_8888,
            )
            return AppArtwork(banner, tileColor = tileColor(banner), fillsTile = true)
        }
        val banner =
            drawable.toBitmap(frame.bannerWidth, frame.bannerHeight, Bitmap.Config.ARGB_8888)
        return AppArtwork(framed(banner, frame), tileColor = tileColor(banner), fillsTile = true)
    }

    /**
     * [banner] placed in [frame], with the row (or column) [BannerFrame.edgeInset] in from each
     * edge repeated out to the frame's edge. Done once per load, so drawing the tile stays a single
     * bitmap draw. [banner] is not recycled: toBitmap may return the resource's own bitmap.
     */
    private fun framed(banner: Bitmap, frame: BannerFrame): Bitmap {
        if (frame.bannerWidth == frame.width && frame.bannerHeight == frame.height) return banner
        val out = createBitmap(frame.width, frame.height)
        // Pixel for pixel: a resource bitmap carries its own density, and a canvas would
        // otherwise scale it by the difference.
        val canvas = Canvas(out).apply { density = Bitmap.DENSITY_NONE }
        val left = frame.bannerLeft
        val top = frame.bannerTop
        val w = banner.width
        val h = banner.height
        val k = frame.edgeInset
        canvas.drawBitmap(banner, Rect(0, 0, w, h), Rect(left, top, left + w, top + h), edgePaint)
        if (frame.stripsAboveAndBelow) {
            canvas.drawBitmap(
                banner,
                Rect(0, k, w, k + 1),
                Rect(left, 0, left + w, top + k + 1),
                edgePaint,
            )
            canvas.drawBitmap(
                banner,
                Rect(0, h - 1 - k, w, h - k),
                Rect(left, top + h - 1 - k, left + w, frame.height),
                edgePaint,
            )
        } else {
            canvas.drawBitmap(
                banner,
                Rect(k, 0, k + 1, h),
                Rect(0, top, left + k + 1, top + h),
                edgePaint,
            )
            canvas.drawBitmap(
                banner,
                Rect(w - 1 - k, 0, w - k, h),
                Rect(left + w - 1 - k, top, frame.width, top + h),
                edgePaint,
            )
        }
        return out
    }

    private fun loadIcon(app: LaunchableApp, info: ActivityInfo, sizePx: Int): AppArtwork? {
        val drawable = loadDrawable(app, info, info.iconResource) ?: info.loadIcon(packageManager)
        val icon = drawable.toBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        return AppArtwork(icon, tileColor = tileColor(icon))
    }

    /** TV apps often ship small images; ask for the sharpest density available. */
    private fun loadDrawable(app: LaunchableApp, info: ActivityInfo, resId: Int): Drawable? {
        if (resId == 0) return null
        return try {
            packageManager.getResourcesForApplication(info.applicationInfo)
                .getDrawableForDensity(resId, DisplayMetrics.DENSITY_XXXHIGH, null)
        } catch (e: PackageManager.NameNotFoundException) {
            Log.w(TAG, "No resources for ${app.id}", e)
            null
        } catch (e: Resources.NotFoundException) {
            Log.w(TAG, "Missing image for ${app.id}", e)
            null
        }
    }

    /**
     * Many icons carry their own solid background; filling the tile with that exact color makes
     * the icon blend into the tile seamlessly. Transparent or irregular icons fall back to the
     * icon's dominant color.
     */
    @ColorInt
    private fun tileColor(icon: Bitmap): Int? = solidEdgeColor(icon)
        ?: Palette.from(icon).maximumColorCount(PALETTE_COLORS).generate().dominantSwatch?.rgb

    /** The icon's background color if the midpoints of all four edges share one opaque color. */
    @ColorInt
    private fun solidEdgeColor(icon: Bitmap): Int? {
        val inset = (icon.width * EDGE_SAMPLE_INSET).toInt()
        val samples = listOf(
            icon[icon.width / 2, inset],
            icon[icon.width / 2, icon.height - 1 - inset],
            icon[inset, icon.height / 2],
            icon[icon.width - 1 - inset, icon.height / 2],
        )
        val reference = samples.first()
        val isSolid = samples.all { sample ->
            Color.alpha(sample) == OPAQUE && colorDistance(sample, reference) <= EDGE_TOLERANCE
        }
        return if (isSolid) reference else null
    }

    private fun colorDistance(@ColorInt a: Int, @ColorInt b: Int): Int = maxOf(
        abs(Color.red(a) - Color.red(b)),
        abs(Color.green(a) - Color.green(b)),
        abs(Color.blue(a) - Color.blue(b)),
    )

    private companion object {
        const val TAG = "AppArtworkRepository"
        const val CACHE_SIZE = 128
        const val OPAQUE = 255

        /** Fraction of the icon's width to step in from each edge, past anti-aliasing. */
        const val EDGE_SAMPLE_INSET = 0.04f

        /** Largest per-channel difference still treated as the same background color. */
        const val EDGE_TOLERANCE = 12

        /** Icons draw at up to 120 pt and grow on focus; 192 px keeps them sharp. */
        const val ICON_SIZE_PX = 192
        const val PALETTE_COLORS = 16

        /** Tiles are 150 pt tall and grow on focus; 2× keeps banners sharp. */
        const val BANNER_HEIGHT_PX = 300

        /**
         * The switcher's cards are 790 pt (px) tall. Banners rarely ship larger than 720 px, so
         * this is drawn scaled up a little instead of storing a larger copy.
         */
        const val LARGE_BANNER_HEIGHT_PX = 540

        /** Icons sit at half the card's height there. */
        const val LARGE_ICON_SIZE_PX = 432

        /** About ten large banners (960×540, 4 bytes a pixel). */
        const val LARGE_CACHE_BYTES = 22 * 1024 * 1024

        /** Android TV banners are 320×180 dp. */
        const val BANNER_ASPECT_RATIO = 16f / 9f
    }
}
