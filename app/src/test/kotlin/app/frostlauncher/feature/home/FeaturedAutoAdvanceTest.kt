package app.frostlauncher.feature.home

import app.frostlauncher.data.watchnext.WatchNextItem
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class FeaturedAutoAdvanceTest {

    @Test
    fun nextFeaturedIndex_goesBackToTheFirstAfterTheLast() {
        assertThat(nextFeaturedIndex(0, 3)).isEqualTo(1)
        assertThat(nextFeaturedIndex(2, 3)).isEqualTo(0)
        assertThat(nextFeaturedIndex(0, 1)).isEqualTo(0)
        assertThat(nextFeaturedIndex(0, 0)).isEqualTo(0)
    }

    @Test
    fun neighbors_withoutWrap_stopAtTheEnds() {
        val items = items(3)
        assertThat(ids(neighborsOf(items, 0))).containsExactly(1L)
        assertThat(ids(neighborsOf(items, 1))).containsExactly(0L, 2L).inOrder()
        assertThat(ids(neighborsOf(items, 2))).containsExactly(1L)
    }

    @Test
    fun neighbors_withWrap_buildTheFirstShowAfterTheLast() {
        val items = items(3)
        assertThat(ids(neighborsOf(items, 0, wrapNext = true))).containsExactly(1L)
        assertThat(ids(neighborsOf(items, 1, wrapNext = true))).containsExactly(0L, 2L).inOrder()
        assertThat(ids(neighborsOf(items, 2, wrapNext = true))).containsExactly(1L, 0L).inOrder()
    }

    @Test
    fun neighbors_withWrap_neverListAShowTwiceOrItself() {
        assertThat(ids(neighborsOf(items(2), 1, wrapNext = true))).containsExactly(0L)
        assertThat(neighborsOf(items(1), 0, wrapNext = true)).isEmpty()
        assertThat(neighborsOf(emptyList(), 0, wrapNext = true)).isEmpty()
    }

    private fun ids(items: List<ContinueWatchingItem>) = items.map { it.item.id }

    private fun items(count: Int) = List(count) { index ->
        ContinueWatchingItem(
            item = WatchNextItem(
                id = index.toLong(),
                packageName = "com.example.player",
                title = "Show $index",
                episodeTitle = null,
                seasonNumber = null,
                episodeNumber = null,
                posterUri = null,
                thumbnailUri = null,
                logoUri = null,
                intentUri = null,
                progress = null,
                lastEngagementMillis = 0L,
            ),
            appLabel = "Player",
        )
    }
}
