package app.frostlauncher.data.showdetails

import org.json.JSONArray
import org.json.JSONObject

/** [ShowDetails] to and from JSON, for the cache on the device. */
internal object ShowDetailsCodec {

    fun encode(details: ShowDetails): JSONObject = JSONObject().apply {
        details.summary?.let { put(SUMMARY, it) }
        details.longSummary?.let { put(LONG_SUMMARY, it) }
        put(GENRES, JSONArray(details.genres))
        details.year?.let { put(YEAR, it) }
        details.rating?.let { put(RATING, it) }
        details.runtimeMinutes?.let { put(RUNTIME, it) }
        put(CAST, JSONArray(details.cast))
        details.quality?.let { put(QUALITY, it) }
        put(SOURCES, JSONArray(details.sources.map { it.name }))
    }

    fun decode(json: JSONObject): ShowDetails = ShowDetails(
        summary = json.text(SUMMARY),
        longSummary = json.text(LONG_SUMMARY),
        genres = json.optJSONArray(GENRES)?.strings().orEmpty(),
        year = json.optInt(YEAR).takeIf { it > 0 },
        rating = json.text(RATING),
        runtimeMinutes = json.optInt(RUNTIME).takeIf { it > 0 },
        cast = json.optJSONArray(CAST)?.strings().orEmpty(),
        quality = json.text(QUALITY),
        sources = json.optJSONArray(SOURCES)?.strings().orEmpty()
            .mapNotNull { name -> DetailsSource.entries.firstOrNull { it.name == name } }
            .toSet(),
    )

    private fun JSONArray.strings(): List<String> =
        (0 until length()).mapNotNull { optString(it).trim().takeIf(String::isNotEmpty) }

    private const val SUMMARY = "summary"
    private const val LONG_SUMMARY = "longSummary"
    private const val GENRES = "genres"
    private const val YEAR = "year"
    private const val RATING = "rating"
    private const val RUNTIME = "runtime"
    private const val CAST = "cast"
    private const val QUALITY = "quality"
    private const val SOURCES = "sources"
}
