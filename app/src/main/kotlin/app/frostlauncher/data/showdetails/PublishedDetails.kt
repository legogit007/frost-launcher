package app.frostlauncher.data.showdetails

import app.frostlauncher.data.watchnext.WatchNextItem

/**
 * The details the app itself published in Watch Next, read without going online. [genreNames]
 * turns the encoded canonical genres into words (Android's decoder, injected so this stays
 * testable).
 */
fun WatchNextItem.publishedDetails(
    genreNames: (encoded: String) -> List<String> = ::decodeCanonicalGenres,
): ShowDetails {
    val summary = shortDescription ?: longDescription
    return ShowDetails(
        summary = summary,
        longSummary = longDescription?.takeUnless { it == summary },
        genres = canonicalGenres?.let(genreNames).orEmpty(),
        year = releaseDate?.let(::yearOf),
        rating = contentRating?.let(::ratingBadge),
        runtimeMinutes = durationMillis?.takeIf { it >= MIN_PLAUSIBLE_RUNTIME_MILLIS }
            ?.let { (it / MILLIS_PER_MINUTE).toInt() },
        quality = qualityOf(videoWidth, videoHeight),
        sources = if (summary != null) setOf(DetailsSource.App) else emptySet(),
    )
}

/** The year at the start of "yyyy", "yyyy-MM-dd" or an ISO 8601 time; null otherwise. */
internal fun yearOf(date: String): Int? =
    YEAR.find(date.trim())?.value?.toInt()?.takeIf { it in 1870..2200 }

/**
 * The badge for the first of Watch Next's flattened content ratings, which read
 * "domain/RATING_SYSTEM/RATING[/SUB_RATING…]", e.g. "com.android.tv/AU_TV/AU_TV_MA" → "MA".
 * The rating usually repeats its system as a prefix, which is dropped; underscores become the
 * symbols ratings print with where that is unambiguous ("15_PLUS" → "15+").
 */
internal fun ratingBadge(flattened: String): String? {
    val first = flattened.split(',').firstOrNull()?.trim().orEmpty()
    val parts = first.split('/')
    if (parts.size < 3) return null
    val system = parts[1]
    val rating = parts[2].removePrefix("${system}_").ifEmpty { return null }
    val badge = rating
        .replace("_PLUS", "+")
        .replace('_', '-')
    // US TV ratings print with their prefix: "TV-14", "TV-MA".
    return if (system == "US_TV" && !badge.startsWith("TV")) "TV-$badge" else badge
}

/** "4K" from 3840×2160 up, "HD" from 1280×720 up; null when the app gave no size. */
internal fun qualityOf(width: Int?, height: Int?): String? {
    if (width == null && height == null) return null
    val w = width ?: 0
    val h = height ?: 0
    return when {
        w >= UHD_WIDTH || h >= UHD_HEIGHT -> "4K"
        w >= HD_WIDTH || h >= HD_HEIGHT -> "HD"
        else -> null
    }
}

/**
 * Android's canonical genres ("DRAMA,FAMILY_KIDS") as words ("Drama", "Family & Kids"). Escaped
 * commas aren't used by any canonical genre, so a plain split is enough.
 */
internal fun decodeCanonicalGenres(encoded: String): List<String> =
    encoded.split(',').map { it.trim() }.filter { it.isNotEmpty() }.map { genre ->
        GENRE_NAMES[genre] ?: genre.lowercase().replace('_', ' ')
            .replaceFirstChar { it.uppercase() }
    }

/** Shorter "running times" are apps reporting seconds or placeholders; they aren't shown. */
private const val MIN_PLAUSIBLE_RUNTIME_MILLIS = 2 * 60_000L
private const val MILLIS_PER_MINUTE = 60_000L
private const val UHD_WIDTH = 3840
private const val UHD_HEIGHT = 2160
private const val HD_WIDTH = 1280
private const val HD_HEIGHT = 720
private val YEAR = Regex("""^\d{4}""")

private val GENRE_NAMES = mapOf(
    "FAMILY_KIDS" to "Family & Kids",
    "ANIMAL_WILDLIFE" to "Animals & Wildlife",
    "LIFE_STYLE" to "Lifestyle",
    "TECH_SCIENCE" to "Tech & Science",
)
