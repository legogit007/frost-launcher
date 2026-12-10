package app.frostlauncher.data.recommendations

import android.content.Context
import android.util.Log
import app.frostlauncher.data.showdetails.HttpGet
import app.frostlauncher.data.showdetails.HttpResponse
import app.frostlauncher.data.showdetails.UrlConnectionGet
import app.frostlauncher.data.showdetails.objects
import app.frostlauncher.data.showdetails.text
import app.frostlauncher.data.showdetails.tmdbGet
import app.frostlauncher.data.showdetails.userAgent
import app.frostlauncher.data.showdetails.yearOf
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.util.Locale
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** A series or movie trending on TMDB today, shown after Continue watching. */
data class Recommendation(
    val tmdbId: Long,
    val isMovie: Boolean,
    val title: String,
    val overview: String?,
    val year: Int?,
    /** Landscape key art, full screen behind the Featured row. */
    val backdropUrl: String,
    /** Title art (a transparent logo) in the user's language or English, when TMDB has one. */
    val logoUrl: String?,
)

/** Today's recommendations. */
interface RecommendationsRepository {

    /** Today's picks if already fetched for [day], without asking anyone; null otherwise. */
    fun remembered(day: Long): List<Recommendation>?

    /**
     * Up to [count] series and movies trending on TMDB on [day] (days since 1970-01-01), each
     * with landscape art. Fetched once a day and kept; empty without a TMDB key, or while TMDB
     * can't be reached (asked again at most every [RETRY_AFTER_FAILURE_MILLIS]).
     */
    suspend fun picks(day: Long, count: Int): List<Recommendation>
}

/** Waiting time after TMDB couldn't be reached, so a failing network isn't asked repeatedly. */
internal const val RETRY_AFTER_FAILURE_MILLIS = 30L * 60 * 1000

/** The repository for the app: the platform's HTTP client and a small cache file. */
fun tmdbRecommendationsRepository(
    context: Context,
    tmdbKey: StateFlow<String?>,
): RecommendationsRepository = TmdbRecommendationsRepository(
    http = UrlConnectionGet(userAgent = userAgent(context)),
    tmdbKey = tmdbKey,
    cacheDir = File(context.cacheDir, "recommendations"),
)

/**
 * Today's trending list (`/3/trending/all/day`) in the device's language, then each pick's title
 * art (`/3/{tv|movie}/{id}/images`): one request a day for the list and one per pick. Nothing
 * about the user is sent, only their key and language.
 */
class TmdbRecommendationsRepository(
    private val http: HttpGet,
    private val tmdbKey: StateFlow<String?>,
    private val cacheDir: File,
    private val clock: () -> Long = System::currentTimeMillis,
    private val locale: () -> Locale = Locale::getDefault,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : RecommendationsRepository {

    private val fetches = Mutex()

    // Written under [fetches] on an IO thread, read by [remembered] on the main thread.
    @Volatile
    private var memory: Pair<String, List<Recommendation>>? = null

    @Volatile
    private var failedAt: Long? = null

    override fun remembered(day: Long): List<Recommendation>? {
        val key = tmdbKey.value ?: return null
        return memory?.takeIf { it.first == cacheName(day, key) }?.second
    }

    override suspend fun picks(day: Long, count: Int): List<Recommendation> = fetches.withLock {
        val key = tmdbKey.value ?: return emptyList()
        val name = cacheName(day, key)
        memory?.takeIf { it.first == name }?.let { return it.second.take(count) }
        read(name)?.let { saved ->
            memory = name to saved
            return saved.take(count)
        }
        failedAt?.let { if (clock() - it in 0 until RETRY_AFTER_FAILURE_MILLIS) return emptyList() }

        val language = locale().toLanguageTag().ifEmpty { "en-US" }
        val trending = json(
            http.tmdbGet("/3/trending/all/day", mapOf("language" to language), key),
        ) ?: return failed()
        val chosen = TmdbTrending.candidates(trending).take(count)
        var complete = true
        val withLogos = chosen.map { pick ->
            val path = "/3/${if (pick.isMovie) "movie" else "tv"}/${pick.tmdbId}/images"
            val languages = listOf(locale().language, "en", "null").distinct().joinToString(",")
            val response = http.tmdbGet(path, mapOf("include_image_language" to languages), key)
            if (response.status != HttpURLConnection.HTTP_OK) complete = false
            val logo = json(response)?.let { TmdbTrending.logo(it, locale().language) }
            pick.copy(logoUrl = logo)
        }
        failedAt = null
        // Kept for the day only when every request answered; otherwise asked again next time.
        if (complete) {
            memory = name to withLogos
            write(name, withLogos)
        }
        withLogos
    }

    private fun failed(): List<Recommendation> {
        failedAt = clock()
        return emptyList()
    }

    private fun json(response: HttpResponse): JSONObject? {
        if (response.status != HttpURLConnection.HTTP_OK) return null
        return try {
            JSONObject(response.body.orEmpty())
        } catch (e: JSONException) {
            null
        }
    }

    /** One file per day, language and key; older ones are removed when a new one is written. */
    private fun cacheName(day: Long, key: String): String =
        "day-$day-${locale().toLanguageTag()}-${key.hashCode().toUInt()}.json"

    private suspend fun read(name: String): List<Recommendation>? = withContext(ioDispatcher) {
        val file = File(cacheDir, name)
        if (!file.exists()) return@withContext null
        try {
            RecommendationCodec.decode(JSONArray(file.readText()))
        } catch (e: IOException) {
            null
        } catch (e: JSONException) {
            null
        }
    }

    private suspend fun write(name: String, picks: List<Recommendation>) =
        withContext(ioDispatcher) {
            try {
                cacheDir.mkdirs()
                cacheDir.listFiles()?.filter { it.name != name }?.forEach { it.delete() }
                File(cacheDir, name).writeText(RecommendationCodec.encode(picks).toString())
            } catch (e: IOException) {
                Log.w(TAG, "Recommendations not cached", e)
            }
        }

    private companion object {
        const val TAG = "Recommendations"
    }
}

/** Reading TMDB's trending and images responses. Pure, so it can be tested with samples. */
internal object TmdbTrending {

    /**
     * Series and movies from `/3/trending/all/day`, in TMDB's order, that have a title and
     * landscape art; people and adult titles are left out.
     */
    fun candidates(json: JSONObject): List<Recommendation> =
        json.optJSONArray("results")?.objects().orEmpty().mapNotNull { result ->
            val isMovie = when (result.optString("media_type")) {
                "movie" -> true
                "tv" -> false
                else -> return@mapNotNull null
            }
            if (result.optBoolean("adult")) return@mapNotNull null
            val id = result.optLong("id").takeIf { it > 0 } ?: return@mapNotNull null
            val title = result.text(if (isMovie) "title" else "name") ?: return@mapNotNull null
            val backdrop = result.text("backdrop_path") ?: return@mapNotNull null
            Recommendation(
                tmdbId = id,
                isMovie = isMovie,
                title = title,
                overview = result.text("overview"),
                year = result.text(if (isMovie) "release_date" else "first_air_date")
                    ?.let(::yearOf),
                backdropUrl = IMAGE_BASE + BACKDROP_SIZE + backdrop,
                logoUrl = null,
            )
        }

    /**
     * The title art to draw from `/3/{tv|movie}/{id}/images`: in [language] if there is one,
     * else English, else one without text language; the best rated of those. PNG and SVG logos
     * are both listed by TMDB; only PNG is used, as SVG isn't decoded here.
     */
    fun logo(json: JSONObject, language: String): String? {
        val logos = json.optJSONArray("logos")?.objects().orEmpty()
            .filter { it.text("file_path")?.endsWith(".png", ignoreCase = true) == true }
        return listOf(language, "en", null).distinct().firstNotNullOfOrNull { wanted ->
            logos.filter { it.text("iso_639_1") == wanted }
                .maxByOrNull { it.optDouble("vote_average", 0.0) }
        }?.text("file_path")?.let { IMAGE_BASE + LOGO_SIZE + it }
    }

    private const val IMAGE_BASE = "https://image.tmdb.org/t/p/"

    /** Raised to the screen's size when drawn (upgradeArtworkUrl). */
    private const val BACKDROP_SIZE = "w1280"
    private const val LOGO_SIZE = "w500"
}

/** Recommendations to and from JSON, for the day's cache file. */
internal object RecommendationCodec {

    fun encode(picks: List<Recommendation>): JSONArray = JSONArray().apply {
        picks.forEach { pick ->
            put(
                JSONObject()
                    .put("id", pick.tmdbId)
                    .put("movie", pick.isMovie)
                    .put("title", pick.title)
                    .putOpt("overview", pick.overview)
                    .putOpt("year", pick.year)
                    .put("backdrop", pick.backdropUrl)
                    .putOpt("logo", pick.logoUrl),
            )
        }
    }

    fun decode(json: JSONArray): List<Recommendation> = json.objects().mapNotNull { item ->
        Recommendation(
            tmdbId = item.optLong("id").takeIf { it > 0 } ?: return@mapNotNull null,
            isMovie = item.optBoolean("movie"),
            title = item.text("title") ?: return@mapNotNull null,
            overview = item.text("overview"),
            year = item.optInt("year").takeIf { it > 0 },
            backdropUrl = item.text("backdrop") ?: return@mapNotNull null,
            logoUrl = item.text("logo"),
        )
    }
}
