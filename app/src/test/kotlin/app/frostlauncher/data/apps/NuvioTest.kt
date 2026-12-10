package app.frostlauncher.data.apps

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class NuvioTest {

    @Test
    fun titleLink_namesTheKindAndTheTmdbId() {
        assertThat(Nuvio.titleLink(tmdbId = 12345, isMovie = true))
            .isEqualTo("nuvio://tmdb/movie/12345")
        assertThat(Nuvio.titleLink(tmdbId = 678, isMovie = false))
            .isEqualTo("nuvio://tmdb/tv/678")
    }

    @Test
    fun installedPackage_takesTheFirstCandidateInstalled() {
        val candidates = listOf("com.example.store", "com.example.direct")

        assertThat(Nuvio.installedPackage(setOf("com.example.other"), candidates)).isNull()
        assertThat(Nuvio.installedPackage(setOf("com.example.direct"), candidates))
            .isEqualTo("com.example.direct")
        assertThat(
            Nuvio.installedPackage(setOf("com.example.direct", "com.example.store"), candidates),
        ).isEqualTo("com.example.store")
    }

    @Test
    fun packages_haveBothBuilds() {
        assertThat(Nuvio.packages).hasSize(2)
        assertThat(Nuvio.packages.toSet()).hasSize(2)
    }
}
