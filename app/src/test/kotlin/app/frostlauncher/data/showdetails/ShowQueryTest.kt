package app.frostlauncher.data.showdetails

import android.media.tv.TvContract.WatchNextPrograms
import app.frostlauncher.data.watchnext.ExternalIds
import app.frostlauncher.testing.watchNextItem
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ShowQueryTest {

    @Test
    fun rowWithOnlyNumbering_isNeverLookedUp() {
        // One app publishes "Season 1, Episode 1" as the title and no show name or id at all.
        val query = watchNextItem(
            title = "Season 1, Episode 1",
            episodeTitle = "A Long Way Round",
            season = "1",
            episode = "1",
            programType = WatchNextPrograms.TYPE_TV_EPISODE,
        ).showQuery()
        assertThat(query.canLookUp).isFalse()
    }

    @Test
    fun episodeWithAnImdbId_isLookedUpByIt() {
        val query = watchNextItem(
            title = "The Quiet Orchard",
            season = "1",
            episode = "1",
            programType = WatchNextPrograms.TYPE_TV_EPISODE,
            externalIds = ExternalIds(imdbId = "tt9000001", name = "The Quiet Orchard"),
        ).showQuery()
        assertThat(query).isEqualTo(
            ShowQuery(
                imdbId = "tt9000001",
                name = "The Quiet Orchard",
                isMovie = false,
                season = 1,
                episode = 1,
            ),
        )
    }

    @Test
    fun movie_hasNoEpisode() {
        val query = watchNextItem(
            title = "Example Film",
            season = "1",
            episode = "1",
            programType = WatchNextPrograms.TYPE_MOVIE,
        ).showQuery()
        assertThat(query.isMovie).isTrue()
        assertThat(query.season).isNull()
        assertThat(query.episode).isNull()
    }

    @Test
    fun namesMatchLoosely() {
        assertThat(sameName("The Office (US)", "the office us")).isTrue()
        assertThat(sameName("Law & Order", "Law and Order")).isTrue()
        assertThat(sameName("Tulsa King", "Tulsa")).isFalse()
    }
}
