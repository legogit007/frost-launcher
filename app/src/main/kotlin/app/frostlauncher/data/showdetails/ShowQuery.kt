package app.frostlauncher.data.showdetails

import android.media.tv.TvContract.WatchNextPrograms
import app.frostlauncher.data.watchnext.WatchNextItem
import app.frostlauncher.data.watchnext.displayTitle

/**
 * What a Watch Next row says about which show or movie it is, for looking it up online. Only
 * firm facts: an id from the resume intent, or a real name. A row with neither is never looked
 * up, since a guess could show the wrong show's details.
 */
data class ShowQuery(
    val imdbId: String? = null,
    val tmdbId: Long? = null,
    val name: String? = null,
    /** True for a movie, false for a show, null when the row doesn't say. */
    val isMovie: Boolean? = null,
    /** For an episode: which one, so its own summary can be found. */
    val season: Int? = null,
    val episode: Int? = null,
) {
    val canLookUp: Boolean get() = imdbId != null || tmdbId != null || name != null

    /** Identifies the query in the cache. */
    val cacheKey: String
        get() = listOf(imdbId, tmdbId, name?.lowercase(), isMovie, season, episode)
            .joinToString("|")
}

/** The [ShowQuery] for this row; [ShowQuery.canLookUp] is false when it has nothing firm. */
fun WatchNextItem.showQuery(): ShowQuery {
    val ids = externalIds
    val isMovie = when (programType) {
        WatchNextPrograms.TYPE_MOVIE -> true

        WatchNextPrograms.TYPE_TV_SERIES,
        WatchNextPrograms.TYPE_TV_SEASON,
        WatchNextPrograms.TYPE_TV_EPISODE,
        -> false

        else -> ids.tmdbIsMovie ?: if (episodeNumber != null) false else null
    }
    return ShowQuery(
        imdbId = ids.imdbId,
        tmdbId = ids.tmdbId,
        name = ids.name ?: displayTitle(title),
        isMovie = isMovie,
        season = seasonNumber?.trim()?.toIntOrNull()?.takeIf { isMovie != true },
        episode = episodeNumber?.trim()?.toIntOrNull()?.takeIf { isMovie != true },
    )
}

/** Names compared loosely: case, accents' absence, punctuation and "The" don't matter. */
internal fun sameName(a: String, b: String): Boolean = normalizedName(a) == normalizedName(b)

private fun normalizedName(name: String): String = name.lowercase()
    .replace('&', ' ')
    .replace(Regex("""[^\p{L}\p{N}]+"""), " ")
    .trim()
    .removePrefix("the ")
    .replace(" and ", " ")
    .replace(Regex("""\s+"""), " ")
