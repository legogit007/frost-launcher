package app.frostlauncher.data.watchnext

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ShowArtTest {

    /** A made-up server shaped like the app's real one. */
    private val servers = listOf(
        ImageServer(
            keyArt = Regex(
                """^(https://images\.example\.test/image/)($UUID_PATTERN)""" +
                    """/0-16x9\.(?:jpe?g|png|webp)(?:\?.*)?$""",
            ),
            titleArtPath = "12-4x1.png",
            textlessArtPath = "2-16x7.jpg",
        ),
    )

    @Test
    fun knownServerKeyArtMapsToTitleArtAndTextlessArt() {
        val poster = "https://images.example.test/image/" +
            "00000000-0000-4000-8000-000000000001/0-16x9.jpg?width=450"
        val art = knownShowArt(poster, titleArtWidthPx = 1920, artworkHeightPx = 1080, servers)
        assertThat(art).isEqualTo(
            ShowArtUrls(
                titleArtUrl = "https://images.example.test/image/" +
                    "00000000-0000-4000-8000-000000000001/12-4x1.png?width=1920",
                artworkUrl = "https://images.example.test/image/" +
                    "00000000-0000-4000-8000-000000000001/2-16x7.jpg?height=1080",
            ),
        )
    }

    @Test
    fun knownServerKeyArtWithoutQueryOrInOtherFormatsMatches() {
        val base = "https://images.example.test/image/" +
            "00000000-0000-4000-8000-000000000002/0-16x9"
        listOf("$base.jpg", "$base.webp?width=320", "$base.png").forEach { poster ->
            assertThat(knownShowArt(poster, 1920, 1080, servers = servers)).isNotNull()
        }
    }

    @Test
    fun otherArtIsLeftAlone() {
        listOf(
            // TMDB.
            "https://image.tmdb.org/t/p/w500/examplePosterPath000000000.jpg",
            // A known server, but already another image type.
            "https://images.example.test/image/" +
                "00000000-0000-4000-8000-000000000001/2-16x7.jpg",
            // Not a known image server.
            "https://example.test/image/00000000-0000-4000-8000-000000000001/0-16x9.jpg",
            // Plain http.
            "http://images.example.test/image/" +
                "00000000-0000-4000-8000-000000000001/0-16x9.jpg",
        ).forEach { poster ->
            assertThat(knownShowArt(poster, 1920, 1080, servers = servers)).isNull()
        }
    }
}
