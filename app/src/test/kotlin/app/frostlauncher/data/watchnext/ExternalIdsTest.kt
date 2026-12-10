package app.frostlauncher.data.watchnext

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ExternalIdsTest {

    @Test
    fun findsImdbIdAndName_amongResumeExtras() {
        // The shape one player app uses: show id, "id:season:episode", type and name.
        val ids = externalIdsIn(
            listOf(
                "poster" to "https://image.example/p.jpg",
                "contentId" to "tt9000001",
                "contentType" to "series",
                "name" to "The Quiet Orchard",
                "videoId" to "tt9000001:1:1",
            ),
        )
        assertThat(ids).isEqualTo(ExternalIds(imdbId = "tt9000001", name = "The Quiet Orchard"))
    }

    @Test
    fun imdbId_leadingACompoundValue_isFound() {
        assertThat(externalIdsIn(listOf("videoId" to "tt1234567:2:5")).imdbId)
            .isEqualTo("tt1234567")
    }

    @Test
    fun imdbId_underAnImdbKey_winsOverOneFoundElsewhere() {
        val ids = externalIdsIn(listOf("id" to "tt1111111", "imdb_id" to "tt2222222"))
        assertThat(ids.imdbId).isEqualTo("tt2222222")
    }

    @Test
    fun notImdbIds_areIgnored() {
        val ids = externalIdsIn(
            listOf("a" to "tt12", "b" to "att1234567", "c" to "tt12345678901", "d" to "ttabc"),
        )
        assertThat(ids.imdbId).isNull()
    }

    @Test
    fun tmdbId_needsAKeyNamingTmdb_andTakesItsKind() {
        assertThat(externalIdsIn(listOf("tmdbMovieId" to "90004")))
            .isEqualTo(ExternalIds(tmdbId = 90004, tmdbIsMovie = true))
        assertThat(externalIdsIn(listOf("tmdb_id" to "90003", "type" to "tv")))
            .isEqualTo(ExternalIds(tmdbId = 90003, tmdbIsMovie = false))
        assertThat(externalIdsIn(listOf("id" to "90003")).tmdbId).isNull()
    }

    @Test
    fun numberingOnlyName_isNotAName() {
        assertThat(externalIdsIn(listOf("title" to "Season 1, Episode 1")).name).isNull()
    }

    @Test
    fun noExtras_isEmpty() {
        assertThat(externalIdsIn(emptyList()).isEmpty).isTrue()
    }
}
