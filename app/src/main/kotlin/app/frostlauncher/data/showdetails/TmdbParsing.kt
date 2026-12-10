package app.frostlauncher.data.showdetails

import org.json.JSONArray
import org.json.JSONObject

/**
 * Reading TMDB API v3 responses (developer.themoviedb.org). Pure, so it can be tested with
 * sample responses.
 */
internal object TmdbParsing {

    /** A show or movie found on TMDB. */
    data class Match(val id: Long, val isMovie: Boolean)

    /**
     * The show or movie behind an IMDb id, from `/3/find/{id}?external_source=imdb_id`. An
     * episode's IMDb id resolves to its show.
     */
    fun findResult(json: JSONObject): Match? {
        json.optJSONArray("tv_results")?.firstObject()?.optLong("id")?.takeIf { it > 0 }
            ?.let { return Match(it, isMovie = false) }
        json.optJSONArray("movie_results")?.firstObject()?.optLong("id")?.takeIf { it > 0 }
            ?.let { return Match(it, isMovie = true) }
        json.optJSONArray("tv_episode_results")?.firstObject()?.optLong("show_id")
            ?.takeIf { it > 0 }?.let { return Match(it, isMovie = false) }
        return null
    }

    /**
     * The result of `/3/search/tv` or `/3/search/movie` whose name is [name]. Only an exact
     * match (ignoring case and punctuation) counts; among several, the most popular wins.
     */
    fun searchResult(json: JSONObject, name: String, isMovie: Boolean): Match? {
        val results = json.optJSONArray("results") ?: return null
        val nameKeys =
            if (isMovie) listOf("title", "original_title") else listOf("name", "original_name")
        return results.objects()
            .filter { result -> nameKeys.any { key -> sameName(result.optString(key), name) } }
            .maxByOrNull { it.optDouble("popularity", 0.0) }
            ?.optLong("id")?.takeIf { it > 0 }
            ?.let { Match(it, isMovie) }
    }

    /**
     * A show from `/3/tv/{id}?append_to_response=content_ratings,aggregate_credits`, with
     * [country]'s age rating (or the US one when it has none).
     */
    fun show(json: JSONObject, country: String): ShowDetails {
        val overview = json.text("overview")
        val ratings = json.optJSONObject("content_ratings")?.optJSONArray("results")
        return ShowDetails(
            summary = overview,
            genres = json.names("genres"),
            year = json.text("first_air_date")?.let(::yearOf),
            rating = ratings?.let { ratingFor(it, country) { entry -> entry.text("rating") } },
            runtimeMinutes = json.optJSONArray("episode_run_time")?.let { runs ->
                (0 until runs.length()).map(runs::optInt).firstOrNull { it > 0 }
            },
            cast = json.optJSONObject("aggregate_credits")?.let(::leadCast).orEmpty(),
            sources = setOf(DetailsSource.Tmdb),
        )
    }

    /** An episode from `/3/tv/{id}/season/{s}/episode/{e}`: its own summary and running time. */
    fun episode(json: JSONObject): ShowDetails = ShowDetails(
        summary = json.text("overview"),
        runtimeMinutes = json.optInt("runtime").takeIf { it > 0 },
        sources = setOf(DetailsSource.Tmdb),
    )

    /** A movie from `/3/movie/{id}?append_to_response=release_dates,credits`. */
    fun movie(json: JSONObject, country: String): ShowDetails {
        val releases = json.optJSONObject("release_dates")?.optJSONArray("results")
        return ShowDetails(
            summary = json.text("overview"),
            genres = json.names("genres"),
            year = json.text("release_date")?.let(::yearOf),
            rating = releases?.let {
                ratingFor(it, country) { entry ->
                    entry.optJSONArray("release_dates")?.objects()
                        ?.mapNotNull { date -> date.text("certification") }?.firstOrNull()
                }
            },
            runtimeMinutes = json.optInt("runtime").takeIf { it > 0 },
            cast = json.optJSONObject("credits")?.let(::leadCast).orEmpty(),
            sources = setOf(DetailsSource.Tmdb),
        )
    }

    /** The rating for [country] if it has one, else the US rating, else none. */
    private fun ratingFor(
        results: JSONArray,
        country: String,
        rating: (JSONObject) -> String?,
    ): String? {
        val byCountry = results.objects().associateBy { it.optString("iso_3166_1").uppercase() }
        return listOf(country.uppercase(), FALLBACK_COUNTRY).distinct()
            .firstNotNullOfOrNull { code -> byCountry[code]?.let(rating) }
    }

    /** The first few cast members by billing order. */
    private fun leadCast(credits: JSONObject): List<String> =
        credits.optJSONArray("cast")?.objects().orEmpty()
            .sortedBy { it.optInt("order", Int.MAX_VALUE) }
            .mapNotNull { it.text("name") }
            .distinct()
            .take(LEAD_CAST)

    private const val FALLBACK_COUNTRY = "US"
}

/** How many cast members the summary names. */
internal const val LEAD_CAST = 3

internal fun JSONArray.objects(): List<JSONObject> = (0 until length()).mapNotNull(::optJSONObject)

internal fun JSONArray.firstObject(): JSONObject? = if (length() > 0) optJSONObject(0) else null

/** A non-blank string field, or null ("null" included, as org.json reads JSON nulls). */
internal fun JSONObject.text(key: String): String? =
    if (isNull(key)) null else optString(key).trim().takeIf { it.isNotEmpty() }

/** The "name" of each object in an array field, such as genres. */
internal fun JSONObject.names(key: String): List<String> =
    optJSONArray(key)?.objects().orEmpty().mapNotNull { it.text("name") }
