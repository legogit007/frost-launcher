package app.frostlauncher.data.settings

import app.frostlauncher.core.designsystem.GlassFrost
import app.frostlauncher.core.designsystem.GlassLayout
import app.frostlauncher.core.designsystem.MotionPreference

/** How the home screen orders apps. */
enum class AppSort {
    /** The order the user arranged in Edit Home Screen. */
    Custom,
    Alphabetical,
}

/** How the clock shows the time. */
enum class ClockFormat { System, TwelveHour, TwentyFourHour }

/** What fills the background when nothing is featured. */
enum class WallpaperStyle {
    DeepBlue,
    Aurora,
    Sunset,
    Graphite,

    /** A photo the user picked, stored in the app's files. */
    Photo,
}

/** The profile picture beside the clock. */
enum class AvatarStyle {
    /** A white silhouette on grey. */
    Silhouette,
    Snowflake,
    Star,
    Heart,
    Moon,

    /** A photo the user picked, stored in the app's files. */
    Photo,
}

/** Everything the user can change in Settings. Defaults match the launcher's original look. */
data class LauncherSettings(
    val gridColumns: Int = GlassLayout.DEFAULT_GRID_COLUMNS,
    val appSort: AppSort = AppSort.Custom,
    val showAppNames: Boolean = true,
    /** [app ids][app.frostlauncher.data.apps.LaunchableApp.id] left off the home screen. */
    val hiddenApps: Set<String> = emptySet(),
    val wallpaper: WallpaperStyle = WallpaperStyle.DeepBlue,
    val glassFrost: GlassFrost = GlassFrost.Standard,
    val motion: MotionPreference = MotionPreference.System,
    val showClock: Boolean = true,
    val clockFormat: ClockFormat = ClockFormat.System,
    val avatar: AvatarStyle = AvatarStyle.Silhouette,
    /** Show what the user is watching in the Featured row, when apps share it. */
    val showContinueWatching: Boolean = true,
    /** Move the Featured row on to the next show every few seconds while the dock is up. */
    val autoAdvanceFeatured: Boolean = true,
    /**
     * After Continue watching, a few series and movies trending on TMDB today. Needs the user's
     * own TMDB key (Show Details); sends only the key and language, nothing about the user.
     */
    val showRecommendations: Boolean = true,
    /**
     * Select on a recommendation opens its page in Nuvio rather than the TV's search, while
     * Nuvio is installed. Off unless the user turns it on.
     */
    val openPicksInNuvio: Boolean = false,
    /**
     * Look up what the user is watching online (TVmaze, and TMDB with the user's own key) for its
     * summary, genre, rating and cast. Off unless the user turns it on: it sends show names out.
     */
    val lookUpShowDetails: Boolean = false,
    /**
     * When the TV shows its own home screen (after a restart, for example), open Frost over it.
     * Needs the Home button service; only matters where Android sends Home to the TV's launcher.
     */
    val openOverStockHome: Boolean = true,
    /** Set once the user answers the Home button disclosure with "Not now". */
    val homeButtonPromptDismissed: Boolean = false,
    /** Bumped when a picked photo changes, so cached images are replaced. */
    val photoVersion: Long = 0,
) {
    init {
        require(gridColumns in GlassLayout.GRID_COLUMN_CHOICES) { "Unsupported columns" }
    }
}
