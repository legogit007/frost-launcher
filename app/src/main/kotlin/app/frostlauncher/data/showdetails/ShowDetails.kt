package app.frostlauncher.data.showdetails

import androidx.compose.runtime.Immutable

/**
 * What the full-screen Featured row's summary shows about a show or movie. Every field is
 * optional: apps publish different things, and lookups online are off unless the user turns
 * them on.
 */
@Immutable
data class ShowDetails(
    /** A few lines about it, shown under the buttons. */
    val summary: String? = null,
    /** Everything known about it, for More Info; null when it says no more than [summary]. */
    val longSummary: String? = null,
    val genres: List<String> = emptyList(),
    val year: Int? = null,
    /** An age rating as printed on a badge: "M", "MA15+", "TV-14". */
    val rating: String? = null,
    /** Running time of the episode or movie, in minutes. */
    val runtimeMinutes: Int? = null,
    /** Lead cast, most prominent first. */
    val cast: List<String> = emptyList(),
    /** "4K" or "HD", only when the app published the video's size. */
    val quality: String? = null,
    /** Where any of this came from, for the credits under More Info. */
    val sources: Set<DetailsSource> = emptySet(),
) {
    /**
     * These details with the gaps filled from [other]; what is already here wins. The app's own
     * words come first, then each source in the order they are merged.
     */
    fun orElse(other: ShowDetails?): ShowDetails {
        if (other == null) return this
        val summaryHere = summary ?: other.summary
        val longHere = longSummary ?: other.longSummary
        return ShowDetails(
            summary = summaryHere,
            longSummary = longHere?.takeUnless { it == summaryHere },
            genres = genres.ifEmpty { other.genres },
            year = year ?: other.year,
            rating = rating ?: other.rating,
            runtimeMinutes = runtimeMinutes ?: other.runtimeMinutes,
            cast = cast.ifEmpty { other.cast },
            quality = quality ?: other.quality,
            sources = sources + other.sources,
        )
    }
}

/** Where show details came from. */
enum class DetailsSource {
    /** The app that published the Watch Next row. */
    App,
    Tmdb,
    TvMaze,
}
