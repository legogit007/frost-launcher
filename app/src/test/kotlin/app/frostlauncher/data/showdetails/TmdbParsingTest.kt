package app.frostlauncher.data.showdetails

import com.google.common.truth.Truth.assertThat
import org.json.JSONObject
import org.junit.Test

class TmdbParsingTest {

    @Test
    fun find_prefersAShow_thenAMovie_thenAnEpisodesShow() {
        assertThat(TmdbParsing.findResult(JSONObject("""{"tv_results":[{"id":90002}]}""")))
            .isEqualTo(TmdbParsing.Match(90002, isMovie = false))
        assertThat(
            TmdbParsing.findResult(
                JSONObject("""{"tv_results":[],"movie_results":[{"id":90004}]}"""),
            ),
        ).isEqualTo(TmdbParsing.Match(90004, isMovie = true))
        assertThat(
            TmdbParsing.findResult(
                JSONObject("""{"tv_episode_results":[{"id":9,"show_id":90003}]}"""),
            ),
        ).isEqualTo(TmdbParsing.Match(90003, isMovie = false))
        assertThat(TmdbParsing.findResult(JSONObject("""{"tv_results":[]}"""))).isNull()
    }

    @Test
    fun search_takesOnlyAnExactName_mostPopularFirst() {
        val results = JSONObject(
            """{"results":[
                {"id":1,"name":"The Quiet Orchard Project","popularity":90},
                {"id":2,"name":"The Quiet Orchard","popularity":10},
                {"id":3,"name":"Quiet Orchard","original_name":"Quiet Orchard","popularity":50}
            ]}""",
        )
        // "The" is ignored, so both 2 and 3 match; the more popular wins.
        assertThat(TmdbParsing.searchResult(results, "The Quiet Orchard", isMovie = false))
            .isEqualTo(TmdbParsing.Match(3, isMovie = false))
        assertThat(TmdbParsing.searchResult(results, "Something Else", isMovie = false)).isNull()
    }

    @Test
    fun show_readsDetails_withTheCountrysRating() {
        val json = JSONObject(
            """{
              "overview":"A family keeps a secret.",
              "genres":[{"id":18,"name":"Drama"},{"id":9648,"name":"Mystery"}],
              "first_air_date":"2020-10-25",
              "episode_run_time":[0,58],
              "content_ratings":{"results":[
                {"iso_3166_1":"US","rating":"TV-MA"},
                {"iso_3166_1":"GB","rating":"15"}
              ]},
              "aggregate_credits":{"cast":[
                {"name":"Avery Stone","order":1},
                {"name":"Blair Morgan","order":0},
                {"name":"Casey Reed","order":3},
                {"name":"Drew Hale","order":2}
              ]}
            }""",
        )
        assertThat(TmdbParsing.show(json, country = "GB")).isEqualTo(
            ShowDetails(
                summary = "A family keeps a secret.",
                genres = listOf("Drama", "Mystery"),
                year = 2020,
                rating = "15",
                runtimeMinutes = 58,
                cast = listOf("Blair Morgan", "Avery Stone", "Drew Hale"),
                sources = setOf(DetailsSource.Tmdb),
            ),
        )
        // No rating for the country: the US one.
        assertThat(TmdbParsing.show(json, country = "FR").rating).isEqualTo("TV-MA")
    }

    @Test
    fun movie_takesTheFirstCertificationForTheCountry() {
        val json = JSONObject(
            """{
              "overview":"A night-shift worker...",
              "genres":[{"name":"Drama"}],
              "release_date":"1999-10-15",
              "runtime":139,
              "release_dates":{"results":[
                {"iso_3166_1":"GB","release_dates":[{"certification":""},{"certification":"18"}]}
              ]},
              "credits":{"cast":[{"name":"Emery Lane","order":0}]}
            }""",
        )
        val movie = TmdbParsing.movie(json, country = "GB")
        assertThat(movie.rating).isEqualTo("18")
        assertThat(movie.year).isEqualTo(1999)
        assertThat(movie.runtimeMinutes).isEqualTo(139)
        assertThat(movie.cast).containsExactly("Emery Lane")
    }

    @Test
    fun nullsAndBlanks_areMissing() {
        val json = JSONObject("""{"overview":"","first_air_date":null,"genres":[]}""")
        assertThat(TmdbParsing.show(json, "GB"))
            .isEqualTo(ShowDetails(sources = setOf(DetailsSource.Tmdb)))
    }

    @Test
    fun withEpisode_putsTheEpisodeFirst_andTheShowUnderMoreInfo() {
        val show = ShowDetails(summary = "The show.", genres = listOf("Drama"))
        val episode = ShowDetails(summary = "This episode.", runtimeMinutes = 50)
        assertThat(withEpisode(show, episode)).isEqualTo(
            ShowDetails(
                summary = "This episode.",
                longSummary = "The show.",
                genres = listOf("Drama"),
                runtimeMinutes = 50,
            ),
        )
        assertThat(withEpisode(show, null)).isEqualTo(show)
    }
}
