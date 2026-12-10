package app.frostlauncher.data.settings

import app.frostlauncher.core.designsystem.GlassFrost
import app.frostlauncher.core.designsystem.GlassLayout
import app.frostlauncher.core.designsystem.MotionPreference
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * Converts [LauncherSettings] to and from JSON, for storage and for backup files. Unknown or
 * invalid values fall back to their defaults, so a file from a newer or older version still
 * restores everything it can.
 */
object SettingsCodec {

    /** Written into backups; bump when the format changes in a way old versions can't read. */
    const val BACKUP_FORMAT = 1

    fun encode(settings: LauncherSettings): JSONObject = JSONObject()
        .put(GRID_COLUMNS, settings.gridColumns)
        .put(APP_SORT, settings.appSort.name)
        .put(SHOW_APP_NAMES, settings.showAppNames)
        .put(HIDDEN_APPS, JSONArray(settings.hiddenApps.sorted()))
        .put(WALLPAPER, settings.wallpaper.name)
        .put(GLASS_FROST, settings.glassFrost.name)
        .put(MOTION, settings.motion.name)
        .put(SHOW_CLOCK, settings.showClock)
        .put(CLOCK_FORMAT, settings.clockFormat.name)
        .put(AVATAR, settings.avatar.name)
        .put(SHOW_CONTINUE_WATCHING, settings.showContinueWatching)
        .put(AUTO_ADVANCE_FEATURED, settings.autoAdvanceFeatured)
        .put(SHOW_RECOMMENDATIONS, settings.showRecommendations)
        .put(OPEN_PICKS_IN_NUVIO, settings.openPicksInNuvio)
        .put(LOOK_UP_SHOW_DETAILS, settings.lookUpShowDetails)
        .put(OPEN_OVER_STOCK_HOME, settings.openOverStockHome)
        .put(HOME_BUTTON_PROMPT_DISMISSED, settings.homeButtonPromptDismissed)
        .put(PHOTO_VERSION, settings.photoVersion)

    fun decode(json: JSONObject): LauncherSettings {
        val defaults = LauncherSettings()
        return LauncherSettings(
            gridColumns = json.optInt(GRID_COLUMNS, defaults.gridColumns)
                .takeIf { it in GlassLayout.GRID_COLUMN_CHOICES } ?: defaults.gridColumns,
            appSort = json.enum(APP_SORT, defaults.appSort),
            showAppNames = json.optBoolean(SHOW_APP_NAMES, defaults.showAppNames),
            hiddenApps = json.optJSONArray(HIDDEN_APPS)?.strings()?.toSet() ?: defaults.hiddenApps,
            wallpaper = json.enum(WALLPAPER, defaults.wallpaper),
            glassFrost = json.enum<GlassFrost>(GLASS_FROST, defaults.glassFrost),
            motion = json.enum<MotionPreference>(MOTION, defaults.motion),
            showClock = json.optBoolean(SHOW_CLOCK, defaults.showClock),
            clockFormat = json.enum(CLOCK_FORMAT, defaults.clockFormat),
            avatar = json.enum(AVATAR, defaults.avatar),
            showContinueWatching =
                json.optBoolean(SHOW_CONTINUE_WATCHING, defaults.showContinueWatching),
            autoAdvanceFeatured =
                json.optBoolean(AUTO_ADVANCE_FEATURED, defaults.autoAdvanceFeatured),
            showRecommendations =
                json.optBoolean(SHOW_RECOMMENDATIONS, defaults.showRecommendations),
            openPicksInNuvio = json.optBoolean(OPEN_PICKS_IN_NUVIO, defaults.openPicksInNuvio),
            lookUpShowDetails =
                json.optBoolean(LOOK_UP_SHOW_DETAILS, defaults.lookUpShowDetails),
            openOverStockHome = json.optBoolean(OPEN_OVER_STOCK_HOME, defaults.openOverStockHome),
            homeButtonPromptDismissed =
                json.optBoolean(HOME_BUTTON_PROMPT_DISMISSED, defaults.homeButtonPromptDismissed),
            photoVersion = json.optLong(PHOTO_VERSION, defaults.photoVersion),
        )
    }

    /** A backup file: the settings and the home screen's app order. */
    fun encodeBackup(settings: LauncherSettings, appOrder: List<String>?): String = JSONObject()
        .put(FORMAT, BACKUP_FORMAT)
        .put(SETTINGS, encode(settings))
        .apply { if (appOrder != null) put(APP_ORDER, JSONArray(appOrder)) }
        .toString(2)

    /** What a backup file holds. */
    data class Backup(val settings: LauncherSettings, val appOrder: List<String>?)

    /**
     * Reads a backup written by [encodeBackup]. Photos aren't part of a backup, so a photo
     * wallpaper or avatar comes back as the default.
     *
     * @throws IllegalArgumentException if [text] isn't a Frost backup.
     */
    fun decodeBackup(text: String): Backup {
        val root = try {
            JSONObject(text)
        } catch (e: JSONException) {
            throw IllegalArgumentException("Not a backup file", e)
        }
        val stored = root.optJSONObject(SETTINGS)
        require(stored != null && root.optInt(FORMAT, 0) in 1..BACKUP_FORMAT) {
            "Not a backup file"
        }
        val settings = decode(stored).let {
            it.copy(
                wallpaper = it.wallpaper.takeUnless { style -> style == WallpaperStyle.Photo }
                    ?: WallpaperStyle.DeepBlue,
                avatar = it.avatar.takeUnless { style -> style == AvatarStyle.Photo }
                    ?: AvatarStyle.Silhouette,
            )
        }
        return Backup(settings, root.optJSONArray(APP_ORDER)?.strings())
    }

    private inline fun <reified T : Enum<T>> JSONObject.enum(key: String, default: T): T =
        optString(key).let { name -> enumValues<T>().firstOrNull { it.name == name } } ?: default

    private fun JSONArray.strings(): List<String> =
        (0 until length()).mapNotNull { optString(it).takeIf(String::isNotEmpty) }

    private const val FORMAT = "format"
    private const val SETTINGS = "settings"
    private const val APP_ORDER = "appOrder"
    private const val GRID_COLUMNS = "gridColumns"
    private const val APP_SORT = "appSort"
    private const val SHOW_APP_NAMES = "showAppNames"
    private const val HIDDEN_APPS = "hiddenApps"
    private const val WALLPAPER = "wallpaper"
    private const val GLASS_FROST = "glassFrost"
    private const val MOTION = "motion"
    private const val SHOW_CLOCK = "showClock"
    private const val CLOCK_FORMAT = "clockFormat"
    private const val AVATAR = "avatar"
    private const val SHOW_CONTINUE_WATCHING = "showContinueWatching"
    private const val AUTO_ADVANCE_FEATURED = "autoAdvanceFeatured"
    private const val SHOW_RECOMMENDATIONS = "showRecommendations"
    private const val OPEN_PICKS_IN_NUVIO = "openPicksInNuvio"
    private const val LOOK_UP_SHOW_DETAILS = "lookUpShowDetails"
    private const val OPEN_OVER_STOCK_HOME = "openOverStockHome"
    private const val HOME_BUTTON_PROMPT_DISMISSED = "homeButtonPromptDismissed"
    private const val PHOTO_VERSION = "photoVersion"
}
