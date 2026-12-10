package app.frostlauncher.feature.home

import app.frostlauncher.data.showdetails.ShowDetails
import app.frostlauncher.testing.watchNextItem
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class MetadataPartsTest {

    private val labels = MetadataLabels(
        episode = { season, episode -> "S$season E$episode" },
        minutes = { "$it min" },
        hoursMinutes = { hours, minutes -> "$hours hr $minutes min" },
        minutesLeft = { "$it min left" },
    )

    private fun plain(text: String) = MetadataPart(text, MetadataPart.Style.Plain)

    @Test
    fun everythingKnown_inTheReferenceOrder() {
        val item = ContinueWatchingItem(
            item = watchNextItem(season = "1", episode = "4"),
            appLabel = "Player",
            details = ShowDetails(
                genres = listOf("Drama", "Crime"),
                year = 2025,
                rating = "M",
                runtimeMinutes = 106,
                quality = "4K",
            ),
        )
        assertThat(metadataParts(item, labels)).containsExactly(
            plain("Drama"),
            plain("2025"),
            MetadataPart("M", MetadataPart.Style.Outlined),
            plain("S1 E4"),
            plain("1 hr 46 min"),
            MetadataPart("4K", MetadataPart.Style.Filled),
        ).inOrder()
    }

    @Test
    fun timeLeft_replacesRunningTime_whenTheAppReportedBoth() {
        val item = ContinueWatchingItem(
            item = watchNextItem(durationMillis = 50 * 60_000L, positionMillis = 20 * 60_000L),
            appLabel = null,
            details = ShowDetails(runtimeMinutes = 50),
        )
        assertThat(metadataParts(item, labels)).containsExactly(plain("30 min left"))
    }

    @Test
    fun nothingKnown_isAnEmptyLine() {
        val item = ContinueWatchingItem(item = watchNextItem(), appLabel = null)
        assertThat(metadataParts(item, labels)).isEmpty()
    }

    @Test
    fun seasonZero_isntShown() {
        // Specials and one app's numbering use season 0.
        val item = ContinueWatchingItem(
            item = watchNextItem(season = "0", episode = "1"),
            appLabel = null,
        )
        assertThat(metadataParts(item, labels)).isEmpty()
    }

    @Test
    fun minutesLeft_ignoresImplausibleDurations() {
        assertThat(minutesLeft(2317, 552)).isNull()
        assertThat(minutesLeft(60 * 60_000L, 0)).isNull()
        assertThat(minutesLeft(60 * 60_000L, 59 * 60_000L + 1)).isEqualTo(1)
        assertThat(minutesLeft(null, 10)).isNull()
    }

    @Test
    fun episodeName_isShownUnlessItRepeatsTheShow() {
        assertThat(
            ContinueWatchingItem(
                watchNextItem(title = "Season 1, Episode 1", episodeTitle = "A Long Way Round"),
                null,
            )
                .episodeName(),
        ).isEqualTo("A Long Way Round")
        assertThat(
            ContinueWatchingItem(
                watchNextItem(title = "The Quiet Orchard", episodeTitle = "The Quiet Orchard"),
                null,
            )
                .episodeName(),
        ).isNull()
    }
}
