package app.frostlauncher.feature.home

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.core.net.toUri
import app.frostlauncher.R
import app.frostlauncher.core.designsystem.GlassColors
import app.frostlauncher.core.designsystem.GlassIcons
import app.frostlauncher.core.designsystem.GlassLayout
import app.frostlauncher.core.designsystem.GlassMotion
import app.frostlauncher.core.designsystem.GlassTypography
import app.frostlauncher.core.designsystem.LocalHomeGridMetrics
import app.frostlauncher.core.designsystem.pt
import app.frostlauncher.data.watchnext.ShowArtUrls
import app.frostlauncher.data.watchnext.WatchNextItem
import app.frostlauncher.data.watchnext.displayTitle
import app.frostlauncher.data.watchnext.knownShowArt
import app.frostlauncher.data.watchnext.upgradeArtworkUrl
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.transformations
import coil3.size.Scale
import coil3.size.Size as CoilSize
import kotlinx.coroutines.async
import kotlinx.coroutines.launch

/**
 * The selected show's artwork, full screen behind everything and undimmed: only the dock's own
 * glass dims it. [FeaturedScrim] darkens it in full screen.
 *
 * [blurred] shows the copy that sits behind the scrolled grid. Without [backed] there is no black
 * behind the photo, for a copy faded in over another: the fade then blends the two photos, and
 * until it has loaded the one underneath shows through.
 *
 * Moving between shows in the full-screen Featured row slides the new photo in over the old one
 * ([slide]). Any other change of photo (an app updating Continue watching, or show art arriving)
 * fades the new photo in over the old one with per-draw alpha
 * ([CompositingStrategy.ModulateAlpha]). The default strategy would render each full-screen
 * photo offscreen every frame of the fade, which this GPU can't sustain.
 *
 * Each photo keeps its own image node (keyed by URI) as it moves between the top and the bottom
 * layer, so a photo already on screen never reloads or blinks when a transition starts or ends.
 * The [neighbors]' photos are kept the same way but not drawn, so a slide starts with its photo
 * ready.
 *
 * @param onFadingChange true while a new photo fades in, false once it has.
 */
@Composable
fun FeaturedArtwork(
    item: ContinueWatchingItem,
    modifier: Modifier = Modifier,
    blurred: Boolean = false,
    backed: Boolean = true,
    slide: FeaturedSlide? = null,
    neighbors: List<ContinueWatchingItem> = emptyList(),
    onFadingChange: (Boolean) -> Unit = {},
) {
    val artworkUri = item.art.artworkUri
    val currentOnFadingChange by rememberUpdatedState(onFadingChange)
    var shownUri by remember { mutableStateOf(artworkUri) }
    var outgoingUri by remember { mutableStateOf<Uri?>(null) }
    val fadeIn = remember { Animatable(1f) }
    LaunchedEffect(artworkUri) {
        if (artworkUri == shownUri) return@LaunchedEffect
        if (slide?.from != null) {
            // The slide shows this change.
            outgoingUri = null
            shownUri = artworkUri
            fadeIn.snapTo(1f)
            return@LaunchedEffect
        }
        outgoingUri = shownUri
        shownUri = artworkUri
        currentOnFadingChange(true)
        try {
            fadeIn.snapTo(0f)
            fadeIn.animateTo(1f, tween(ARTWORK_CROSSFADE_MILLIS))
            outgoingUri = null
        } finally {
            currentOnFadingChange(false)
        }
    }

    val slideFrom = slide?.from
    // While sliding, the show being covered is underneath and the current show on top; the
    // current one is drawn at once, without waiting for the effect above.
    val bottom: Uri? = if (slideFrom != null) slideFrom.art.artworkUri else outgoingUri
    val hasBottom = slideFrom != null || outgoingUri != null
    val top: Uri? = if (slideFrom != null) artworkUri else shownUri
    Box(modifier = if (backed) modifier.background(Color.Black) else modifier) {
        val layers = if (hasBottom) listOf(bottom to false, top to true) else listOf(top to true)
        val hidden = if (slideFrom == null) {
            neighbors.mapNotNull { it.art.artworkUri }.distinct()
                .filter { uri -> layers.none { it.first == uri } }
        } else {
            emptyList()
        }
        hidden.forEach { uri ->
            key(uri) {
                ArtworkImage(
                    uri = uri,
                    blurred = blurred,
                    modifier = Modifier.fillMaxSize().drawWithContent {},
                )
            }
        }
        layers.forEach { (uri, isTop) ->
            key(uri) {
                ArtworkImage(
                    uri = uri,
                    blurred = blurred,
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (isTop) {
                                Modifier.graphicsLayer {
                                    alpha = fadeIn.value
                                    compositingStrategy = CompositingStrategy.ModulateAlpha
                                }
                            } else {
                                Modifier
                            },
                        )
                        .featuredSlideLayer(slide, incoming = isTop, isArtwork = true),
                )
            }
        }
    }
}

/**
 * Darkens the artwork's left side and bottom so the full-screen Featured row's text and Resume
 * button stay legible. It sits above the glass backdrop, not in it: fading anything inside the
 * backdrop makes every glass surface re-blur each frame (on an entry-level Google TV device,
 * transition frames went from a 57–77 ms to an 81–93 ms 90th percentile). The gradients never
 * change, so they are rasterized once into an offscreen layer that is only faded.
 *
 * @param alpha 0 with the dock up, 1 in full screen.
 */
@Composable
fun FeaturedScrim(alpha: () -> Float, modifier: Modifier = Modifier) {
    Spacer(
        modifier = modifier
            .graphicsLayer {
                this.alpha = alpha()
                compositingStrategy = CompositingStrategy.Offscreen
            }
            .drawWithCache {
                val sideScrim = Brush.horizontalGradient(
                    0f to Color.Black.copy(alpha = 0.75f),
                    0.6f to Color.Transparent,
                )
                val bottomScrim = Brush.verticalGradient(
                    0.45f to Color.Transparent,
                    1f to Color.Black.copy(alpha = 0.7f),
                )
                onDrawBehind {
                    drawRect(sideScrim)
                    drawRect(bottomScrim)
                }
            },
    )
}

/**
 * The artwork at full-screen size. The app's URL is first rewritten to ask its image server for a
 * full-size image ([upgradeArtworkUrl]); if that fails, the app's own URL is used.
 */
@Composable
private fun ArtworkImage(uri: Uri?, blurred: Boolean, modifier: Modifier = Modifier) {
    val context = LocalPlatformContext.current
    val size = rememberFeaturedArtworkSize()
    val blur = rememberScrolledArtworkBlur()
    var useOriginal by remember(uri) { mutableStateOf(false) }
    AsyncImage(
        model = remember(uri, size, useOriginal, blurred, blur) {
            featuredArtworkRequest(
                context,
                uri,
                size,
                upgrade = !useOriginal,
                blur = blur.takeIf { blurred },
            )
        },
        contentDescription = null,
        contentScale = ContentScale.Crop,
        onError = { if (!useOriginal) useOriginal = true },
        modifier = modifier,
    )
}

/**
 * Loads every show's artwork ahead of time, so moving between shows never waits on the network.
 * Uses the same request as [ArtworkImage], so the prefetched bitmap is the one that's drawn.
 */
@Composable
fun PrefetchFeaturedArtwork(items: List<ContinueWatchingItem>) {
    val context = LocalPlatformContext.current
    val size = rememberFeaturedArtworkSize()
    val logoSize = rememberTitleArtSize()
    val blur = rememberScrolledArtworkBlur()
    LaunchedEffect(items, size, logoSize, blur) {
        val imageLoader = SingletonImageLoader.get(context)
        items.mapNotNull { it.art.artworkUri }.forEach { uri ->
            imageLoader.enqueue(featuredArtworkRequest(context, uri, size, upgrade = true))
            // The blurred copy shows as soon as the grid scrolls; have it ready.
            imageLoader.enqueue(
                featuredArtworkRequest(context, uri, size, upgrade = true, blur = blur),
            )
        }
        items.forEach { item ->
            val uri = item.art.titleArtUri ?: return@forEach
            imageLoader.enqueue(
                titleArtRequest(context, uri, logoSize, upgrade = true, item.art.trimTitleArt),
            )
        }
    }
}

/**
 * The full-screen artwork size, 1920×1080 pt, in this display's pixels.
 *
 * On a typical Google TV device that is 1920×1080 px, and nothing sharper can reach the screen:
 * the device
 * composites all graphics at 1920×1080 (`ro.surface_flinger.max_graphics_width/height`) and the
 * display hardware upscales to the 3840×2160 output; only video planes are native 4K.
 */
@Composable
private fun rememberFeaturedArtworkSize(): ArtworkSize {
    val density = LocalDensity.current
    return remember(density) {
        with(density) {
            ArtworkSize(
                GlassLayout.featuredArtworkWidth.roundToPx(),
                GlassLayout.featuredArtworkHeight.roundToPx(),
            )
        }
    }
}

private data class ArtworkSize(val width: Int, val height: Int)

/**
 * Decodes to fill [size] exactly, cropping (Scale.FILL) like the full-screen artwork view, and
 * applies [blur] if given.
 */
private fun featuredArtworkRequest(
    context: PlatformContext,
    uri: Uri?,
    size: ArtworkSize,
    upgrade: Boolean,
    blur: ArtworkBlurTransformation? = null,
) = ImageRequest.Builder(context)
    .data(if (upgrade && uri != null) upgradeArtworkUrl(uri.toString(), size.width) else uri)
    .size(size.width, size.height)
    .scale(Scale.FILL)
    .apply { if (blur != null) transformations(blur) }
    .build()

/**
 * The blur behind the scrolled grid, in this display's pixels (the artwork is decoded at screen
 * size, so a point of blur is a point of artwork).
 */
@Composable
private fun rememberScrolledArtworkBlur(): ArtworkBlurTransformation {
    val density = LocalDensity.current
    return remember(density) {
        ArtworkBlurTransformation(sigmaPx = with(density) { SCROLLED_ARTWORK_BLUR_SIGMA.toPx() })
    }
}

/** Once the grid scrolls, the Featured art is blurred with a Gaussian of σ ≈ 43 pt. */
private val SCROLLED_ARTWORK_BLUR_SIGMA = 43.pt

/** The title art box in this display's pixels. */
@Composable
private fun rememberTitleArtSize(): ArtworkSize {
    val density = LocalDensity.current
    return remember(density) {
        with(density) {
            ArtworkSize(
                FeaturedMetrics.titleArtBoxWidth.roundToPx(),
                FeaturedMetrics.titleArtBoxHeight.roundToPx(),
            )
        }
    }
}

/**
 * Decodes the logo to fit inside [size], keeping its shape (Scale.FIT). With [trim], the logo is
 * decoded as served, cropped to its visible pixels and then fitted ([TitleArtTrimTransformation]).
 */
private fun titleArtRequest(
    context: PlatformContext,
    uri: Uri,
    size: ArtworkSize,
    upgrade: Boolean,
    trim: Boolean,
) = ImageRequest.Builder(context)
    .data(if (upgrade) upgradeArtworkUrl(uri.toString(), size.width) else uri)
    .apply {
        if (trim) {
            size(CoilSize.ORIGINAL)
            transformations(TitleArtTrimTransformation(size.width, size.height))
        } else {
            size(size.width, size.height)
            scale(Scale.FIT)
        }
    }
    .build()

/**
 * What the Featured row draws for an item: the artwork behind everything and the title art at the
 * top left (or, without title art, the title in type).
 */
@Immutable
data class ShelfArt(
    val artworkUri: Uri?,
    val titleArtUri: Uri?,
    /** The title art is a padded canvas, cropped to its visible pixels when decoded. */
    val trimTitleArt: Boolean = false,
    /** Still checking the app's server for show art ([rememberShowArt]); nothing is drawn. */
    val isPending: Boolean = false,
)

/** The artwork and logo the app published in Watch Next. */
internal fun WatchNextItem.publishedArt() = ShelfArt(
    artworkUri = posterUri ?: thumbnailUri,
    titleArtUri = logoUri,
)

/**
 * [items] with the show art their app's image server has, where the app published only key art
 * with the logo baked in ([knownShowArt]): textless key art filling the screen, sides cropped,
 * and the title art at the top left, as for every other app.
 *
 * The two are used only together, since either alone would show the title twice or not at all;
 * if either fails, the published art stays. Both are loaded with the exact requests that draw
 * them, so once checked they are already in the memory cache. While checking, the item draws
 * nothing, as while any artwork loads, so the baked-in logo never flashes in first.
 */
@Composable
fun rememberShowArt(items: List<ContinueWatchingItem>): List<ContinueWatchingItem> {
    val context = LocalPlatformContext.current
    val artworkSize = rememberFeaturedArtworkSize()
    val titleArtSize = rememberTitleArtSize()
    val candidates = remember(items, artworkSize) {
        items.map { item ->
            item to item.art.artworkUri?.let { uri ->
                knownShowArt(
                    posterUrl = uri.toString(),
                    titleArtWidthPx = artworkSize.width,
                    artworkHeightPx = artworkSize.height,
                )
            }
        }
    }
    // Whether each set loaded; kept while the home screen is composed, so it's checked once.
    val loaded = remember { mutableStateMapOf<ShowArtUrls, Boolean>() }
    LaunchedEffect(candidates, titleArtSize) {
        val imageLoader = SingletonImageLoader.get(context)
        candidates.mapNotNull { it.second }.distinct().filter { it !in loaded }.forEach { urls ->
            launch {
                val artwork = async {
                    imageLoader.execute(
                        featuredArtworkRequest(
                            context,
                            urls.artworkUrl.toUri(),
                            artworkSize,
                            upgrade = true,
                        ),
                    )
                }
                val titleArt = async {
                    imageLoader.execute(
                        titleArtRequest(
                            context,
                            urls.titleArtUrl.toUri(),
                            titleArtSize,
                            upgrade = true,
                            trim = true,
                        ),
                    )
                }
                loaded[urls] = artwork.await() is SuccessResult &&
                    titleArt.await() is SuccessResult
            }
        }
    }
    val resolved by remember(candidates) {
        derivedStateOf {
            candidates.map { (item, urls) ->
                when (urls?.let { loaded[it] }) {
                    true -> item.copy(
                        art = ShelfArt(
                            artworkUri = urls.artworkUrl.toUri(),
                            titleArtUri = urls.titleArtUrl.toUri(),
                            trimTitleArt = true,
                        ),
                    )

                    false -> item

                    null -> if (urls == null) {
                        item
                    } else {
                        item.copy(art = ShelfArt(null, null, isPending = true))
                    }
                }
            }
        }
    }
    return resolved
}

/**
 * [items] with each recommendation's TMDB backdrop and title art as its art. Kept as plain URLs
 * until here, so the view model needs no Android types.
 */
@Composable
fun rememberRecommendationArt(items: List<ContinueWatchingItem>): List<ContinueWatchingItem> =
    remember(items) {
        items.map { item ->
            val pick = item.recommendation ?: return@map item
            item.copy(art = ShelfArt(pick.backdropUrl.toUri(), pick.logoUrl?.toUri()))
        }
    }

/** The show or movie name, or null when the app published only episode numbering. */
private val ContinueWatchingItem.displayTitle: String? get() = displayTitle(item.title)

/**
 * The hint above the dock that pressing up shows the Featured row full screen. Buttons and
 * details appear only in full screen.
 */
@Composable
fun FeaturedHomeOverlay(item: ContinueWatchingItem?, modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize()) {
        if (item != null) {
            FullScreenHint(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = LocalHomeGridMetrics.current.featuredHintTop),
            )
        }
    }
}

/**
 * The show's title art at the top left, in the same place with the dock up and in full screen:
 * going full screen leaves it where it is. Moving between shows slides it with its show.
 *
 * Watch Next has no column for title art, so the logo an app passes in its resume intent is drawn
 * there when there is one; otherwise the title is set in type in the same place.
 */
@Composable
fun FeaturedTitle(
    item: ContinueWatchingItem,
    slide: FeaturedSlide?,
    modifier: Modifier = Modifier,
    neighbors: List<ContinueWatchingItem> = emptyList(),
) {
    FeaturedPages(item = item, slide = slide, modifier = modifier, neighbors = neighbors) { page ->
        TitleArt(
            item = page,
            modifier = Modifier.padding(
                start = GlassLayout.appGridSideMargin,
                top = GlassLayout.featuredTitleTop,
            ),
        )
    }
}

/**
 * The app's logo, fitted top-left into the title art box; or, without one (or if it fails to
 * load, even after falling back to the app's own URL), the title in type. Nothing is drawn while
 * the logo loads, so the title never flashes in before it.
 */
@Composable
private fun TitleArt(item: ContinueWatchingItem, modifier: Modifier = Modifier) {
    val art = item.art
    if (art.isPending) return
    val logoUri = art.titleArtUri
    var attempt by remember(logoUri) {
        mutableIntStateOf(if (logoUri == null) LOGO_FAILED else 0)
    }
    val title = item.displayTitle
    if (logoUri != null && attempt != LOGO_FAILED) {
        val context = LocalPlatformContext.current
        val size = rememberTitleArtSize()
        AsyncImage(
            model = remember(logoUri, size, attempt, art.trimTitleArt) {
                titleArtRequest(
                    context,
                    logoUri,
                    size,
                    upgrade = attempt == 0,
                    trim = art.trimTitleArt,
                )
            },
            contentDescription = title,
            contentScale = ContentScale.Fit,
            alignment = Alignment.TopStart,
            onError = { attempt++ },
            modifier = modifier.size(
                FeaturedMetrics.titleArtBoxWidth,
                FeaturedMetrics.titleArtBoxHeight,
            ),
        )
    } else if (title != null) {
        BasicText(
            text = title,
            style = GlassTypography.title1.copy(fontWeight = FontWeight.Bold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = modifier.width(FeaturedMetrics.titleArtMaxWidth),
        )
    }
}

/** [TitleArt] attempts: 0 = upgraded URL, 1 = the app's own URL, then give up on the logo. */
private const val LOGO_FAILED = 2

@Composable
private fun FullScreenHint(modifier: Modifier = Modifier) {
    val chevron = rememberVectorPainter(GlassIcons.chevronUp)
    val density = LocalDensity.current
    val shadow = remember(density) {
        with(density) {
            Shadow(
                color = FeaturedMetrics.hintShadowColor,
                offset = Offset(0f, FeaturedMetrics.hintShadowOffset.toPx()),
                blurRadius = FeaturedMetrics.hintShadowBlur.toPx(),
            )
        }
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = modifier) {
        Spacer(
            modifier = Modifier
                .size(FeaturedMetrics.hintChevronSize)
                .drawBehind {
                    // A vector can't take a text shadow; a dark copy under it, nudged in each
                    // direction, gives the same soft edge without an offscreen blur.
                    val spread = FeaturedMetrics.hintShadowOffset.toPx()
                    val shadowTint = ColorFilter.tint(FeaturedMetrics.hintShadowColor)
                    CHEVRON_SHADOW_DIRECTIONS.forEach { (dx, dy) ->
                        translate(dx * spread, dy * spread + spread) {
                            with(chevron) { draw(size, colorFilter = shadowTint) }
                        }
                    }
                    with(chevron) {
                        draw(size, colorFilter = ColorFilter.tint(GlassColors.secondaryLabel))
                    }
                },
        )
        BasicText(
            text = stringResource(R.string.featured_full_screen_hint),
            style = GlassTypography.caption2.copy(
                color = GlassColors.secondaryLabel,
                shadow = shadow,
            ),
        )
    }
}

private val CHEVRON_SHADOW_DIRECTIONS = listOf(-1f to 0f, 1f to 0f, 0f to -1f, 0f to 1f)

/**
 * The full-screen Featured row for Continue watching, entered by pressing up from the dock: the
 * dock slides away to leave the show's artwork with its title art, arrows at the sides and page
 * dots. Select shows the show's summary ([onShowDetails]): Resume and More Info, what it's about,
 * its details and cast. Up and down move between the two buttons (down from More Info returns to
 * the dock); Select resumes, or opens More Info ([FeaturedMoreInfo]), which Select or Back
 * closes. Left and right move between shows, sliding the next one in. After a pause without
 * input the summary fades away again.
 *
 * The whole row is one focus target, so focus stays put while shows slide in and out; the
 * buttons drawn on each show only show which one is chosen.
 *
 * @param focusRequester lets the dock row move focus here.
 * @param slide moves between shows; null changes them in place.
 * @param isDetailsShown whether the summary is showing (or fading in).
 * @param detailsAlpha 1 while the summary shows, 0 while it is hidden.
 * @param onShowDetails Select was pressed while the summary was hidden.
 * @param onDetailsActivity a key was used while the summary shows: keep it a little longer;
 *   [Boolean] is true for moving to another show, false for choosing between the buttons.
 * @param onMoreInfoChange More Info opened or closed; the summary stays while it is open.
 * @param neighbors the shows whose pages are built ahead of a slide ([neighborsOf]).
 */
@Composable
fun FeaturedCarousel(
    items: List<ContinueWatchingItem>,
    selectedIndex: Int,
    onSelectedIndexChange: (Int) -> Unit,
    onResume: (ContinueWatchingItem) -> Unit,
    onMoveDown: () -> Unit,
    focusRequester: FocusRequester,
    modifier: Modifier = Modifier,
    slide: FeaturedSlide? = null,
    isDetailsShown: Boolean = true,
    detailsAlpha: () -> Float = { 1f },
    onShowDetails: () -> Unit = {},
    onDetailsActivity: (movedShow: Boolean) -> Unit = {},
    onMoreInfoChange: (Boolean) -> Unit = {},
    neighbors: List<ContinueWatchingItem> = neighborsOf(items, selectedIndex),
) {
    val selected = items[selectedIndex]
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    var chosen by remember { mutableStateOf(FeaturedButton.Resume) }
    var isMoreInfoOpen by remember { mutableStateOf(false) }
    fun setMoreInfo(open: Boolean) {
        if (isMoreInfoOpen == open) return
        isMoreInfoOpen = open
        onMoreInfoChange(open)
    }
    // A hidden summary comes back on Resume; leaving full screen closes More Info.
    LaunchedEffect(isDetailsShown) { if (!isDetailsShown) chosen = FeaturedButton.Resume }
    LaunchedEffect(isFocused) { if (!isFocused) setMoreInfo(false) }
    BackHandler(enabled = isMoreInfoOpen) { setMoreInfo(false) }

    val resumeFocus by animateFloatAsState(
        targetValue = if (isFocused && chosen == FeaturedButton.Resume) 1f else 0f,
        animationSpec = GlassMotion.focusSpring,
        label = "resumeFocus",
    )
    val moreInfoFocus by animateFloatAsState(
        targetValue = if (isFocused && chosen == FeaturedButton.MoreInfo) 1f else 0f,
        animationSpec = GlassMotion.focusSpring,
        label = "moreInfoFocus",
    )
    val focus = { button: FeaturedButton ->
        when (button) {
            FeaturedButton.Resume -> resumeFocus
            FeaturedButton.MoreInfo -> moreInfoFocus
        }
    }
    val label = stringResource(
        if (chosen == FeaturedButton.MoreInfo) {
            R.string.featured_more_info
        } else {
            resumeButtonOf(selected).label
        },
    )
    // Set when Select went down while the summary was hidden (or More Info was open): that
    // press only shows the summary (or closes More Info), and its release is swallowed too.
    var isSelectSwallowed by remember { mutableStateOf(false) }
    Box(
        modifier = modifier
            .fillMaxSize()
            .focusRequester(focusRequester)
            .onPreviewKeyEvent { event ->
                val isDown = event.type == KeyEventType.KeyDown
                if (event.key.isSelect) {
                    if (isDown && !isSelectSwallowed) {
                        when {
                            isMoreInfoOpen -> {
                                setMoreInfo(false)
                                isSelectSwallowed = true
                            }

                            detailsAlpha() < DETAILS_SHOWN_THRESHOLD -> {
                                onShowDetails()
                                isSelectSwallowed = true
                            }
                        }
                    }
                    val swallow = isSelectSwallowed
                    if (event.type == KeyEventType.KeyUp) isSelectSwallowed = false
                    return@onPreviewKeyEvent swallow
                }
                // More Info takes every direction; Back closes it (above).
                if (isMoreInfoOpen) return@onPreviewKeyEvent event.key.isDirection
                if (!isDown) return@onPreviewKeyEvent false
                val showsButtons = isDetailsShown && detailsAlpha() >= DETAILS_SHOWN_THRESHOLD
                when (event.key) {
                    // Down is explicit: the dock is off screen while the carousel has focus.
                    Key.DirectionDown -> {
                        if (showsButtons && chosen == FeaturedButton.Resume) {
                            chosen = FeaturedButton.MoreInfo
                            onDetailsActivity(false)
                        } else {
                            onMoveDown()
                        }
                        true
                    }

                    Key.DirectionUp -> {
                        val moves = showsButtons && chosen == FeaturedButton.MoreInfo
                        if (moves) {
                            chosen = FeaturedButton.Resume
                            onDetailsActivity(false)
                        }
                        moves
                    }

                    Key.DirectionLeft, Key.DirectionRight -> {
                        val target = selectedIndex + if (event.key == Key.DirectionLeft) -1 else 1
                        val moves = target in items.indices
                        if (moves) {
                            onSelectedIndexChange(target)
                            onDetailsActivity(true)
                        }
                        moves
                    }

                    else -> false
                }
            }
            .semantics { contentDescription = label }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    when (chosen) {
                        FeaturedButton.Resume -> onResume(selected)
                        FeaturedButton.MoreInfo -> setMoreInfo(true)
                    }
                },
            ),
    ) {
        FeaturedSummaryScrim(
            alpha = { if (isMoreInfoOpen) 0f else detailsAlpha() },
            modifier = Modifier.align(Alignment.BottomCenter),
        )
        FeaturedPages(
            item = selected,
            slide = slide,
            neighbors = neighbors,
        ) { page ->
            FeaturedSummary(
                item = page,
                // More Info covers it; the summary hides rather than show through.
                alpha = { if (isMoreInfoOpen) 0f else detailsAlpha() },
                focus = focus,
                modifier = Modifier.align(Alignment.BottomStart),
            )
        }
        if (selectedIndex > 0 && !isMoreInfoOpen) {
            SideChevron(
                icon = GlassIcons.chevronLeft,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = FeaturedMetrics.chevronEdgeInset),
            )
        }
        if (selectedIndex < items.lastIndex && !isMoreInfoOpen) {
            SideChevron(
                icon = GlassIcons.chevronRight,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = FeaturedMetrics.chevronEdgeInset),
            )
        }
        if (items.size > 1) {
            PageDots(
                count = items.size,
                selectedIndex = selectedIndex,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = FeaturedMetrics.dotsBottomInset),
            )
        }
        if (isMoreInfoOpen) FeaturedMoreInfo(item = selected)
    }
}

private val Key.isSelect: Boolean
    get() = this == Key.DirectionCenter || this == Key.Enter || this == Key.NumPadEnter

private val Key.isDirection: Boolean
    get() = this == Key.DirectionUp || this == Key.DirectionDown ||
        this == Key.DirectionLeft || this == Key.DirectionRight

/** Select acts once the summary is more than half faded in; before that it shows it. */
private const val DETAILS_SHOWN_THRESHOLD = 0.5f

/** A round, translucent arrow at the side: there is another show that way. */
@Composable
private fun SideChevron(icon: ImageVector, modifier: Modifier = Modifier) {
    val painter = rememberVectorPainter(icon)
    Spacer(
        modifier = modifier
            .size(FeaturedMetrics.chevronSize)
            .background(FeaturedMetrics.chevronFill, CircleShape)
            .drawBehind {
                val glyph = FeaturedMetrics.chevronGlyphSize.toPx()
                val inset = (size.width - glyph) / 2f
                translate(inset, inset) {
                    with(painter) {
                        draw(
                            Size(glyph, glyph),
                            colorFilter = ColorFilter.tint(FeaturedMetrics.chevronGlyphColor),
                        )
                    }
                }
            },
    )
}

@Composable
private fun PageDots(count: Int, selectedIndex: Int, modifier: Modifier = Modifier) {
    val description = stringResource(R.string.featured_position, selectedIndex + 1, count)
    Row(
        horizontalArrangement = Arrangement.spacedBy(FeaturedMetrics.dotSpacing),
        modifier = modifier
            .background(FeaturedMetrics.dotsPlatterFill, CircleShape)
            .padding(
                horizontal = FeaturedMetrics.dotsPlatterHorizontalPadding,
                vertical = FeaturedMetrics.dotsPlatterVerticalPadding,
            )
            .semantics { contentDescription = description },
    ) {
        repeat(count) { index ->
            Box(
                modifier = Modifier
                    .size(FeaturedMetrics.dotSize)
                    .background(
                        color = if (index == selectedIndex) {
                            Color.White
                        } else {
                            Color.White.copy(alpha = 0.4f)
                        },
                        shape = CircleShape,
                    ),
            )
        }
    }
}

private const val ARTWORK_CROSSFADE_MILLIS = 450

/** Featured row measurements. */
private object FeaturedMetrics {
    /** Titles set in type wider than this ellipsize. */
    val titleArtMaxWidth = 1000.pt

    /** The box title art is fitted into, top-left aligned. */
    val titleArtBoxWidth = 547.pt
    val titleArtBoxHeight = 158.pt

    /** The hint's chevron box; the glyph draws at about 32×10 pt inside it. */
    val hintChevronSize = 48.pt

    /** A soft shadow keeps the hint legible over bright artwork. */
    val hintShadowColor = Color.Black.copy(alpha = 0.9f)
    val hintShadowOffset = 1.pt
    val hintShadowBlur = 4.pt

    /** Arrows at the sides, centred 140 pt in from each edge. */
    val chevronSize = 64.pt
    val chevronEdgeInset = 108.pt
    val chevronGlyphSize = 36.pt
    val chevronFill = Color.Black.copy(alpha = 0.3f)
    val chevronGlyphColor = Color.White.copy(alpha = 0.9f)

    /** Page dots on a faint dark platter, centred at the bottom of the screen. */
    val dotSize = 10.pt
    val dotSpacing = 10.pt
    val dotsBottomInset = 40.pt
    val dotsPlatterHorizontalPadding = 12.pt
    val dotsPlatterVerticalPadding = 8.pt
    val dotsPlatterFill = Color.Black.copy(alpha = 0.25f)
}
