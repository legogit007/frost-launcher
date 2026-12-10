package app.frostlauncher.data.showdetails

import com.google.common.truth.Truth.assertThat
import java.io.File
import java.nio.file.Files
import java.util.Locale
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test

class OnlineShowDetailsRepositoryTest {

    private val cacheDir: File = Files.createTempDirectory("showDetails").toFile()
    private val http = FakeHttp()
    private val keys = MemoryKeyStore()
    private var now = 1_000_000L

    @After
    fun deleteCache() {
        cacheDir.deleteRecursively()
    }

    private fun TestScope.repository() = OnlineShowDetailsRepository(
        http = http,
        cacheDir = cacheDir,
        keyStore = keys,
        clock = { now },
        locale = { Locale.forLanguageTag("en-GB") },
        ioDispatcher = StandardTestDispatcher(testScheduler),
    )

    private val orchard = ShowQuery(
        imdbId = "tt9000001",
        name = "The Quiet Orchard",
        isMovie = false,
        season = 1,
        episode = 1,
    )

    @Test
    fun withTmdbKey_findsByImdbId_andReadsShowAndEpisode() = runTest {
        keys.value = API_KEY
        http.respond("/3/find/tt9000001", """{"tv_results":[{"id":90001}]}""")
        http.respond(
            "/3/tv/90001?",
            """{"overview":"The show.","genres":[{"name":"Drama"}],"first_air_date":"2020-10-25",
               "content_ratings":{"results":[{"iso_3166_1":"GB","rating":"15"}]},
               "aggregate_credits":{"cast":[{"name":"Blair Morgan","order":0}]}}""",
        )
        http.respond(
            "/3/tv/90001/season/1/episode/1",
            """{"overview":"Episode one.","runtime":58}""",
        )

        val details = repository().lookUp(orchard)

        assertThat(details).isEqualTo(
            ShowDetails(
                summary = "Episode one.",
                longSummary = "The show.",
                genres = listOf("Drama"),
                year = 2020,
                rating = "15",
                runtimeMinutes = 58,
                cast = listOf("Blair Morgan"),
                sources = setOf(DetailsSource.Tmdb),
            ),
        )
        // The language and country go along; TVmaze isn't asked when TMDB answered.
        assertThat(http.requested.single { "/3/tv/90001?" in it }).contains("language=en-GB")
        assertThat(http.requested.none { "tvmaze" in it }).isTrue()
        assertThat(http.requested.first()).contains("api_key=$API_KEY")
    }

    @Test
    fun withoutKey_asksTvMazeOnly_andNeverSendsAKey() = runTest {
        http.respond("/lookup/shows?imdb=tt9000001", """{"id":7}""")
        http.respond(
            "/shows/7?embed=cast",
            """{"id":7,"name":"The Quiet Orchard",""" +
                """"summary":"<p>The show.</p>","genres":["Drama"]}""",
        )
        http.respond("/shows/7/episodebynumber", """{"summary":"<p>Episode one.</p>"}""")

        val details = repository().lookUp(orchard)

        assertThat(details?.summary).isEqualTo("Episode one.")
        assertThat(details?.sources).containsExactly(DetailsSource.TvMaze)
        assertThat(http.requested.all { it.startsWith("https://api.tvmaze.com/") }).isTrue()
        assertThat(http.headers.none { "Authorization" in it }).isTrue()
    }

    @Test
    fun answers_areCached_onTheDevice_forAWeek() = runTest {
        http.respond("/lookup/shows", """{"id":7}""")
        http.respond("/shows/7?embed=cast", """{"id":7,"summary":"<p>Show.</p>"}""")
        http.respond("/shows/7/episodebynumber", """{"summary":"<p>Ep.</p>"}""")
        val first = repository().lookUp(orchard)
        val requests = http.requested.size

        // A new repository (as after a restart) reads the file, without asking again.
        assertThat(repository().lookUp(orchard)).isEqualTo(first)
        assertThat(http.requested).hasSize(requests)

        now += 8L * 24 * 60 * 60 * 1000
        repository().lookUp(orchard)
        assertThat(http.requested.size).isGreaterThan(requests)
    }

    @Test
    fun failures_areNotRemembered() = runTest {
        http.fail = true
        val repository = repository()
        assertThat(repository.lookUp(orchard)).isNull()
        val requests = http.requested.size

        http.fail = false
        http.respond("/lookup/shows", """{"id":7}""")
        http.respond("/shows/7?embed=cast", """{"id":7,"summary":"<p>Show.</p>"}""")
        assertThat(repository.lookUp(orchard)?.summary).isEqualTo("Show.")
        assertThat(http.requested.size).isGreaterThan(requests)
    }

    @Test
    fun nothingFound_isRememberedForADay() = runTest {
        // Unknown everywhere: TVmaze answers 404.
        val repository = repository()
        assertThat(repository.lookUp(orchard)).isNull()
        val requests = http.requested.size
        assertThat(repository.lookUp(orchard)).isNull()
        assertThat(http.requested).hasSize(requests)

        now += 25L * 60 * 60 * 1000
        repository.lookUp(orchard)
        assertThat(http.requested.size).isGreaterThan(requests)
    }

    @Test
    fun aRowWithNothingFirm_sendsNothing() = runTest {
        assertThat(repository().lookUp(ShowQuery(season = 1, episode = 1))).isNull()
        assertThat(http.requested).isEmpty()
    }

    @Test
    fun keyCheck_mapsTmdbsAnswer_andSendsATokenAsBearer() = runTest {
        val repository = repository()
        http.respond("/3/configuration", "{}")
        assertThat(repository.checkTmdbKey(API_KEY)).isEqualTo(KeyCheck.Valid)

        http.status = 401
        assertThat(repository.checkTmdbKey(API_KEY)).isEqualTo(KeyCheck.Invalid)

        http.fail = true
        assertThat(repository.checkTmdbKey(API_KEY)).isEqualTo(KeyCheck.Unreachable)

        http.fail = false
        http.status = null
        repository.checkTmdbKey("eyJhbGciOiJIUzI1NiJ9.token")
        assertThat(http.headers.last())
            .containsEntry("Authorization", "Bearer eyJhbGciOiJIUzI1NiJ9.token")
        assertThat(http.requested.last()).doesNotContain("api_key")
    }

    @Test
    fun key_isStoredTrimmed_andRemoved() = runTest {
        val repository = repository()
        repository.setTmdbKey("  $API_KEY \n")
        assertThat(keys.value).isEqualTo(API_KEY)
        assertThat(repository.tmdbKey.value).isEqualTo(API_KEY)
        repository.setTmdbKey(null)
        assertThat(keys.value).isNull()
    }

    private class FakeHttp : HttpGet {
        val requested = mutableListOf<String>()
        val headers = mutableListOf<Map<String, String>>()
        private val responses = mutableListOf<Pair<String, String>>()
        var fail = false

        /** Overrides every response's status, if set. */
        var status: Int? = null

        fun respond(urlPart: String, body: String) {
            responses += urlPart to body
        }

        override suspend fun get(url: String, headers: Map<String, String>): HttpResponse {
            requested += url
            this.headers += headers
            if (fail) return HttpResponse(null, null)
            val body = responses.lastOrNull { (part, _) -> part in url }?.second
            status?.let { return HttpResponse(it, null) }
            return if (body != null) HttpResponse(200, body) else HttpResponse(404, "{}")
        }
    }

    private class MemoryKeyStore : KeyStore {
        var value: String? = null
        override fun read(): String? = value
        override fun write(value: String?) {
            this.value = value
        }
    }

    private companion object {
        const val API_KEY = "0123456789abcdef0123456789abcdef" // gitleaks:allow
    }
}
