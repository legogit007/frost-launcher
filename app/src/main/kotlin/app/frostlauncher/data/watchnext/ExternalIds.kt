package app.frostlauncher.data.watchnext

/**
 * Identifiers that pin down which show or movie a Watch Next row is, found in the app's resume
 * intent. Watch Next has no column for them, but some apps put an IMDb or TMDB id among the
 * intent's extras, which is far more reliable than searching by name.
 */
data class ExternalIds(
    /** An IMDb title id, "tt" and digits; for an episode it may be the show's id. */
    val imdbId: String? = null,
    /** A TMDB id, when an extra names it as one; [tmdbIsMovie] says which kind. */
    val tmdbId: Long? = null,
    val tmdbIsMovie: Boolean? = null,
    /** The show or movie's name, when an extra carries it under a clear key. */
    val name: String? = null,
) {
    val isEmpty: Boolean get() = imdbId == null && tmdbId == null && name == null
}

/**
 * Finds identifiers among an intent's string extras, given as key to value.
 *
 * - IMDb: any value that is an IMDb title id ("tt" and 7–10 digits), alone or leading a value
 *   like "tt9000001:1:1" (a show id followed by season and episode). A value under a key naming
 *   IMDb wins over one found elsewhere.
 * - TMDB: a number under a key that names TMDB ("tmdb", "tmdbId", "tmdb_id"); a key or a type
 *   extra mentioning "movie" or "tv"/"series" says which kind, if any does.
 * - Name: a value under "name", "title", "showName", "seriesName" or "seriesTitle".
 */
fun externalIdsIn(extras: List<Pair<String, String>>): ExternalIds {
    var imdb: String? = null
    var imdbFromNamedKey = false
    var tmdb: Long? = null
    var name: String? = null
    var kind: Boolean? = null
    for ((key, value) in extras) {
        val lowerKey = key.lowercase()
        IMDB_ID.find(value.trim())?.let { match ->
            val named = "imdb" in lowerKey
            if (imdb == null || (named && !imdbFromNamedKey)) {
                imdb = match.value
                imdbFromNamedKey = named
            }
        }
        if ("tmdb" in lowerKey) {
            value.trim().toLongOrNull()?.takeIf { it > 0 }?.let { tmdb = it }
            kindOf(lowerKey)?.let { kind = it }
        }
        if (lowerKey in TYPE_KEYS) kindOf(value.lowercase())?.let { kind = it }
        if (lowerKey in NAME_KEYS && name == null) {
            name = value.trim().takeIf { it.isNotEmpty() && displayTitle(it) != null }
        }
    }
    return ExternalIds(
        imdbId = imdb,
        tmdbId = tmdb,
        tmdbIsMovie = kind.takeIf { tmdb != null },
        name = name,
    )
}

/** True for a movie, false for a show, null if [text] says neither. */
private fun kindOf(text: String): Boolean? = when {
    "movie" in text || "film" in text -> true

    "series" in text || "show" in text || text == "tv" || "tv_" in text || "tvshow" in text ->
        false

    else -> null
}

private val IMDB_ID = Regex("""^tt\d{7,10}(?=$|[^0-9])""")
private val TYPE_KEYS = setOf("type", "contenttype", "content_type", "mediatype", "media_type")
private val NAME_KEYS = setOf("name", "title", "showname", "seriesname", "seriestitle")
