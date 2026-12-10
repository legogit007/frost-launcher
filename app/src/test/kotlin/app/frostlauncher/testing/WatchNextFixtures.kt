package app.frostlauncher.testing

import app.frostlauncher.data.watchnext.ExternalIds
import app.frostlauncher.data.watchnext.WatchNextItem

/** A Watch Next row with only what a test sets; everything else empty. */
fun watchNextItem(
    id: Long = 1L,
    title: String = "A Show",
    episodeTitle: String? = null,
    season: String? = null,
    episode: String? = null,
    programType: Int? = null,
    externalIds: ExternalIds = ExternalIds(),
    shortDescription: String? = null,
    longDescription: String? = null,
    durationMillis: Long? = null,
    positionMillis: Long? = null,
    releaseDate: String? = null,
    contentRating: String? = null,
    canonicalGenres: String? = null,
    videoWidth: Int? = null,
    videoHeight: Int? = null,
) = WatchNextItem(
    id = id,
    packageName = "com.example.player",
    title = title,
    episodeTitle = episodeTitle,
    seasonNumber = season,
    episodeNumber = episode,
    posterUri = null,
    thumbnailUri = null,
    logoUri = null,
    intentUri = null,
    progress = null,
    lastEngagementMillis = 0L,
    shortDescription = shortDescription,
    longDescription = longDescription,
    durationMillis = durationMillis,
    positionMillis = positionMillis,
    releaseDate = releaseDate,
    contentRating = contentRating,
    canonicalGenres = canonicalGenres,
    videoWidth = videoWidth,
    videoHeight = videoHeight,
    programType = programType,
    externalIds = externalIds,
)
