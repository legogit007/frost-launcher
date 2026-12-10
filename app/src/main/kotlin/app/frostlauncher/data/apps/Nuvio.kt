package app.frostlauncher.data.apps

/**
 * Nuvio, an open-source media app that can open a series or movie's page from its TMDB id.
 *
 * Its main activity takes `nuvio://tmdb/movie/{id}` and `nuvio://tmdb/tv/{id}` (Nuvio 1.1 and
 * later), turns the TMDB id into its own and opens that title's details page.
 */
object Nuvio {

    /** Its Google Play build first, then the build it publishes itself. */
    val packages: List<String> = listOf("com.nuvio.app", "com.nuvio.tv")

    /** The first of [candidates] that is installed, or null when none is. */
    fun installedPackage(
        installed: Collection<String>,
        candidates: List<String> = packages,
    ): String? = candidates.firstOrNull { it in installed }

    /** The link that opens a title's page in Nuvio. */
    fun titleLink(tmdbId: Long, isMovie: Boolean): String =
        "nuvio://tmdb/${if (isMovie) "movie" else "tv"}/$tmdbId"
}
