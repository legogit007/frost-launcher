package app.frostlauncher.data.watchnext

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ArtworkUrlsTest {

    @Test
    fun widthQueryIsRaisedToTarget() {
        val url = "https://images.example.test/image/abc123/0-16x9.jpg" +
            "?width=450"
        assertThat(upgradeArtworkUrl(url, 1920)).isEqualTo(
            "https://images.example.test/image/abc123/0-16x9.jpg" +
                "?width=1920",
        )
    }

    @Test
    fun heightIsScaledWithWidth() {
        assertThat(upgradeArtworkUrl("https://x.test/a.jpg?width=480&height=270&q=80", 1920))
            .isEqualTo("https://x.test/a.jpg?width=1920&height=1080&q=80")
    }

    @Test
    fun tmdbSizeStepsToFirstWidthAtLeastTarget() {
        val url = "https://image.tmdb.org/t/p/w500/n9Phw.jpg?v=horizontal_fix"
        assertThat(upgradeArtworkUrl(url, 1280))
            .isEqualTo("https://image.tmdb.org/t/p/w1280/n9Phw.jpg?v=horizontal_fix")
        assertThat(upgradeArtworkUrl(url, 1920))
            .isEqualTo("https://image.tmdb.org/t/p/original/n9Phw.jpg?v=horizontal_fix")
    }

    @Test
    fun largeEnoughOrUnknownUrlsAreUnchanged() {
        listOf(
            "https://image.tmdb.org/t/p/original/a.jpg",
            "https://x.test/a.jpg?width=3840",
            "https://x.test/a.jpg?maxwidth=450",
            "content://com.example/art/1",
        ).forEach { url -> assertThat(upgradeArtworkUrl(url, 1920)).isEqualTo(url) }
    }
}
