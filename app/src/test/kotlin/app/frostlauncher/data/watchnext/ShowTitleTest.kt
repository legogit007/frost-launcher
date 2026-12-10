package app.frostlauncher.data.watchnext

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ShowTitleTest {

    @Test
    fun numberingOnlyTitlesAreHidden() {
        listOf(
            "Season 1, Episode 1",
            "Season 2026, Episode 37",
            "season 3 episode 10",
            "Series 2 Ep 3",
            "S1:E4",
            "S01E04",
            "S1 · E4",
            "Episode 37",
            "Ep. 5",
        ).forEach { assertThat(displayTitle(it)).isNull() }
    }

    @Test
    fun showAndMovieNamesAreKept() {
        listOf(
            "The Quiet Orchard",
            "Example Show",
            "Episode",
            "Season of the Witch",
            "Episodes",
            "Se7en",
            "S1m0ne",
            "Episode I – The Phantom Menace",
            "Example Show: Season 1, Episode 1",
        ).forEach { assertThat(displayTitle(it)).isEqualTo(it) }
    }
}
