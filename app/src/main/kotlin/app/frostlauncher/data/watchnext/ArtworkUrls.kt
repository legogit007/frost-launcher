package app.frostlauncher.data.watchnext

/**
 * Apps often publish Watch Next artwork as small thumbnails: an image resizer asked for
 * `?width=450`, or TMDB's `/t/p/w500/`. Shown full screen, that is a 4× blow-up. Such servers
 * return the same image at any size up to 3840×2160, so this rewrites the URL to ask for at least
 * [targetWidth] pixels.
 *
 * Unrecognised URLs are returned unchanged. Callers should fall back to the original URL if the
 * rewritten one fails to load.
 */
fun upgradeArtworkUrl(url: String, targetWidth: Int): String = upgradeTmdb(url, targetWidth)
    ?: upgradeWidthQuery(url, targetWidth)
    ?: url

/** TMDB widths, ascending; `original` is the full upload (3840 px for many backdrops). */
private val TMDB_WIDTHS = listOf(300, 500, 780, 1280)
private val TMDB_PATH = Regex("""^(https?://image\.tmdb\.org/t/p/)(w\d+|original)(/.*)$""")

private fun upgradeTmdb(url: String, targetWidth: Int): String? {
    val match = TMDB_PATH.matchEntire(url) ?: return null
    val (prefix, size, rest) = match.destructured
    val current = size.removePrefix("w").toIntOrNull() ?: return url // already "original"
    if (current >= targetWidth) return url
    val next = TMDB_WIDTHS.firstOrNull { it >= targetWidth }?.let { "w$it" } ?: "original"
    return prefix + next + rest
}

private val WIDTH_PARAM = Regex("""([?&])width=(\d+)(?=&|#|$)""")
private val HEIGHT_PARAM = Regex("""([?&])height=(\d+)(?=&|#|$)""")

/**
 * Image resizers that take `width=` in the query. A `height=` alongside it is scaled by
 * the same factor so the aspect ratio holds.
 */
private fun upgradeWidthQuery(url: String, targetWidth: Int): String? {
    val match = WIDTH_PARAM.find(url) ?: return null
    val current = match.groupValues[2].toIntOrNull()?.takeIf { it > 0 } ?: return null
    if (current >= targetWidth) return url
    val withWidth = url.replaceRange(match.range, "${match.groupValues[1]}width=$targetWidth")
    return HEIGHT_PARAM.replace(withWidth) { height ->
        val scaled = height.groupValues[2].toLong() * targetWidth / current
        "${height.groupValues[1]}height=$scaled"
    }
}
