package app.frostlauncher.data.showdetails

import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.content.edit
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject

/** The answer when a TMDB key is checked. */
enum class KeyCheck { Valid, Invalid, Unreachable }

/**
 * Show details from online sources, for rows the user is watching. Nothing is sent anywhere
 * unless the user turned lookups on; callers check that setting before asking.
 *
 * TVmaze needs no key and covers TV shows. TMDB, when the user enters their own key, adds
 * movies, age ratings and better matches; it is asked first.
 */
interface ShowDetailsRepository {

    /** The TMDB key the user entered, or null. Kept on the device only, never backed up. */
    val tmdbKey: StateFlow<String?>

    suspend fun setTmdbKey(key: String?)

    /** Asks TMDB whether [key] works. */
    suspend fun checkTmdbKey(key: String): KeyCheck

    /** What the sources know about [query]; null if nothing firm was found or they failed. */
    suspend fun lookUp(query: ShowQuery): ShowDetails?
}

/** A GET request's outcome: the HTTP status and body, or null status if it never arrived. */
data class HttpResponse(val status: Int?, val body: String?)

/** Fetches a URL; replaceable in tests. */
fun interface HttpGet {
    suspend fun get(url: String, headers: Map<String, String>): HttpResponse
}

/** Where the TMDB key is kept; replaceable in tests. */
interface KeyStore {
    fun read(): String?
    fun write(value: String?)
}

/** The key in its own preferences file, which backups don't include (data_extraction_rules). */
class SharedPreferencesKeyStore(context: Context) : KeyStore {
    private val preferences = context.getSharedPreferences(KEYS_FILE, Context.MODE_PRIVATE)

    override fun read(): String? = preferences.getString(KEY_TMDB, null)

    override fun write(value: String?) {
        preferences.edit { if (value == null) remove(KEY_TMDB) else putString(KEY_TMDB, value) }
    }

    private companion object {
        const val KEYS_FILE = "show_details_keys"
        const val KEY_TMDB = "tmdb"
    }
}

/** The repository for the app: the platform's HTTP client, the app's cache and key file. */
fun onlineShowDetailsRepository(context: Context): ShowDetailsRepository =
    OnlineShowDetailsRepository(
        http = UrlConnectionGet(userAgent = userAgent(context)),
        cacheDir = File(context.cacheDir, "show_details"),
        keyStore = SharedPreferencesKeyStore(context),
    )

class OnlineShowDetailsRepository(
    private val http: HttpGet,
    private val cacheDir: File,
    private val keyStore: KeyStore,
    private val clock: () -> Long = System::currentTimeMillis,
    private val locale: () -> Locale = Locale::getDefault,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ShowDetailsRepository {

    private val key = MutableStateFlow(keyStore.read())
    private val memory = ConcurrentHashMap<String, CacheEntry>()
    private val lookups = Mutex()

    override val tmdbKey: StateFlow<String?> = key.asStateFlow()

    override suspend fun setTmdbKey(key: String?) {
        val cleaned = key?.trim()?.takeIf { it.isNotEmpty() }
        this.key.value = cleaned
        withContext(ioDispatcher) { keyStore.write(cleaned) }
    }

    override suspend fun checkTmdbKey(key: String): KeyCheck {
        val response = tmdbGet("/3/configuration", emptyMap(), key.trim())
        return when (response.status) {
            HttpURLConnection.HTTP_OK -> KeyCheck.Valid

            HttpURLConnection.HTTP_UNAUTHORIZED,
            HttpURLConnection.HTTP_FORBIDDEN,
            -> KeyCheck.Invalid

            else -> KeyCheck.Unreachable
        }
    }

    // One lookup at a time: a handful of rows, politely, and never the same row twice at once.
    override suspend fun lookUp(query: ShowQuery): ShowDetails? = lookups.withLock {
        if (!query.canLookUp) return null
        val tmdb = key.value
        val cacheKey = digest("${query.cacheKey}|tmdb=${tmdb != null}")
        cached(cacheKey)?.let { return it.details }

        val outcome = Outcome()
        val fromTmdb = tmdb?.let { lookUpTmdb(query, it, outcome) }
        // TVmaze only when TMDB had nothing: it has less, and it's another request.
        val details = fromTmdb
            ?: if (query.isMovie != true) lookUpTvMaze(query, outcome) else null
        // A failed request says nothing about the show; try again next time.
        if (details != null || !outcome.failed) store(cacheKey, details)
        details
    }

    private suspend fun lookUpTmdb(query: ShowQuery, key: String, outcome: Outcome): ShowDetails? {
        val match = query.tmdbId?.let { id ->
            TmdbParsing.Match(id, isMovie = query.isMovie ?: false)
        } ?: query.imdbId?.let { imdb ->
            tmdbJson("/3/find/$imdb", mapOf("external_source" to "imdb_id"), key, outcome)
                ?.let(TmdbParsing::findResult)
        } ?: query.name?.let { name ->
            val kinds = when (query.isMovie) {
                true -> listOf(true)
                false -> listOf(false)
                null -> listOf(false, true)
            }
            kinds.firstNotNullOfOrNull { isMovie ->
                val path = if (isMovie) "/3/search/movie" else "/3/search/tv"
                tmdbJson(path, mapOf("query" to name, "include_adult" to "false"), key, outcome)
                    ?.let { TmdbParsing.searchResult(it, name, isMovie) }
            }
        } ?: return null

        val language = mapOf("language" to languageTag())
        if (match.isMovie) {
            return tmdbJson(
                "/3/movie/${match.id}",
                language + ("append_to_response" to "release_dates,credits"),
                key,
                outcome,
            )?.let { TmdbParsing.movie(it, country()) }
        }
        val show = tmdbJson(
            "/3/tv/${match.id}",
            language + ("append_to_response" to "content_ratings,aggregate_credits"),
            key,
            outcome,
        )?.let { TmdbParsing.show(it, country()) } ?: return null
        val episode = if (query.season != null && query.episode != null) {
            tmdbJson(
                "/3/tv/${match.id}/season/${query.season}/episode/${query.episode}",
                language,
                key,
                outcome,
            )?.let(TmdbParsing::episode)
        } else {
            null
        }
        return withEpisode(show, episode)
    }

    private suspend fun lookUpTvMaze(query: ShowQuery, outcome: Outcome): ShowDetails? {
        val showId = query.imdbId?.let { imdb ->
            json(TVMAZE + "/lookup/shows?imdb=" + encode(imdb), emptyMap(), outcome)
                ?.let(TvMazeParsing::showId)
        } ?: query.name?.let { name ->
            json(TVMAZE + "/singlesearch/shows?q=" + encode(name), emptyMap(), outcome)
                ?.takeIf { TvMazeParsing.isNamed(it, name) }
                ?.let(TvMazeParsing::showId)
        } ?: return null
        val show = json("$TVMAZE/shows/$showId?embed=cast", emptyMap(), outcome)
            ?.let(TvMazeParsing::show) ?: return null
        val episode = if (query.season != null && query.episode != null) {
            json(
                "$TVMAZE/shows/$showId/episodebynumber?season=${query.season}" +
                    "&number=${query.episode}",
                emptyMap(),
                outcome,
            )?.let(TvMazeParsing::episode)
        } else {
            null
        }
        return withEpisode(show, episode)
    }

    private suspend fun tmdbJson(
        path: String,
        params: Map<String, String>,
        key: String,
        outcome: Outcome,
    ): JSONObject? = parse(tmdbGet(path, params, key), outcome)

    private suspend fun tmdbGet(
        path: String,
        params: Map<String, String>,
        key: String,
    ): HttpResponse = http.tmdbGet(path, params, key)

    private suspend fun json(url: String, headers: Map<String, String>, outcome: Outcome) =
        parse(http.get(url, headers + ("Accept" to "application/json")), outcome)

    /** The body of a successful response; a missing result (404) is an answer, not a failure. */
    private fun parse(response: HttpResponse, outcome: Outcome): JSONObject? {
        if (response.status != HttpURLConnection.HTTP_OK) {
            if (response.status != HttpURLConnection.HTTP_NOT_FOUND) outcome.failed = true
            return null
        }
        return try {
            JSONObject(response.body.orEmpty())
        } catch (e: JSONException) {
            outcome.failed = true
            null
        }
    }

    private suspend fun cached(key: String): CacheEntry? {
        val now = clock()
        memory[key]?.takeIf { it.isFresh(now) }?.let { return it }
        return withContext(ioDispatcher) {
            val file = File(cacheDir, "$key.json")
            if (!file.exists()) return@withContext null
            try {
                val json = JSONObject(file.readText())
                CacheEntry(
                    savedAt = json.getLong(SAVED_AT),
                    details = json.optJSONObject(DETAILS)?.let(ShowDetailsCodec::decode),
                ).takeIf { it.isFresh(now) }?.also { memory[key] = it }
            } catch (e: IOException) {
                null
            } catch (e: JSONException) {
                null
            }
        }
    }

    private suspend fun store(key: String, details: ShowDetails?) {
        val entry = CacheEntry(clock(), details)
        memory[key] = entry
        withContext(ioDispatcher) {
            try {
                cacheDir.mkdirs()
                val json = JSONObject().put(SAVED_AT, entry.savedAt)
                details?.let { json.put(DETAILS, ShowDetailsCodec.encode(it)) }
                File(cacheDir, "$key.json").writeText(json.toString())
            } catch (e: IOException) {
                Log.w(TAG, "Show details not cached", e)
            }
        }
    }

    private fun languageTag(): String = locale().toLanguageTag().ifEmpty { "en-US" }

    private fun country(): String = locale().country.ifEmpty { "US" }

    /** Whether any request failed, so the result shouldn't be remembered. */
    private class Outcome(var failed: Boolean = false)

    private data class CacheEntry(val savedAt: Long, val details: ShowDetails?) {
        /** Found details are kept a week; "nothing found" a day, in case a source adds it. */
        fun isFresh(now: Long): Boolean {
            val age = now - savedAt
            val lifetime = if (details != null) FOUND_LIFETIME_MILLIS else MISSING_LIFETIME_MILLIS
            return age in 0 until lifetime
        }
    }

    private companion object {
        const val TAG = "ShowDetails"
        const val TVMAZE = "https://api.tvmaze.com"
        const val SAVED_AT = "savedAt"
        const val DETAILS = "details"
        const val FOUND_LIFETIME_MILLIS = 7L * 24 * 60 * 60 * 1000
        const val MISSING_LIFETIME_MILLIS = 24L * 60 * 60 * 1000

        fun encode(value: String): String = URLEncoder.encode(value, Charsets.UTF_8.name())

        fun digest(text: String): String = MessageDigest.getInstance("SHA-256")
            .digest(text.toByteArray())
            .joinToString("") { "%02x".format(it) }
            .take(32)
    }
}

/**
 * A TMDB API request. A 32-character API key goes in the query; anything longer is a read
 * access token, sent as a bearer token.
 */
internal suspend fun HttpGet.tmdbGet(
    path: String,
    params: Map<String, String>,
    key: String,
): HttpResponse {
    val isApiKey = TMDB_API_KEY.matches(key)
    val query = (if (isApiKey) params + ("api_key" to key) else params)
        .entries.joinToString("&") { (name, value) ->
            "$name=${URLEncoder.encode(value, Charsets.UTF_8.name())}"
        }
    val url = TMDB_API + path + if (query.isEmpty()) "" else "?$query"
    val headers = if (isApiKey) emptyMap() else mapOf("Authorization" to "Bearer $key")
    return get(url, headers + ("Accept" to "application/json"))
}

private const val TMDB_API = "https://api.themoviedb.org"
private val TMDB_API_KEY = Regex("""^[0-9a-fA-F]{32}$""")

/**
 * A show's details with its episode's: the episode's own summary first, the show's as the
 * longer description for More Info, and everything else from the show.
 */
internal fun withEpisode(show: ShowDetails, episode: ShowDetails?): ShowDetails {
    if (episode?.summary == null) return show.orElse(episode)
    return episode.copy(longSummary = show.summary).orElse(show)
}

/** Says which app is asking, without anything about the user. */
internal fun userAgent(context: Context): String {
    val version = try {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
    } catch (e: PackageManager.NameNotFoundException) {
        ""
    }
    return "FrostLauncher/$version (Android TV home screen)"
}

/** [HttpGet] with the platform's HTTP client, so no extra library is needed. */
class UrlConnectionGet(
    private val userAgent: String,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : HttpGet {
    override suspend fun get(url: String, headers: Map<String, String>): HttpResponse =
        withContext(ioDispatcher) {
            val connection = try {
                URL(url).openConnection() as HttpURLConnection
            } catch (e: IOException) {
                return@withContext HttpResponse(null, null)
            }
            try {
                connection.connectTimeout = TIMEOUT_MILLIS
                connection.readTimeout = TIMEOUT_MILLIS
                connection.instanceFollowRedirects = true
                connection.setRequestProperty("User-Agent", userAgent)
                headers.forEach { (name, value) -> connection.setRequestProperty(name, value) }
                val status = connection.responseCode
                val stream =
                    if (status in 200..299) connection.inputStream else connection.errorStream
                val body = stream?.bufferedReader()?.use { it.readText() }
                HttpResponse(status, body)
            } catch (e: IOException) {
                HttpResponse(null, null)
            } finally {
                connection.disconnect()
            }
        }

    private companion object {
        const val TIMEOUT_MILLIS = 8_000
    }
}
