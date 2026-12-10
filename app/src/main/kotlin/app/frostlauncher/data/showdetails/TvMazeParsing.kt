package app.frostlauncher.data.showdetails

import org.json.JSONArray
import org.json.JSONObject

/**
 * Reading TVmaze API responses (www.tvmaze.com/api). TVmaze covers TV shows only and has no age
 * ratings. Pure, so it can be tested with sample responses.
 */
internal object TvMazeParsing {

    /** The show's TVmaze id, if this is a show (from a lookup or a single search). */
    fun showId(json: JSONObject): Long? = json.optLong("id").takeIf { it > 0 }

    /** True if the show found by a single search really is [name]: searches are fuzzy. */
    fun isNamed(json: JSONObject, name: String): Boolean =
        json.text("name")?.let { sameName(it, name) } == true

    /** A show from `/shows/{id}?embed=cast`. */
    fun show(json: JSONObject): ShowDetails = ShowDetails(
        summary = json.text("summary")?.let(::plainText),
        genres = json.optJSONArray("genres")?.strings().orEmpty(),
        year = json.text("premiered")?.let(::yearOf),
        runtimeMinutes = (
            json.optInt("runtime").takeIf { it > 0 }
                ?: json.optInt("averageRuntime").takeIf { it > 0 }
            ),
        cast = json.optJSONObject("_embedded")?.optJSONArray("cast")?.objects().orEmpty()
            .mapNotNull { it.optJSONObject("person")?.text("name") }
            .distinct()
            .take(LEAD_CAST),
        sources = setOf(DetailsSource.TvMaze),
    )

    /** An episode from `/shows/{id}/episodebynumber`: its own summary and running time. */
    fun episode(json: JSONObject): ShowDetails = ShowDetails(
        summary = json.text("summary")?.let(::plainText),
        runtimeMinutes = json.optInt("runtime").takeIf { it > 0 },
        sources = setOf(DetailsSource.TvMaze),
    )

    private fun JSONArray.strings(): List<String> =
        (0 until length()).mapNotNull { optString(it).trim().takeIf(String::isNotEmpty) }
}

/**
 * TVmaze summaries are HTML ("<p>A <b>bold</b> start…</p>"): tags are dropped, paragraphs become
 * line breaks and the few entities it uses are decoded.
 */
internal fun plainText(html: String): String? = html
    .replace(Regex("""</p>\s*<p>""", RegexOption.IGNORE_CASE), "\n\n")
    .replace(Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE), "\n")
    .replace(Regex("""<[^>]+>"""), "")
    .replace("&quot;", "\"")
    .replace("&#39;", "'")
    .replace("&apos;", "'")
    .replace("&lt;", "<")
    .replace("&gt;", ">")
    .replace("&nbsp;", " ")
    // Last, so an escaped entity such as `&amp;lt;` stays `&lt;` instead of becoming `<`.
    .replace("&amp;", "&")
    .trim()
    .takeIf { it.isNotEmpty() }
