package app.frostlauncher.feature.home

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import app.frostlauncher.R
import app.frostlauncher.core.designsystem.GlassColors
import app.frostlauncher.core.designsystem.GlassIcons
import app.frostlauncher.core.designsystem.GlassLayout
import app.frostlauncher.core.designsystem.GlassTypography
import app.frostlauncher.core.designsystem.pt
import app.frostlauncher.data.showdetails.DetailsSource
import app.frostlauncher.data.watchnext.displayTitle

/** The full-screen Featured row's two buttons. */
enum class FeaturedButton { Resume, MoreInfo }

/**
 * One piece of the line under the summary: plain text ("Drama", "2025"), an outlined badge (an
 * age rating) or a filled badge (video quality).
 */
@Immutable
data class MetadataPart(val text: String, val style: Style) {
    enum class Style { Plain, Outlined, Filled }
}

/** The labels [metadataParts] needs, from resources; plain values so it can be tested. */
data class MetadataLabels(
    val episode: (season: String, episode: String) -> String,
    val minutes: (Int) -> String,
    val hoursMinutes: (hours: Int, minutes: Int) -> String,
    val minutesLeft: (Int) -> String,
)

/**
 * The line under the summary: genre, year, age rating, episode, running time (or time left) and
 * video quality, each only when known.
 */
fun metadataParts(item: ContinueWatchingItem, labels: MetadataLabels): List<MetadataPart> {
    val details = item.details
    val watchNext = item.item
    return buildList {
        details.genres.firstOrNull()?.let { add(MetadataPart(it, MetadataPart.Style.Plain)) }
        details.year?.let { add(MetadataPart(it.toString(), MetadataPart.Style.Plain)) }
        details.rating?.let { add(MetadataPart(it, MetadataPart.Style.Outlined)) }
        val season = watchNext.seasonNumber?.trim()?.takeIf { it.isNotEmpty() && it != "0" }
        val episode = watchNext.episodeNumber?.trim()?.takeIf { it.isNotEmpty() }
        if (season != null && episode != null) {
            add(MetadataPart(labels.episode(season, episode), MetadataPart.Style.Plain))
        }
        val left = minutesLeft(watchNext.durationMillis, watchNext.positionMillis)
        val time = when {
            left != null -> labels.minutesLeft(left)

            details.runtimeMinutes != null -> details.runtimeMinutes.let { total ->
                if (total >= MINUTES_PER_HOUR) {
                    labels.hoursMinutes(total / MINUTES_PER_HOUR, total % MINUTES_PER_HOUR)
                } else {
                    labels.minutes(total)
                }
            }

            else -> null
        }
        time?.let { add(MetadataPart(it, MetadataPart.Style.Plain)) }
        details.quality?.let { add(MetadataPart(it, MetadataPart.Style.Filled)) }
    }
}

/**
 * Minutes left to watch, when the app reported a believable running time (some report seconds
 * as milliseconds) and the user has started; null otherwise.
 */
internal fun minutesLeft(durationMillis: Long?, positionMillis: Long?): Int? {
    if (durationMillis == null || positionMillis == null) return null
    if (durationMillis < MIN_PLAUSIBLE_DURATION_MILLIS || positionMillis <= 0) return null
    val left = durationMillis - positionMillis
    if (left <= 0) return null
    return ((left + MILLIS_PER_MINUTE - 1) / MILLIS_PER_MINUTE).toInt()
}

/** The episode's own name, when it says more than the show's name or its numbering. */
internal fun ContinueWatchingItem.episodeName(): String? {
    val name = item.episodeTitle?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val show = displayTitle(item.title)
    return name.takeUnless { show != null && it.equals(show, ignoreCase = true) }
}

/**
 * The full-screen summary for one show, laid out across the bottom of the screen: the app's
 * name over the buttons on the left, what it's about and its details in the middle, and who is
 * in it on the right. Faded as one layer the size of the summary.
 *
 * @param focus how focused each button looks, 0–1.
 */
@Composable
fun FeaturedSummary(
    item: ContinueWatchingItem,
    alpha: () -> Float,
    focus: (FeaturedButton) -> Float,
    modifier: Modifier = Modifier,
) {
    val labels = rememberMetadataLabels()
    val parts = metadataParts(item, labels)
    Column(
        modifier = modifier
            .padding(
                start = GlassLayout.appGridSideMargin,
                end = SummaryMetrics.endInset,
                bottom = SummaryMetrics.bottomInset,
            )
            .fillMaxWidth()
            .graphicsLayer { this.alpha = alpha() },
    ) {
        val source = if (item.recommendation != null) {
            stringResource(R.string.featured_trending)
        } else {
            item.appLabel
        }
        // Above the buttons, outside the row, so the text beside them starts level with Resume.
        source?.let { label ->
            BasicText(
                text = label,
                style = GlassTypography.caption1.copy(
                    color = GlassColors.secondaryLabel,
                    textAlign = TextAlign.Center,
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .width(SummaryMetrics.buttonWidth)
                    .padding(bottom = SummaryMetrics.buttonSpacing),
            )
        }
        // Every column starts at the top of Resume. The row is always the height of the
        // fullest text, so the buttons stay put from show to show and only the text's end moves.
        Row(modifier = Modifier.heightIn(min = SummaryMetrics.textBoxHeight)) {
            Column(
                verticalArrangement = Arrangement.spacedBy(SummaryMetrics.buttonSpacing),
                modifier = Modifier.width(SummaryMetrics.buttonWidth),
            ) {
                val resume = resumeButtonOf(item)
                SummaryButton(
                    label = stringResource(resume.label),
                    icon = resume.icon,
                    focus = { focus(FeaturedButton.Resume) },
                )
                SummaryButton(
                    label = stringResource(R.string.featured_more_info),
                    icon = GlassIcons.info,
                    focus = { focus(FeaturedButton.MoreInfo) },
                )
            }
            Spacer(Modifier.width(SummaryMetrics.columnSpacing))
            Column(modifier = Modifier.weight(1f)) {
                val episodeName = item.episodeName()
                episodeName?.let { name ->
                    BasicText(
                        text = name,
                        style = GlassTypography.body.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                item.details.summary?.let { summary ->
                    BasicText(
                        text = summary,
                        style = GlassTypography.body,
                        // The episode's name is one of the lines, so the text never outgrows
                        // the row.
                        maxLines = TEXT_LINES - if (episodeName != null) 1 else 0,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (parts.isNotEmpty()) {
                    Spacer(Modifier.height(SummaryMetrics.metadataSpacing))
                    MetadataLine(parts)
                }
            }
            if (item.details.cast.isNotEmpty()) {
                Spacer(Modifier.width(SummaryMetrics.columnSpacing))
                Starring(
                    cast = item.details.cast,
                    modifier = Modifier.width(SummaryMetrics.castWidth),
                )
            }
        }
    }
}

/**
 * The dark fade under the summary, so its white text stays legible over bright artwork. It
 * doesn't move with the shows, and draws nothing while the summary is hidden.
 *
 * @param alpha the summary's own fade, 0–1; read while drawing, so a fade only redraws.
 */
@Composable
fun FeaturedSummaryScrim(alpha: () -> Float, modifier: Modifier = Modifier) {
    Spacer(
        modifier = modifier
            .fillMaxWidth()
            .height(SummaryMetrics.scrimHeight)
            .drawWithCache {
                val brush = Brush.verticalGradient(*SummaryMetrics.scrimStops)
                onDrawBehind {
                    val amount = alpha().coerceIn(0f, 1f)
                    if (amount > 0f) drawRect(brush, alpha = amount)
                }
            },
    )
}

/** What the first summary button says and shows. */
internal data class ResumeButton(@StringRes val label: Int, val icon: ImageVector)

/**
 * Resume for a show being watched. A recommendation isn't in any app yet: it opens in Nuvio when
 * the user chose that ([ContinueWatchingItem.opensInNuvio]), otherwise the TV's search finds it.
 */
internal fun resumeButtonOf(item: ContinueWatchingItem): ResumeButton = when {
    item.recommendation == null -> ResumeButton(R.string.featured_resume, GlassIcons.play)
    item.opensInNuvio -> ResumeButton(R.string.featured_watch_in_nuvio, GlassIcons.play)
    else -> ResumeButton(R.string.featured_search, GlassIcons.search)
}

/**
 * A pill button: white with dark content when focused, dark and translucent otherwise. It only
 * shows state: the carousel around it takes focus and clicks.
 */
@Composable
private fun SummaryButton(label: String, icon: ImageVector, focus: () -> Float) {
    val painter = rememberVectorPainter(icon)
    val amount = { focus().coerceIn(0f, 1f) }
    val content = { lerp(Color.White, SummaryMetrics.focusedContent, amount()) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = Modifier
            .graphicsLayer {
                val scale = 1f + (FOCUSED_BUTTON_SCALE - 1f) * focus()
                scaleX = scale
                scaleY = scale
            }
            .clearAndSetSemantics {}
            .width(SummaryMetrics.buttonWidth)
            .height(SummaryMetrics.buttonHeight)
            .clip(CircleShape)
            .drawBehind {
                drawRect(SummaryMetrics.buttonFill)
                drawRect(Color.White, alpha = amount())
            },
    ) {
        Spacer(
            modifier = Modifier
                .size(SummaryMetrics.buttonGlyphSize)
                .drawBehind {
                    with(painter) { draw(size, colorFilter = ColorFilter.tint(content())) }
                },
        )
        Spacer(Modifier.width(SummaryMetrics.buttonGlyphSpacing))
        BasicText(text = label, style = GlassTypography.headline, color = content)
    }
}

@Composable
private fun MetadataLine(parts: List<MetadataPart>) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SummaryMetrics.metadataGap),
    ) {
        parts.forEach { part ->
            when (part.style) {
                MetadataPart.Style.Plain -> BasicText(
                    text = part.text,
                    style = GlassTypography.callout.copy(color = GlassColors.secondaryLabel),
                    maxLines = 1,
                )

                MetadataPart.Style.Outlined -> BasicText(
                    text = part.text,
                    style = GlassTypography.caption2.copy(
                        color = GlassColors.secondaryLabel,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    maxLines = 1,
                    modifier = Modifier
                        .border(
                            SummaryMetrics.badgeStroke,
                            GlassColors.secondaryLabel,
                            SummaryMetrics.badgeShape,
                        )
                        .padding(
                            horizontal = SummaryMetrics.badgePaddingHorizontal,
                            vertical = SummaryMetrics.badgePaddingVertical,
                        ),
                )

                MetadataPart.Style.Filled -> BasicText(
                    text = part.text,
                    style = GlassTypography.caption2.copy(
                        color = SummaryMetrics.focusedContent,
                        fontWeight = FontWeight.Bold,
                    ),
                    maxLines = 1,
                    modifier = Modifier
                        .background(GlassColors.secondaryLabel, SummaryMetrics.badgeShape)
                        .padding(
                            horizontal = SummaryMetrics.badgePaddingHorizontal,
                            vertical = SummaryMetrics.badgePaddingVertical,
                        ),
                )
            }
        }
    }
}

/** "Starring" in grey, then the names. */
@Composable
private fun Starring(cast: List<String>, modifier: Modifier = Modifier, maxLines: Int = 3) {
    val heading = stringResource(R.string.featured_starring)
    BasicText(
        text = buildAnnotatedString {
            withStyle(SpanStyle(color = GlassColors.secondaryLabel)) { append(heading) }
            append(" ")
            append(cast.joinToString(", "))
        },
        style = GlassTypography.body,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

/**
 * More Info: everything known about the show over the dimmed artwork, under its title art (which
 * stays above it). Select or Back closes it.
 */
@Composable
fun FeaturedMoreInfo(item: ContinueWatchingItem, modifier: Modifier = Modifier) {
    val details = item.details
    val labels = rememberMetadataLabels()
    val parts = metadataParts(item, labels)
    Box(modifier = modifier.fillMaxSize().background(SummaryMetrics.moreInfoScrim)) {
        Column(
            verticalArrangement = Arrangement.spacedBy(SummaryMetrics.moreInfoSpacing),
            modifier = Modifier
                .padding(
                    start = GlassLayout.appGridSideMargin,
                    top = SummaryMetrics.moreInfoTop,
                    end = GlassLayout.appGridSideMargin,
                    bottom = GlassLayout.safeAreaVertical,
                )
                .width(SummaryMetrics.moreInfoWidth),
        ) {
            if (parts.isNotEmpty()) MetadataLine(parts)
            item.episodeName()?.let { name ->
                BasicText(
                    text = name,
                    style = GlassTypography.callout.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            details.summary?.let { summary ->
                BasicText(
                    text = summary,
                    style = GlassTypography.body,
                    maxLines = MORE_INFO_LINES,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            details.longSummary?.let { more ->
                BasicText(
                    text = stringResource(R.string.featured_about_show),
                    style = GlassTypography.caption1.copy(color = GlassColors.secondaryLabel),
                )
                BasicText(
                    text = more,
                    style = GlassTypography.body,
                    maxLines = MORE_INFO_LINES,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (details.cast.isNotEmpty()) Starring(details.cast, maxLines = 2)
            val sources = buildList {
                if (DetailsSource.Tmdb in details.sources) add("TMDB")
                if (DetailsSource.TvMaze in details.sources) add("TVmaze")
            }
            if (sources.isNotEmpty()) {
                BasicText(
                    text = stringResource(
                        R.string.featured_details_from,
                        sources.joinToString(", "),
                    ),
                    style = GlassTypography.caption2.copy(color = GlassColors.secondaryLabel),
                )
            }
        }
    }
}

@Composable
private fun rememberMetadataLabels(): MetadataLabels {
    val episodeFormat = stringResource(R.string.featured_episode)
    val minutesFormat = stringResource(R.string.featured_minutes)
    val hoursFormat = stringResource(R.string.featured_hours_minutes)
    val leftFormat = stringResource(R.string.featured_minutes_left)
    return MetadataLabels(
        episode = { season, episode -> episodeFormat.format(season, episode) },
        minutes = { minutesFormat.format(it) },
        hoursMinutes = { hours, minutes -> hoursFormat.format(hours, minutes) },
        minutesLeft = { leftFormat.format(it) },
    )
}

/** Lines of text beside the buttons (the episode's name and summary); More Info shows the rest. */
private const val TEXT_LINES = 4
private const val MORE_INFO_LINES = 8
private const val FOCUSED_BUTTON_SCALE = 1.05f
private const val MINUTES_PER_HOUR = 60
private const val MILLIS_PER_MINUTE = 60_000L
private const val MIN_PLAUSIBLE_DURATION_MILLIS = 2 * 60_000L

/** Summary measurements, tuned on device against the reference layout. */
private object SummaryMetrics {
    /** The summary ends this far above the bottom edge, clear of the page dots. */
    val bottomInset = 84.pt

    /** The text stops at the right arrow's inner edge (108 pt in, 64 pt wide). */
    val endInset = 172.pt

    /**
     * The fullest text beside the buttons: [TEXT_LINES] lines of body (36 pt leading), the gap,
     * and the metadata line (callout, 38 pt leading). Taller than the two buttons (184 pt).
     */
    val textBoxHeight = (TEXT_LINES * 36 + 10 + 38).pt

    /**
     * The fade under the summary: clear at its top, darkest at the bottom edge. It starts well
     * above the summary's top (the app's name over the buttons) so the edge isn't seen.
     */
    val scrimHeight = 520.pt
    val scrimStops = arrayOf(
        0f to Color.Transparent,
        0.45f to Color.Black.copy(alpha = 0.45f),
        1f to Color.Black.copy(alpha = 0.7f),
    )
    val buttonWidth = 390.pt
    val buttonHeight = 84.pt
    val buttonSpacing = 16.pt
    val buttonGlyphSize = 30.pt
    val buttonGlyphSpacing = 12.pt
    val buttonFill = Color.Black.copy(alpha = 0.45f)
    val focusedContent = Color(0xFF1C1C1E)
    val columnSpacing = 40.pt
    val castWidth = 420.pt
    val metadataSpacing = 10.pt
    val metadataGap = 18.pt
    val badgeShape = RoundedCornerShape(8.pt)
    val badgeStroke = 2.pt
    val badgePaddingHorizontal = 10.pt
    val badgePaddingVertical = 2.pt
    val moreInfoScrim = Color.Black.copy(alpha = 0.78f)

    /** Below the title art box (83 pt down, 158 pt tall). */
    val moreInfoTop = 290.pt
    val moreInfoWidth = 1300.pt
    val moreInfoSpacing = 18.pt
}
