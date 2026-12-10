package app.frostlauncher.data.recommendations

import app.frostlauncher.data.showdetails.HttpGet
import app.frostlauncher.data.showdetails.HttpResponse
import com.google.common.truth.Truth.assertThat
import java.io.File
import java.nio.file.Files
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Test

class TmdbRecommendationsRepositoryTest {

    private val cacheDir: File = Files.createTempDirectory("recommendations").toFile()
    private val http = FakeHttp()
    private val key = MutableStateFlow<String?>(API_KEY)
    private var now = 1_000_000L

    @After
    fun deleteCache() {
        cacheDir.deleteRecursively()
    }

    private fun TestScope.repository() = TmdbRecommendationsRepository(
        http = http,
        tmdbKey = key,
        cacheDir = cacheDir,
        clock = { now },
        locale = { Locale.forLanguageTag("fr-FR") },
        ioDispatcher = StandardTestDispatcher(testScheduler),
    )

    @Test
    fun candidates_keepSeriesAndMoviesWithLandscapeArt_inTmdbsOrder() {
        val picks = TmdbTrending.candidates(JSONObject(TRENDING))

        assertThat(picks.map { it.title })
            .containsExactly("The Lantern Coast", "Paper Harbour", "Saltwind", "Glass Meadow")
            .inOrder()
        val series = picks.first()
        assertThat(series.isMovie).isFalse()
        assertThat(series.tmdbId).isEqualTo(101)
        assertThat(series.year).isEqualTo(2025)
        assertThat(series.overview).isEqualTo("Keepers of a lighthouse.")
        assertThat(series.backdropUrl).isEqualTo("https://image.tmdb.org/t/p/w1280/coast.jpg")
        val movie = picks[1]
        assertThat(movie.isMovie).isTrue()
        assertThat(movie.year).isEqualTo(2026)
    }

    @Test
    fun logo_prefersTheUsersLanguage_thenEnglish_thenNoText_pngOnly() {
        fun logos(vararg entries: Triple<String?, String, Double>) = JSONObject().put(
            "logos",
            JSONArray(
                entries.map { (language, path, votes) ->
                    JSONObject()
                        .put("iso_639_1", language ?: JSONObject.NULL)
                        .put("file_path", path)
                        .put("vote_average", votes)
                },
            ),
        )
        val base = "https://image.tmdb.org/t/p/w500"

        val all = logos(
            Triple("en", "/en.png", 5.0),
            Triple("fr", "/fr-low.png", 1.0),
            Triple("fr", "/fr-high.png", 4.0),
            Triple("fr", "/fr-best.svg", 9.0),
        )
        assertThat(TmdbTrending.logo(all, "fr")).isEqualTo("$base/fr-high.png")

        val english = logos(Triple(null, "/none.png", 9.0), Triple("en", "/en.png", 1.0))
        assertThat(TmdbTrending.logo(english, "fr")).isEqualTo("$base/en.png")

        val noText = logos(Triple(null, "/none.png", 1.0), Triple("de", "/de.png", 9.0))
        assertThat(TmdbTrending.logo(noText, "fr")).isEqualTo("$base/none.png")

        assertThat(TmdbTrending.logo(logos(Triple("de", "/de.png", 9.0)), "fr")).isNull()
        assertThat(TmdbTrending.logo(JSONObject(), "fr")).isNull()
    }

    @Test
    fun codec_roundTrips() {
        val picks = TmdbTrending.candidates(JSONObject(TRENDING))
            .mapIndexed { index, pick -> if (index == 0) pick.copy(logoUrl = "logo") else pick }

        assertThat(RecommendationCodec.decode(RecommendationCodec.encode(picks))).isEqualTo(picks)
    }

    @Test
    fun picks_askOncePerDay_withTheKeyAndLanguageOnly() = runTest {
        http.respond("/3/trending/all/day", TRENDING)
        http.respond("/3/tv/101/images", """{"logos":[{"iso_639_1":"fr","file_path":"/l.png"}]}""")
        http.respond("/3/movie/102/images", """{"logos":[]}""")
        val repository = repository()
        assertThat(repository.remembered(DAY)).isNull()

        val picks = repository.picks(DAY, count = 2)

        assertThat(picks.map { it.title }).containsExactly("The Lantern Coast", "Paper Harbour")
        assertThat(picks[0].logoUrl).isEqualTo("https://image.tmdb.org/t/p/w500/l.png")
        assertThat(picks[1].logoUrl).isNull()
        assertThat(http.requested).containsExactly(
            "https://api.themoviedb.org/3/trending/all/day?language=fr-FR&api_key=$API_KEY",
            "https://api.themoviedb.org/3/tv/101/images" +
                "?include_image_language=fr%2Cen%2Cnull&api_key=$API_KEY",
            "https://api.themoviedb.org/3/movie/102/images" +
                "?include_image_language=fr%2Cen%2Cnull&api_key=$API_KEY",
        ).inOrder()

        // The rest of the day: from memory, and from the file after a restart.
        assertThat(repository.remembered(DAY)).isEqualTo(picks)
        assertThat(repository.picks(DAY, count = 2)).isEqualTo(picks)
        assertThat(repository().picks(DAY, count = 2)).isEqualTo(picks)
        assertThat(http.requested).hasSize(3)

        // A new day asks again and replaces the old file.
        repository.picks(DAY + 1, count = 2)
        assertThat(http.requested).hasSize(6)
        assertThat(cacheDir.listFiles()!!.map { it.name }.single()).contains("day-${DAY + 1}-")
    }

    @Test
    fun picks_keepNothingForTheDay_whenAnImageRequestFailed() = runTest {
        http.respond("/3/trending/all/day", TRENDING)
        // No images answer: each is a 404.
        val repository = repository()

        val picks = repository.picks(DAY, count = 1)

        assertThat(picks.single().title).isEqualTo("The Lantern Coast")
        assertThat(repository.remembered(DAY)).isNull()
        repository.picks(DAY, count = 1)
        assertThat(http.requested).hasSize(4)
        assertThat(cacheDir.listFiles().orEmpty()).isEmpty()
    }

    @Test
    fun picks_waitHalfAnHour_afterTmdbCouldntBeReached() = runTest {
        http.fail = true
        val repository = repository()

        assertThat(repository.picks(DAY, count = 4)).isEmpty()
        now += RETRY_AFTER_FAILURE_MILLIS - 1
        assertThat(repository.picks(DAY, count = 4)).isEmpty()
        assertThat(http.requested).hasSize(1)

        http.fail = false
        http.respond("/3/trending/all/day", TRENDING)
        now += 1
        assertThat(repository.picks(DAY, count = 1)).hasSize(1)
    }

    @Test
    fun picks_withoutAKey_askNothing() = runTest {
        key.value = null
        val repository = repository()

        assertThat(repository.picks(DAY, count = 4)).isEmpty()
        assertThat(repository.remembered(DAY)).isNull()
        assertThat(http.requested).isEmpty()
    }

    @Test
    fun picks_withAnotherKey_askAgain() = runTest {
        http.respond("/3/trending/all/day", TRENDING)
        http.respond("/images", """{"logos":[]}""")
        val repository = repository()
        repository.picks(DAY, count = 1)

        key.value = "b".repeat(32)

        assertThat(repository.remembered(DAY)).isNull()
        repository.picks(DAY, count = 1)
        assertThat(http.requested).hasSize(4)
    }

    private class FakeHttp : HttpGet {
        val requested = mutableListOf<String>()
        private val responses = mutableListOf<Pair<String, String>>()
        var fail = false

        fun respond(urlPart: String, body: String) {
            responses += urlPart to body
        }

        override suspend fun get(url: String, headers: Map<String, String>): HttpResponse {
            requested += url
            if (fail) return HttpResponse(null, null)
            val body = responses.lastOrNull { (part, _) -> part in url }?.second
            return if (body != null) HttpResponse(200, body) else HttpResponse(404, "{}")
        }
    }

    private companion object {
        const val DAY = 20_000L
        val API_KEY = "a".repeat(32)

        /** Made-up titles: a series, a movie, a person, an adult title, one without art, more. */
        val TRENDING = """
            {"results":[
              {"media_type":"tv","id":101,"name":"The Lantern Coast","overview":"Keepers of a lighthouse.",
               "first_air_date":"2025-04-01","backdrop_path":"/coast.jpg"},
              {"media_type":"movie","id":102,"title":"Paper Harbour","release_date":"2026-01-09",
               "backdrop_path":"/harbour.jpg"},
              {"media_type":"person","id":103,"name":"Someone","backdrop_path":"/p.jpg"},
              {"media_type":"movie","id":104,"title":"Adult","adult":true,"backdrop_path":"/a.jpg"},
              {"media_type":"tv","id":105,"name":"No Art"},
              {"media_type":"tv","id":106,"name":"Saltwind","backdrop_path":"/salt.jpg"},
              {"media_type":"movie","id":107,"title":"Glass Meadow","backdrop_path":"/meadow.jpg"}
            ]}
        """.trimIndent()
    }
}
