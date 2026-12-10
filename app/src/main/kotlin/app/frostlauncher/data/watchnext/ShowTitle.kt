package app.frostlauncher.data.watchnext

/**
 * The show or movie name to display, or null if the app published no name.
 *
 * Some apps put only the episode's numbering in the title ("Season 1, Episode 1") with no show
 * name in any Watch Next column. Their artwork carries the show's logo, so such titles are hidden
 * rather than shown.
 */
fun displayTitle(title: String): String? = title.takeUnless { NUMBERING_ONLY.matches(it) }

/** "Season 1, Episode 1", "Series 2 Ep 3", "S1:E4", "S01E04", "Episode 37", "Ep. 5". */
private val NUMBERING_ONLY = Regex(
    """^\s*(?:(?:season|series|s)\s*\d+\s*[,:·\-–—|]?\s*)?(?:episode|ep\.?|e)\s*\d+\s*$""",
    RegexOption.IGNORE_CASE,
)
