package app.frostlauncher.data.showdetails

import app.frostlauncher.testing.watchNextItem
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class PublishedDetailsTest {

    @Test
    fun ratingBadge_dropsTheSystemPrefix() {
        assertThat(ratingBadge("com.android.tv/AU_TV/AU_TV_MA")).isEqualTo("MA")
        assertThat(ratingBadge("com.android.tv/NZ_TV/NZ_TV_PGR")).isEqualTo("PGR")
        assertThat(ratingBadge("com.android.tv/US_TV/US_TV_14/US_TV_V")).isEqualTo("TV-14")
        assertThat(ratingBadge("com.android.tv/US_TV/US_TV_MA,com.android.tv/US_MV/US_MV_R"))
            .isEqualTo("TV-MA")
        assertThat(ratingBadge("com.android.tv/AU_TV/AU_TV_MA_15_PLUS")).isEqualTo("MA-15+")
    }

    @Test
    fun ratingBadge_malformed_isNull() {
        assertThat(ratingBadge("")).isNull()
        assertThat(ratingBadge("com.android.tv/AU_TV")).isNull()
    }

    @Test
    fun yearOf_readsEveryPublishedFormat() {
        assertThat(yearOf("2025")).isEqualTo(2025)
        assertThat(yearOf("2025-11-28")).isEqualTo(2025)
        assertThat(yearOf("2025-11-28T10:00:00Z")).isEqualTo(2025)
        assertThat(yearOf("soon")).isNull()
        assertThat(yearOf("0001")).isNull()
    }

    @Test
    fun qualityOf_needsAPublishedSize() {
        assertThat(qualityOf(3840, 2160)).isEqualTo("4K")
        assertThat(qualityOf(1920, 1080)).isEqualTo("HD")
        assertThat(qualityOf(1280, 720)).isEqualTo("HD")
        assertThat(qualityOf(720, 576)).isNull()
        assertThat(qualityOf(null, null)).isNull()
    }

    @Test
    fun canonicalGenres_becomeWords() {
        assertThat(decodeCanonicalGenres("DRAMA,FAMILY_KIDS,TECH_SCIENCE"))
            .containsExactly("Drama", "Family & Kids", "Tech & Science").inOrder()
    }

    @Test
    fun publishedDetails_takesTheAppsOwnWords() {
        val details = watchNextItem(
            shortDescription = "Short.",
            longDescription = "Long version.",
            releaseDate = "2024-03-01",
            contentRating = "com.android.tv/NZ_TV/NZ_TV_M",
            canonicalGenres = "COMEDY",
            durationMillis = 45 * 60_000L,
            videoWidth = 3840,
            videoHeight = 2160,
        ).publishedDetails()
        assertThat(details).isEqualTo(
            ShowDetails(
                summary = "Short.",
                longSummary = "Long version.",
                genres = listOf("Comedy"),
                year = 2024,
                rating = "M",
                runtimeMinutes = 45,
                quality = "4K",
                sources = setOf(DetailsSource.App),
            ),
        )
    }

    @Test
    fun implausibleRunningTime_isLeftOut() {
        // One app reports seconds in the milliseconds column: 2317 "ms" is a 38-minute episode.
        assertThat(watchNextItem(durationMillis = 2317).publishedDetails().runtimeMinutes).isNull()
    }

    @Test
    fun orElse_keepsWhatIsThere_andFillsGaps() {
        val app = ShowDetails(summary = "From the app.", sources = setOf(DetailsSource.App))
        val online = ShowDetails(
            summary = "From TMDB.",
            genres = listOf("Drama"),
            rating = "M",
            cast = listOf("A", "B"),
            sources = setOf(DetailsSource.Tmdb),
        )
        assertThat(app.orElse(online)).isEqualTo(
            ShowDetails(
                summary = "From the app.",
                genres = listOf("Drama"),
                rating = "M",
                cast = listOf("A", "B"),
                sources = setOf(DetailsSource.App, DetailsSource.Tmdb),
            ),
        )
    }
}
