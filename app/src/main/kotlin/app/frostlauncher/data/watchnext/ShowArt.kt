package app.frostlauncher.data.watchnext

/**
 * A show's title art (a transparent logo) and key art without text, from the publishing app's
 * own image server. The Featured row draws title art at the top left over textless key art.
 */
data class ShowArtUrls(val titleArtUrl: String, val artworkUrl: String)

/**
 * Some apps publish Watch Next key art with the show's logo baked into the middle and no
 * separate logo. Their image servers also serve, for the same image id, the title art and the
 * key art without text that the app's own website uses. For a poster from a known server, this
 * returns those two URLs.
 *
 * Undocumented, and a missing image may come back as HTTP 200 with a non-image body, so callers
 * must keep the published art unless both load.
 *
 * @param titleArtWidthPx width to ask for the title art canvas.
 * @param artworkHeightPx height to ask for the key art; it is cropped at the sides to fill the
 *   screen, so asking by height keeps it sharp.
 * @param servers the image servers to know; tests pass their own.
 * @return null if [posterUrl] isn't from a known image server.
 */
internal fun knownShowArt(
    posterUrl: String,
    titleArtWidthPx: Int,
    artworkHeightPx: Int,
    servers: List<ImageServer> = KNOWN_IMAGE_SERVERS,
): ShowArtUrls? = servers.firstNotNullOfOrNull { server ->
    server.showArt(posterUrl, titleArtWidthPx, artworkHeightPx)
}

/** An image server that serves title art and textless key art next to logo-baked key art. */
internal class ImageServer(
    /** Matches a published poster; group 1 is the base URL, group 2 the image id. */
    val keyArt: Regex,
    /** Path of the title art for an image id; PNG keeps the logo's transparency. */
    val titleArtPath: String,
    /** Path of the textless key art for an image id. */
    val textlessArtPath: String,
) {
    fun showArt(posterUrl: String, titleArtWidthPx: Int, artworkHeightPx: Int): ShowArtUrls? {
        val (base, id) = keyArt.matchEntire(posterUrl)?.destructured ?: return null
        return ShowArtUrls(
            titleArtUrl = "$base$id/$titleArtPath?width=$titleArtWidthPx",
            artworkUrl = "$base$id/$textlessArtPath?height=$artworkHeightPx",
        )
    }
}

internal const val UUID_PATTERN =
    """[0-9A-Fa-f]{8}-[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}-[0-9A-Fa-f]{12}"""

private val KNOWN_IMAGE_SERVERS = listOf(
    // Key art is `0-16x9`; `12-4x1` is the logo at the left of a transparent 4:1 canvas and
    // `2-16x7` is key art without text. The server converts by file extension.
    ImageServer(
        keyArt = Regex(
            """^(https://image-resizer-cloud-cdn\.cms-api\.tvnz\.co\.nz/image/)($UUID_PATTERN)""" +
                """/0-16x9\.(?:jpe?g|png|webp)(?:\?.*)?$""",
        ),
        titleArtPath = "12-4x1.png",
        textlessArtPath = "2-16x7.jpg",
    ),
)
