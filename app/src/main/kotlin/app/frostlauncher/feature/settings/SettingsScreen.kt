package app.frostlauncher.feature.settings

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import app.frostlauncher.R
import app.frostlauncher.core.designsystem.GlassColors
import app.frostlauncher.core.designsystem.GlassFrost
import app.frostlauncher.core.designsystem.GlassLayout
import app.frostlauncher.core.designsystem.GlassPanel
import app.frostlauncher.core.designsystem.GlassTypography
import app.frostlauncher.core.designsystem.MotionPreference
import app.frostlauncher.core.designsystem.pt
import app.frostlauncher.data.settings.AppSort
import app.frostlauncher.data.settings.AvatarStyle
import app.frostlauncher.data.settings.ClockFormat
import app.frostlauncher.data.settings.LauncherSettings
import app.frostlauncher.data.settings.PhotoKind
import app.frostlauncher.data.settings.WallpaperStyle
import app.frostlauncher.feature.home.HomeWallpaper
import app.frostlauncher.feature.homebutton.HomeButtonDisclosure
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import java.text.DateFormat
import java.util.Date

/** The Settings sections, in the order they're listed. */
enum class SettingsCategory(@param:StringRes val title: Int) {
    Apps(R.string.settings_category_apps),
    Look(R.string.settings_category_look),
    Clock(R.string.settings_category_clock),
    Home(R.string.settings_category_home),
    ShowDetails(R.string.settings_category_show_details),
    Backup(R.string.settings_category_backup),
    About(R.string.settings_category_about),
}

/** A page opened from a row, shown in place of its category's rows. */
internal enum class SubPage { HiddenApps, Licenses, TmdbKey }

/** What Settings needs from where it is shown: pickers, prompts and links. */
class SettingsHost(
    /** Opens a photo picker; null when the device has none. */
    val pickPhoto: ((PhotoKind) -> Unit)?,
    /** Opens a document picker for a backup file; null when the device has none. */
    val openBackupFile: (() -> Unit)?,
    val requestContinueWatchingAccess: () -> Unit,
    val openPrivacyPolicy: () -> Unit,
    val privacyPolicyUrl: String,
    val versionName: String,
    val licenseText: () -> String,
    val close: () -> Unit,
    /**
     * Opens TMDB key entry where it can be typed; null to open it in place. Quick Settings is an
     * overlay window, which can't show the keyboard.
     */
    val enterTmdbKey: (() -> Unit)? = null,
)

/**
 * Where the user is in Settings: the open category, any page opened from a row, and whether the
 * Home button disclosure is showing. Shared by the full Settings screen and Settings in Quick
 * Settings, which handle Back differently but step back the same way.
 */
@Stable
class SettingsNavigation internal constructor(
    category: MutableState<SettingsCategory>,
    subPage: MutableState<SubPage?>,
    showDisclosure: MutableState<Boolean>,
) {
    var category by category
        internal set
    internal var subPage by subPage
    var showDisclosure by showDisclosure
        internal set

    /** Whether focus is in the open category's rows rather than in the category list. */
    internal var isPanelFocused by mutableStateOf(false)

    /**
     * Set when the disclosure closes. Focus returns to the rows only once the disclosure has
     * left the screen: while it shows, it keeps focus inside itself.
     */
    internal var returnFocusToPanel by mutableStateOf(false)

    /** On the open category's row, so focusing the list never opens a different category. */
    internal val categoryFocus = FocusRequester()
    internal val panelFocus = FocusRequester()

    /** Focuses the open category in the category list. */
    fun focusCategories() {
        categoryFocus.requestFocus()
    }

    /**
     * Steps back once: closes the disclosure, then a page, then leaves the rows for the category
     * list. Returns false at the category list, where Back should leave Settings.
     */
    fun back(): Boolean {
        when {
            showDisclosure -> closeDisclosure()

            subPage != null -> {
                subPage = null
                panelFocus.requestFocus()
            }

            isPanelFocused -> focusCategories()

            else -> return false
        }
        return true
    }

    internal fun closeDisclosure() {
        showDisclosure = false
        returnFocusToPanel = true
    }
}

@Composable
fun rememberSettingsNavigation(
    initialCategory: SettingsCategory = SettingsCategory.Apps,
): SettingsNavigation = rememberSettingsNavigation(initialCategory, initialSubPage = null)

/** Settings opened on [initialCategory], with [initialSubPage] open in it if not null. */
@Composable
internal fun rememberSettingsNavigation(
    initialCategory: SettingsCategory,
    initialSubPage: SubPage?,
): SettingsNavigation {
    val category = rememberSaveable { mutableStateOf(initialCategory) }
    val subPage = rememberSaveable { mutableStateOf(initialSubPage) }
    val showDisclosure = rememberSaveable { mutableStateOf(false) }
    return remember { SettingsNavigation(category, subPage, showDisclosure) }
}

/**
 * The launcher's Settings: categories on the left, the open category's rows in a glass panel on
 * the right, over the user's wallpaper. Moving through the categories opens each one; Right or
 * Select moves into its rows. Back goes from a page to its category, from the rows to the
 * categories, and from there back home.
 */
@Composable
fun SettingsScreen(
    uiState: SettingsUiState,
    viewModel: SettingsViewModel,
    host: SettingsHost,
    wallpaperPhoto: java.io.File?,
    navigation: SettingsNavigation = rememberSettingsNavigation(),
) {
    val settings = uiState.settings
    val backdrop = rememberLayerBackdrop()

    LaunchedEffect(Unit) { navigation.focusCategories() }
    // The disclosure handles its own Back ("Not now").
    BackHandler(enabled = !navigation.showDisclosure) {
        if (!navigation.back()) host.close()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxSize().layerBackdrop(backdrop)) {
            HomeWallpaper(
                style = settings.wallpaper,
                photo = wallpaperPhoto,
                photoVersion = settings.photoVersion,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Spacer(Modifier.fillMaxSize().background(Color.Black.copy(alpha = BACKGROUND_DIM)))
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    horizontal = GlassLayout.safeAreaHorizontal,
                    vertical = GlassLayout.safeAreaVertical,
                ),
        ) {
            Column(modifier = Modifier.width(CategoryWidth).fillMaxHeight()) {
                BasicText(
                    text = stringResource(R.string.settings_title),
                    style = GlassTypography.title2,
                    modifier = Modifier.padding(start = 32.pt, bottom = 36.pt),
                )
                SettingsCategoryList(navigation = navigation)
            }
            Spacer(Modifier.width(48.pt))
            GlassPanel(
                backdrop = backdrop,
                shape = RoundedCornerShape(48.pt),
                modifier = Modifier.weight(1f).fillMaxHeight(),
            ) {
                SettingsPage(
                    uiState = uiState,
                    viewModel = viewModel,
                    host = host,
                    navigation = navigation,
                    modifier = Modifier.fillMaxSize().padding(24.pt),
                )
            }
        }
        SettingsDisclosure(
            navigation = navigation,
            onAgree = viewModel::onHomeButtonAgree,
            backdrop = backdrop,
        )
    }
}

/**
 * The Settings categories, one row each. Moving onto a category opens it; Right or Select moves
 * into its rows.
 */
@Composable
fun SettingsCategoryList(navigation: SettingsNavigation, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            // Entering the list from elsewhere lands on the open category.
            .focusRestorer(navigation.categoryFocus)
            .focusGroup()
            .onKeyEvent { event ->
                if (event.key != Key.DirectionRight) return@onKeyEvent false
                if (event.type == KeyEventType.KeyDown) navigation.panelFocus.requestFocus()
                true
            },
    ) {
        SettingsCategory.entries.forEach { entry ->
            val isOpen = entry == navigation.category
            SettingsRow(
                title = stringResource(entry.title),
                isSelected = isOpen,
                onClick = { navigation.panelFocus.requestFocus() },
                modifier = Modifier
                    .then(
                        if (isOpen) Modifier.focusRequester(navigation.categoryFocus) else Modifier,
                    )
                    .onFocusChanged { state ->
                        if (state.isFocused && entry != navigation.category) {
                            navigation.category = entry
                            navigation.subPage = null
                        }
                    },
            )
        }
    }
}

/**
 * The open category's rows (or a page opened from one) under its heading and a line for
 * messages. Left returns to the category list.
 */
@Composable
fun SettingsPage(
    uiState: SettingsUiState,
    viewModel: SettingsViewModel,
    host: SettingsHost,
    navigation: SettingsNavigation,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        val heading = when (navigation.subPage) {
            SubPage.HiddenApps -> stringResource(R.string.settings_hidden_apps)
            SubPage.Licenses -> stringResource(R.string.settings_licenses)
            SubPage.TmdbKey -> stringResource(R.string.settings_tmdb_key)
            null -> stringResource(navigation.category.title)
        }
        BasicText(
            text = heading,
            style = GlassTypography.title3,
            modifier = Modifier.padding(start = 32.pt, top = 16.pt),
        )
        BasicText(
            text = uiState.message?.let { messageText(it) }.orEmpty(),
            style = GlassTypography.caption1.copy(color = GlassColors.secondaryLabel),
            modifier = Modifier
                .padding(start = 32.pt, top = 8.pt, bottom = 8.pt)
                .height(32.pt),
        )
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(6.pt),
            contentPadding = PaddingValues(bottom = 24.pt),
            modifier = Modifier
                .fillMaxSize()
                .focusRequester(navigation.panelFocus)
                .focusRestorer()
                .onFocusChanged { navigation.isPanelFocused = it.hasFocus }
                .onKeyEvent { event ->
                    if (event.key != Key.DirectionLeft) return@onKeyEvent false
                    if (event.type == KeyEventType.KeyDown) navigation.focusCategories()
                    true
                },
        ) {
            when (navigation.subPage) {
                SubPage.HiddenApps -> hiddenAppsPage(uiState, viewModel)

                SubPage.Licenses -> item(key = "licenses") {
                    LicensesText(host.licenseText())
                }

                SubPage.TmdbKey -> tmdbKeyPage(
                    uiState = uiState,
                    viewModel = viewModel,
                    onSaved = { navigation.back() },
                )

                null -> categoryPage(
                    category = navigation.category,
                    uiState = uiState,
                    viewModel = viewModel,
                    host = host,
                    openSubPage = { page ->
                        navigation.subPage = page
                        navigation.panelFocus.requestFocus()
                    },
                    showDisclosure = { navigation.showDisclosure = true },
                )
            }
        }
    }
}

/**
 * The Home button disclosure, while [SettingsNavigation.showDisclosure] is set.
 *
 * @param onAgree opens Android's accessibility settings, where the service is turned on.
 */
@Composable
fun SettingsDisclosure(navigation: SettingsNavigation, onAgree: () -> Unit, backdrop: Backdrop?) {
    if (!navigation.showDisclosure) {
        LaunchedEffect(navigation.returnFocusToPanel) {
            if (navigation.returnFocusToPanel) {
                navigation.returnFocusToPanel = false
                navigation.panelFocus.requestFocus()
            }
        }
        return
    }
    HomeButtonDisclosure(
        backdrop = backdrop,
        onAgree = {
            navigation.showDisclosure = false
            onAgree()
        },
        onNotNow = navigation::closeDisclosure,
    )
}

private fun LazyListScope.categoryPage(
    category: SettingsCategory,
    uiState: SettingsUiState,
    viewModel: SettingsViewModel,
    host: SettingsHost,
    openSubPage: (SubPage) -> Unit,
    showDisclosure: () -> Unit,
) {
    when (category) {
        SettingsCategory.Apps -> appsPage(uiState.settings, uiState, viewModel, openSubPage)
        SettingsCategory.Look -> lookPage(uiState.settings, viewModel, host)
        SettingsCategory.Clock -> clockPage(uiState.settings, viewModel, host)
        SettingsCategory.Home -> homePage(uiState, viewModel, host, showDisclosure)
        SettingsCategory.ShowDetails -> showDetailsPage(uiState, viewModel, host, openSubPage)
        SettingsCategory.Backup -> backupPage(uiState, viewModel, host)
        SettingsCategory.About -> aboutPage(host, openSubPage)
    }
}

private fun LazyListScope.appsPage(
    settings: LauncherSettings,
    uiState: SettingsUiState,
    viewModel: SettingsViewModel,
    openSubPage: (SubPage) -> Unit,
) {
    item(key = "columns") {
        SettingsRow(
            title = stringResource(R.string.settings_columns),
            value = settings.gridColumns.toString(),
            onAdjust = { step ->
                viewModel.update {
                    val columns = GlassLayout.GRID_COLUMN_CHOICES.cycle(it.gridColumns, step)
                    it.copy(gridColumns = columns)
                }
            },
        )
    }
    item(key = "order") {
        SettingsRow(
            title = stringResource(R.string.settings_order),
            value = stringResource(
                when (settings.appSort) {
                    AppSort.Custom -> R.string.settings_order_custom
                    AppSort.Alphabetical -> R.string.settings_order_alphabetical
                },
            ),
            onAdjust = { step ->
                viewModel.update { it.copy(appSort = AppSort.entries.cycle(it.appSort, step)) }
            },
        )
    }
    item(key = "names") {
        SettingsRow(
            title = stringResource(R.string.settings_app_names),
            summary = stringResource(R.string.settings_app_names_summary),
            value = onOff(settings.showAppNames),
            onClick = { viewModel.update { it.copy(showAppNames = !it.showAppNames) } },
        )
    }
    item(key = "hidden") {
        val hiddenCount = uiState.apps.count { it.id in settings.hiddenApps }
        SettingsRow(
            title = stringResource(R.string.settings_hidden_apps),
            value = if (hiddenCount == 0) {
                stringResource(R.string.settings_hidden_apps_none)
            } else {
                pluralStringResource(R.plurals.settings_hidden_apps_count, hiddenCount, hiddenCount)
            },
            onClick = { openSubPage(SubPage.HiddenApps) },
        )
    }
}

private fun LazyListScope.hiddenAppsPage(uiState: SettingsUiState, viewModel: SettingsViewModel) {
    items(uiState.apps, key = { it.id }) { app ->
        val isHidden = app.id in uiState.settings.hiddenApps
        SettingsRow(
            title = app.label,
            value = stringResource(
                if (isHidden) R.string.settings_app_hidden else R.string.settings_app_shown,
            ),
            onClick = { viewModel.setHidden(app, !isHidden) },
        )
    }
}

private fun LazyListScope.lookPage(
    settings: LauncherSettings,
    viewModel: SettingsViewModel,
    host: SettingsHost,
) {
    item(key = "glass") {
        SettingsRow(
            title = stringResource(R.string.settings_glass),
            summary = stringResource(R.string.settings_glass_summary),
            value = stringResource(settings.glassFrost.label),
            onAdjust = { step ->
                viewModel.update {
                    it.copy(glassFrost = GlassFrost.entries.cycle(it.glassFrost, step))
                }
            },
        )
    }
    item(key = "wallpaper") {
        // A photo is offered only once one has been picked.
        val styles = WallpaperStyle.entries.filter {
            it != WallpaperStyle.Photo || settings.wallpaper == WallpaperStyle.Photo
        }
        SettingsRow(
            title = stringResource(R.string.settings_wallpaper),
            value = stringResource(settings.wallpaper.label),
            onAdjust = { step ->
                viewModel.update { it.copy(wallpaper = styles.cycle(it.wallpaper, step)) }
            },
        )
    }
    host.pickPhoto?.let { pick ->
        item(key = "wallpaperPhoto") {
            SettingsRow(
                title = stringResource(R.string.settings_choose_wallpaper_photo),
                onClick = { pick(PhotoKind.Wallpaper) },
            )
        }
    }
    item(key = "motion") {
        SettingsRow(
            title = stringResource(R.string.settings_reduce_motion),
            summary = stringResource(R.string.settings_reduce_motion_summary),
            value = stringResource(
                when (settings.motion) {
                    MotionPreference.System -> R.string.settings_system
                    MotionPreference.Reduced -> R.string.settings_on
                },
            ),
            onAdjust = { step ->
                viewModel.update {
                    it.copy(motion = MotionPreference.entries.cycle(it.motion, step))
                }
            },
        )
    }
}

private fun LazyListScope.clockPage(
    settings: LauncherSettings,
    viewModel: SettingsViewModel,
    host: SettingsHost,
) {
    item(key = "clock") {
        SettingsRow(
            title = stringResource(R.string.settings_show_clock),
            value = onOff(settings.showClock),
            onClick = { viewModel.update { it.copy(showClock = !it.showClock) } },
        )
    }
    item(key = "timeFormat") {
        SettingsRow(
            title = stringResource(R.string.settings_time_format),
            value = stringResource(
                when (settings.clockFormat) {
                    ClockFormat.System -> R.string.settings_system
                    ClockFormat.TwelveHour -> R.string.settings_time_12
                    ClockFormat.TwentyFourHour -> R.string.settings_time_24
                },
            ),
            onAdjust = { step ->
                viewModel.update {
                    it.copy(clockFormat = ClockFormat.entries.cycle(it.clockFormat, step))
                }
            },
        )
    }
    item(key = "avatar") {
        val styles = AvatarStyle.entries.filter {
            it != AvatarStyle.Photo || settings.avatar == AvatarStyle.Photo
        }
        SettingsRow(
            title = stringResource(R.string.settings_profile_picture),
            value = stringResource(settings.avatar.label),
            onAdjust = { step ->
                viewModel.update { it.copy(avatar = styles.cycle(it.avatar, step)) }
            },
        )
    }
    host.pickPhoto?.let { pick ->
        item(key = "avatarPhoto") {
            SettingsRow(
                title = stringResource(R.string.settings_choose_profile_photo),
                onClick = { pick(PhotoKind.Avatar) },
            )
        }
    }
}

private fun LazyListScope.homePage(
    uiState: SettingsUiState,
    viewModel: SettingsViewModel,
    host: SettingsHost,
    showDisclosure: () -> Unit,
) {
    val settings = uiState.settings
    item(key = "continueWatching") {
        SettingsRow(
            title = stringResource(R.string.settings_continue_watching),
            summary = stringResource(R.string.settings_continue_watching_summary),
            value = onOff(settings.showContinueWatching),
            onClick = {
                viewModel.update { it.copy(showContinueWatching = !it.showContinueWatching) }
            },
        )
    }
    if (settings.showContinueWatching) {
        item(key = "autoAdvanceFeatured") {
            SettingsRow(
                title = stringResource(R.string.settings_auto_advance_featured),
                summary = stringResource(R.string.settings_auto_advance_featured_summary),
                value = onOff(settings.autoAdvanceFeatured),
                onClick = {
                    viewModel.update { it.copy(autoAdvanceFeatured = !it.autoAdvanceFeatured) }
                },
            )
        }
        item(key = "access") {
            SettingsRow(
                title = stringResource(R.string.settings_continue_watching_access),
                summary = stringResource(R.string.settings_continue_watching_access_summary),
                value = stringResource(
                    when {
                        !uiState.isContinueWatchingAvailable -> R.string.settings_access_unavailable
                        uiState.hasContinueWatchingAccess -> R.string.settings_access_allowed
                        else -> R.string.settings_access_allow
                    },
                ),
                onClick = if (
                    uiState.hasContinueWatchingAccess || !uiState.isContinueWatchingAvailable
                ) {
                    null
                } else {
                    host.requestContinueWatchingAccess
                },
            )
        }
        // In the same row as the shows, so it goes with Continue watching.
        item(key = "recommendations") {
            SettingsRow(
                title = stringResource(R.string.settings_recommendations),
                summary = stringResource(R.string.settings_recommendations_summary),
                value = onOff(settings.showRecommendations),
                onClick = {
                    viewModel.update { it.copy(showRecommendations = !it.showRecommendations) }
                },
            )
        }
        // Only offered while Nuvio is installed; without it, picks open the TV's search.
        if (settings.showRecommendations && uiState.isNuvioInstalled) {
            item(key = "openPicksInNuvio") {
                SettingsRow(
                    title = stringResource(R.string.settings_open_picks_in_nuvio),
                    summary = stringResource(R.string.settings_open_picks_in_nuvio_summary),
                    value = onOff(settings.openPicksInNuvio),
                    onClick = {
                        viewModel.update { it.copy(openPicksInNuvio = !it.openPicksInNuvio) }
                    },
                )
            }
        }
    }
    item(key = "homeButton") {
        SettingsRow(
            title = stringResource(R.string.settings_home_button),
            summary = stringResource(R.string.settings_home_button_summary),
            value = stringResource(
                if (uiState.isHomeButtonEnabled) {
                    R.string.settings_on
                } else {
                    R.string.settings_home_button_turn_on
                },
            ),
            onClick = showDisclosure,
        )
    }
    // Needs the Home button service, which does the opening.
    if (uiState.isHomeButtonEnabled) {
        item(key = "openOverStockHome") {
            SettingsRow(
                title = stringResource(R.string.settings_open_over_stock_home),
                summary = stringResource(R.string.settings_open_over_stock_home_summary),
                value = onOff(settings.openOverStockHome),
                onClick = {
                    viewModel.update { it.copy(openOverStockHome = !it.openOverStockHome) }
                },
            )
        }
    }
}

private fun LazyListScope.showDetailsPage(
    uiState: SettingsUiState,
    viewModel: SettingsViewModel,
    host: SettingsHost,
    openSubPage: (SubPage) -> Unit,
) {
    val settings = uiState.settings
    item(key = "lookUp") {
        SettingsRow(
            title = stringResource(R.string.settings_look_up_show_details),
            summary = stringResource(R.string.settings_look_up_show_details_summary),
            value = onOff(settings.lookUpShowDetails),
            onClick = { viewModel.update { it.copy(lookUpShowDetails = !it.lookUpShowDetails) } },
        )
    }
    item(key = "tmdbKey") {
        SettingsRow(
            title = stringResource(R.string.settings_tmdb_key),
            summary = stringResource(R.string.settings_tmdb_key_summary),
            value = stringResource(
                if (uiState.hasTmdbKey) {
                    R.string.settings_tmdb_key_set
                } else {
                    R.string.settings_tmdb_key_not_set
                },
            ),
            onClick = host.enterTmdbKey ?: { openSubPage(SubPage.TmdbKey) },
        )
    }
    if (uiState.hasTmdbKey) {
        item(key = "removeTmdbKey") {
            SettingsRow(
                title = stringResource(R.string.settings_tmdb_key_remove),
                onClick = viewModel::removeTmdbKey,
            )
        }
    }
    item(key = "creditsTmdb") {
        TmdbCredit(modifier = Modifier.padding(start = 32.pt, top = 28.pt, end = 32.pt))
    }
    item(key = "creditsTvMaze") {
        SettingsHeading(stringResource(R.string.settings_credits_tvmaze))
    }
}

private fun LazyListScope.backupPage(
    uiState: SettingsUiState,
    viewModel: SettingsViewModel,
    host: SettingsHost,
) {
    item(key = "backUp") {
        SettingsRow(
            title = stringResource(R.string.settings_back_up_now),
            summary = stringResource(R.string.settings_backup_note),
            onClick = viewModel::backUpNow,
        )
    }
    if (uiState.backups.isEmpty()) {
        item(key = "none") { SettingsHeading(stringResource(R.string.settings_no_backups)) }
    }
    items(uiState.backups, key = { it.uri.toString() }) { backup ->
        val date = remember(backup.modifiedMillis) {
            DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                .format(Date(backup.modifiedMillis))
        }
        SettingsRow(
            title = stringResource(R.string.settings_restore, date),
            summary = backup.name,
            onClick = { viewModel.restore(backup.uri) },
        )
    }
    host.openBackupFile?.let { open ->
        item(key = "openFile") {
            SettingsRow(
                title = stringResource(R.string.settings_open_backup_file),
                onClick = open,
            )
        }
    }
    item(key = "reset") {
        var armed by remember { mutableStateOf(false) }
        SettingsRow(
            title = stringResource(R.string.settings_reset),
            summary = stringResource(R.string.settings_reset_summary),
            value = if (armed) stringResource(R.string.settings_reset_confirm) else null,
            onClick = {
                if (armed) {
                    armed = false
                    viewModel.reset()
                } else {
                    armed = true
                }
            },
            modifier = Modifier.onFocusChanged { if (!it.isFocused) armed = false },
        )
    }
}

private fun LazyListScope.aboutPage(host: SettingsHost, openSubPage: (SubPage) -> Unit) {
    item(key = "version") {
        SettingsRow(
            title = stringResource(R.string.settings_version),
            value = host.versionName,
            onClick = {},
        )
    }
    item(key = "privacy") {
        SettingsRow(
            title = stringResource(R.string.settings_privacy_policy),
            summary = host.privacyPolicyUrl,
            onClick = host.openPrivacyPolicy,
        )
    }
    item(key = "licenses") {
        SettingsRow(
            title = stringResource(R.string.settings_licenses),
            summary = stringResource(R.string.settings_licenses_summary),
            onClick = { openSubPage(SubPage.Licenses) },
        )
    }
    item(key = "affiliation") {
        SettingsHeading(stringResource(R.string.settings_not_affiliated))
    }
}

/**
 * The license text, one focusable row per paragraph so the remote can scroll through it.
 */
@Composable
private fun LicensesText(text: String) {
    Column(verticalArrangement = Arrangement.spacedBy(6.pt)) {
        text.split("\n\n").filter { it.isNotBlank() }.forEach { paragraph ->
            SettingsRow(
                title = paragraph.trim().replace(Regex("\\s*\n\\s*"), " "),
                onClick = {},
            )
        }
    }
}

@Composable
private fun onOff(value: Boolean): String =
    stringResource(if (value) R.string.settings_on else R.string.settings_off)

@Composable
private fun messageText(message: SettingsMessage): String = when (message) {
    is SettingsMessage.BackupSaved ->
        stringResource(R.string.settings_backup_saved, message.location)

    SettingsMessage.BackupFailed -> stringResource(R.string.settings_backup_failed)

    SettingsMessage.Restored -> stringResource(R.string.settings_restored)

    SettingsMessage.RestoreFailed -> stringResource(R.string.settings_restore_failed)

    SettingsMessage.ResetDone -> stringResource(R.string.settings_reset_done)

    SettingsMessage.PhotoFailed -> stringResource(R.string.settings_photo_failed)

    SettingsMessage.TmdbKeySaved -> stringResource(R.string.settings_tmdb_key_saved)

    SettingsMessage.TmdbKeyUnchecked -> stringResource(R.string.settings_tmdb_key_unchecked)

    SettingsMessage.TmdbKeyRejected -> stringResource(R.string.settings_tmdb_key_rejected)

    SettingsMessage.TmdbKeyRemoved -> stringResource(R.string.settings_tmdb_key_removed)
}

@get:StringRes
private val GlassFrost.label: Int
    get() = when (this) {
        GlassFrost.Light -> R.string.settings_glass_light
        GlassFrost.Standard -> R.string.settings_glass_standard
        GlassFrost.Frosty -> R.string.settings_glass_frosty
        GlassFrost.Solid -> R.string.settings_glass_solid
    }

@get:StringRes
private val WallpaperStyle.label: Int
    get() = when (this) {
        WallpaperStyle.DeepBlue -> R.string.settings_wallpaper_deep_blue
        WallpaperStyle.Aurora -> R.string.settings_wallpaper_aurora
        WallpaperStyle.Sunset -> R.string.settings_wallpaper_sunset
        WallpaperStyle.Graphite -> R.string.settings_wallpaper_graphite
        WallpaperStyle.Photo -> R.string.settings_your_photo
    }

@get:StringRes
private val AvatarStyle.label: Int
    get() = when (this) {
        AvatarStyle.Silhouette -> R.string.settings_avatar_silhouette
        AvatarStyle.Snowflake -> R.string.settings_avatar_snowflake
        AvatarStyle.Star -> R.string.settings_avatar_star
        AvatarStyle.Heart -> R.string.settings_avatar_heart
        AvatarStyle.Moon -> R.string.settings_avatar_moon
        AvatarStyle.Photo -> R.string.settings_your_photo
    }

private val CategoryWidth = 520.pt
private const val BACKGROUND_DIM = 0.35f
