package app.frostlauncher.data.apps

/** An installed app with a TV launch point. */
data class LaunchableApp(
    val packageName: String,
    val activityName: String,
    val label: String,
    /** False for apps built into the system image, which can't be uninstalled. */
    val isRemovable: Boolean = true,
    /** True for the launcher's own Settings tile, which can't be hidden. */
    val isLauncherSettings: Boolean = false,
    /** When the package was last installed or updated, so cached artwork can be replaced. */
    val updatedAt: Long = 0L,
    /**
     * The TV's store (Google Play, or the Amazon Appstore on Fire TV) when it installed this app
     * (or its latest update) and can show its page, so its menu can offer to open it there, where
     * updates are checked. Null otherwise.
     */
    val store: AppStore? = null,
) {
    val hasStorePage: Boolean get() = store != null

    /** Unique and stable across reloads. */
    val id: String get() = "$packageName/$activityName"
}
