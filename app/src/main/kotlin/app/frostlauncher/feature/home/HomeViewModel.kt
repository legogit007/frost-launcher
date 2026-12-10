package app.frostlauncher.feature.home

import android.annotation.SuppressLint
import android.media.tv.TvContract.WatchNextPrograms
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.frostlauncher.FrostApplication
import app.frostlauncher.data.apps.AppArtwork
import app.frostlauncher.data.apps.AppArtworkRepository
import app.frostlauncher.data.apps.AppLauncher
import app.frostlauncher.data.apps.AppOrderRepository
import app.frostlauncher.data.apps.AppUninstaller
import app.frostlauncher.data.apps.AppsRepository
import app.frostlauncher.data.apps.LaunchableApp
import app.frostlauncher.data.apps.Nuvio
import app.frostlauncher.data.apps.StorePages
import app.frostlauncher.data.apps.arrangeApps
import app.frostlauncher.data.recommendations.RETRY_AFTER_FAILURE_MILLIS
import app.frostlauncher.data.recommendations.Recommendation
import app.frostlauncher.data.recommendations.RecommendationsRepository
import app.frostlauncher.data.settings.AppSort
import app.frostlauncher.data.settings.AvatarStyle
import app.frostlauncher.data.settings.ClockFormat
import app.frostlauncher.data.settings.LauncherSettings
import app.frostlauncher.data.settings.PhotoKind
import app.frostlauncher.data.settings.PhotoStore
import app.frostlauncher.data.settings.SettingsRepository
import app.frostlauncher.data.settings.WallpaperStyle
import app.frostlauncher.data.showdetails.DetailsSource
import app.frostlauncher.data.showdetails.ShowDetails
import app.frostlauncher.data.showdetails.ShowDetailsRepository
import app.frostlauncher.data.showdetails.publishedDetails
import app.frostlauncher.data.showdetails.sameName
import app.frostlauncher.data.showdetails.showQuery
import app.frostlauncher.data.system.HomeButtonStatusRepository
import app.frostlauncher.data.system.SystemActions
import app.frostlauncher.data.watchnext.WatchNextItem
import app.frostlauncher.data.watchnext.WatchNextRepository
import app.frostlauncher.data.watchnext.displayTitle
import java.io.File
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the home screen shows. */
sealed interface HomeUiState {
    data object Loading : HomeUiState

    data class Ready(
        /** In the user's order, or the order being edited. */
        val apps: List<LaunchableApp>,
        /**
         * Shows to resume: the most recent few, in the day's own order ([dailyShuffle]); then
         * today's recommendations, when there are any. Empty when nothing is available.
         */
        val continueWatching: List<ContinueWatchingItem>,
        /** The app being moved in Edit Home Screen, or null when not editing. */
        val editingAppId: String? = null,
        val look: HomeLook = HomeLook(),
    ) : HomeUiState
}

/** The user's choices for how the home screen looks. */
@Immutable
data class HomeLook(
    val wallpaper: WallpaperStyle = WallpaperStyle.DeepBlue,
    val wallpaperPhoto: File? = null,
    val avatar: AvatarStyle = AvatarStyle.Silhouette,
    val avatarPhoto: File? = null,
    val photoVersion: Long = 0,
    val showClock: Boolean = true,
    val clockFormat: ClockFormat = ClockFormat.System,
    val showAppNames: Boolean = true,
    /** False while apps are sorted alphabetically: there is no order to edit. */
    val canEditOrder: Boolean = true,
    /** Move on to the next show in the Featured row by itself while the dock is up. */
    val autoAdvanceFeatured: Boolean = true,
)

/** A show to resume, with the name of the app it plays in. */
data class ContinueWatchingItem(
    val item: WatchNextItem,
    /** Null if the publishing app has no TV launch point (it can still be resumed). */
    val appLabel: String?,
    /** What the Featured row draws; [rememberShowArt] may swap in the show's own art. */
    val art: ShelfArt = item.publishedArt(),
    /** What the full-screen summary says: the app's own words first, then lookups online. */
    val details: ShowDetails = item.publishedDetails(),
    /** Set for a series or movie trending today rather than one being watched. */
    val recommendation: Recommendation? = null,
    /** For a recommendation, the installed Nuvio to open it in, when the user chose that. */
    val nuvioPackage: String? = null,
) {
    /** Select opens this recommendation's page in Nuvio rather than the TV's search. */
    val opensInNuvio: Boolean get() = recommendation != null && nuvioPackage != null
}

/**
 * A recommendation as the Featured row shows it. Its row id is negative, so it never matches a
 * Watch Next row; its art is set by the home screen ([rememberRecommendationArt]).
 */
// The TYPE_ values are compile-time constants copied into the app: safe on Android 7 too.
@SuppressLint("InlinedApi")
internal fun Recommendation.asFeaturedItem(): ContinueWatchingItem {
    val item = WatchNextItem(
        id = -(tmdbId * 2 + if (isMovie) 1 else 0) - 1,
        packageName = "",
        title = title,
        episodeTitle = null,
        seasonNumber = null,
        episodeNumber = null,
        posterUri = null,
        thumbnailUri = null,
        logoUri = null,
        intentUri = null,
        progress = null,
        lastEngagementMillis = 0L,
        shortDescription = overview,
        programType =
            if (isMovie) WatchNextPrograms.TYPE_MOVIE else WatchNextPrograms.TYPE_TV_SERIES,
    )
    return ContinueWatchingItem(
        item = item,
        appLabel = null,
        art = ShelfArt(artworkUri = null, titleArtUri = null),
        details = ShowDetails(summary = overview, year = year, sources = setOf(DetailsSource.Tmdb)),
        recommendation = this,
    )
}

/** Everything the Featured row is made from. */
private data class FeaturedSources(
    val watchNext: List<WatchNextItem>,
    val online: Map<Long, ShowDetails>,
    val day: Long,
    val recommended: List<Recommendation>,
)

/**
 * Up to [HomeViewModel.MAX_RECOMMENDATIONS] of [recommended], leaving out any already among
 * [watching] by name.
 */
private fun picksBesides(
    recommended: List<Recommendation>,
    watching: List<ContinueWatchingItem>,
    nuvioPackage: String?,
): List<ContinueWatchingItem> {
    val names = watching.mapNotNull { displayTitle(it.item.title) }
    return recommended
        .filter { pick -> names.none { sameName(it, pick.title) } }
        .take(HomeViewModel.MAX_RECOMMENDATIONS)
        .map { it.asFeaturedItem().copy(nuvioPackage = nuvioPackage) }
}

/**
 * Arrangement changes not yet reflected by [AppOrderRepository]: the order being edited, and the
 * order just saved (shown until the repository reports it, so the grid never flashes back).
 */
private data class Arrangement(
    val savedOrder: List<String>? = null,
    val editing: EditSession? = null,
)

/** Edit Home Screen: [appId] is being moved; [order] is where everything is now. */
private data class EditSession(val appId: String, val order: List<String>)

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(
    appsRepository: AppsRepository,
    watchNextRepository: WatchNextRepository,
    homeButtonStatusRepository: HomeButtonStatusRepository,
    private val settingsRepository: SettingsRepository,
    private val photoStore: PhotoStore,
    private val systemActions: SystemActions,
    private val appArtworkRepository: AppArtworkRepository,
    private val appLauncher: AppLauncher,
    private val appOrderRepository: AppOrderRepository,
    private val appUninstaller: AppUninstaller,
    private val storePages: StorePages,
    /** Looks shows up online while the user allows it; null never looks anything up. */
    private val showDetailsRepository: ShowDetailsRepository? = null,
    /** Today and each new day, as days since 1970-01-01; the Featured row's order changes daily. */
    epochDays: Flow<Long> = localEpochDays(),
    /** Today's trending series and movies; null never shows any. */
    private val recommendationsRepository: RecommendationsRepository? = null,
) : ViewModel() {

    /** Today, shared by everything that changes daily. */
    private val today = epochDays.shareIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        replay = 1,
    )

    private val arrangement = MutableStateFlow(Arrangement())

    private val settings = settingsRepository.settings

    /** Watch Next, or nothing while the user has Continue watching turned off. */
    private val watchNext = settings
        .map { it.showContinueWatching }
        .distinctUntilChanged()
        .flatMapLatest { show ->
            if (show) watchNextRepository.getWatchNextStream() else flowOf(emptyList())
        }

    /**
     * Details found online for the rows shown, by row id: empty while lookups are off. Rows are
     * looked up one by one, most recent first, and each result shows as soon as it arrives.
     */
    private val onlineDetails: Flow<Map<Long, ShowDetails>> = combine(
        // Only what a lookup reads, so progress or artwork changes don't restart the lookups
        // (and blank the details already found) every time the Watch Next table changes.
        watchNext
            .map { items -> items.take(MAX_CONTINUE_WATCHING).map { it.id to it.showQuery() } }
            .distinctUntilChanged(),
        settings.map { it.lookUpShowDetails }.distinctUntilChanged(),
        showDetailsRepository?.tmdbKey ?: flowOf(null),
    ) { items, lookUp, _ -> items.takeIf { lookUp && showDetailsRepository != null } }
        .flatMapLatest { items ->
            val repository = showDetailsRepository
            if (items == null || repository == null) return@flatMapLatest flowOf(emptyMap())
            flow {
                val found = mutableMapOf<Long, ShowDetails>()
                emit(emptyMap())
                items.forEach { (id, query) ->
                    repository.lookUp(query)?.let { details ->
                        found[id] = details
                        emit(found.toMap())
                    }
                }
            }
        }

    /**
     * Today's recommendations while the user has them on and a TMDB key is set. Picks already
     * fetched today show at once; otherwise none show until they arrive.
     */
    private val recommendations: Flow<List<Recommendation>> = combine(
        // They follow the shows in the Featured row, so they go when that row is off.
        settings.map { it.showRecommendations && it.showContinueWatching }.distinctUntilChanged(),
        showDetailsRepository?.tmdbKey ?: flowOf(null),
        today,
    ) { on, key, day -> day.takeIf { on && key != null } }
        .distinctUntilChanged()
        .flatMapLatest { day ->
            val repository = recommendationsRepository
            if (day == null || repository == null) return@flatMapLatest flowOf(emptyList())
            flow {
                repository.remembered(day)?.let {
                    emit(it)
                    return@flow
                }
                emit(emptyList())
                // TMDB may be unreachable for a while (the TV just started, say): ask again,
                // as often as the repository allows, until the day's picks arrive.
                while (true) {
                    val picks = repository.picks(day, MAX_RECOMMENDATIONS + RECOMMENDATION_SPARES)
                    if (picks.isNotEmpty()) {
                        emit(picks)
                        return@flow
                    }
                    delay(RETRY_AFTER_FAILURE_MILLIS)
                }
            }
        }

    val uiState: StateFlow<HomeUiState> = combine(
        appsRepository.getAppsStream(),
        appOrderRepository.getOrderStream(),
        arrangement,
        combine(watchNext, onlineDetails, today, recommendations, ::FeaturedSources),
        settings,
    ) { apps, storedOrder, arrangement, featured, settings ->
        val (watchNext, online, day, recommended) = featured
        val labels = apps.associate { it.packageName to it.label }
        // Hidden or not, an installed Nuvio can open recommendations.
        val nuvio = Nuvio.installedPackage(labels.keys)
            .takeIf { settings.openPicksInNuvio }
        val visible = apps.filter { it.isLauncherSettings || it.id !in settings.hiddenApps }
        val arranged = when (settings.appSort) {
            AppSort.Custom -> arrangeApps(
                visible,
                arrangement.editing?.order ?: arrangement.savedOrder ?: storedOrder,
            )

            // The repository already sorts by label; arranging only moves the Settings tile last.
            AppSort.Alphabetical -> arrangeApps(visible, saved = null)
        }
        HomeUiState.Ready(
            apps = arranged,
            // The most recent few, shuffled once a day so the Featured row opens on a different
            // show each day.
            continueWatching = dailyShuffle(watchNext.take(MAX_CONTINUE_WATCHING), day) { it.id }
                .map { item ->
                    ContinueWatchingItem(
                        item = item,
                        appLabel = labels[item.packageName],
                        details = item.publishedDetails().orElse(online[item.id]),
                    )
                }
                .let { watching -> watching + picksBesides(recommended, watching, nuvio) },
            editingAppId = arrangement.editing?.appId,
            look = settings.toLook(),
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = HomeUiState.Loading,
    )

    /**
     * Whether the Home button service is on. Starts true so the warning never flashes while the
     * real state loads.
     */
    val isHomeButtonEnabled: StateFlow<Boolean> = homeButtonStatusRepository.isEnabledStream()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = true,
        )

    /**
     * Whether to explain the Home button service and offer to turn it on: while it is off and
     * the user hasn't answered "Not now".
     */
    val showHomeButtonPrompt: StateFlow<Boolean> = combine(
        homeButtonStatusRepository.isEnabledStream(),
        settings,
    ) { enabled, settings -> !enabled && !settings.homeButtonPromptDismissed }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = false,
        )

    /** The user agreed to the disclosure: open the screen where the service is turned on. */
    fun onHomeButtonPromptAgree() {
        systemActions.openHomeButtonSettings()
    }

    fun onHomeButtonPromptNotNow() {
        viewModelScope.launch {
            settingsRepository.update { it.copy(homeButtonPromptDismissed = true) }
        }
    }

    /** Loads artwork per tile, so only tiles that are composed pay for decoding. */
    fun loadArtwork(app: LaunchableApp): Flow<AppArtwork?> = appArtworkRepository.getArtwork(app)

    fun onAppClick(app: LaunchableApp) {
        appLauncher.launch(app)
    }

    /**
     * Resume; or for a recommendation, its page in Nuvio when the user chose that, else the TV's
     * search for it, which lists the apps that have it. Should Nuvio fail to open it (removed a
     * moment ago, say), the search opens instead.
     */
    fun onResumeClick(item: ContinueWatchingItem) {
        val recommendation = item.recommendation
        if (recommendation == null) {
            appLauncher.resume(item.item)
            return
        }
        val nuvio = item.nuvioPackage
        val opened = nuvio != null && appLauncher.openLink(
            nuvio,
            Nuvio.titleLink(recommendation.tmdbId, recommendation.isMovie),
        )
        if (!opened) systemActions.searchFor(recommendation.title)
    }

    /** Edit Home Screen: starts moving [app]. */
    fun startEditing(app: LaunchableApp) {
        val apps = (uiState.value as? HomeUiState.Ready)?.apps ?: return
        arrangement.update { it.copy(editing = EditSession(app.id, apps.map(LaunchableApp::id))) }
    }

    /**
     * Moves the app being edited by [offset] places (±1 across, ±columns down or up). Moving
     * down from a row into a shorter last row lands on its last place; moving past the first or
     * last place, or below the last row, does nothing.
     *
     * @return the app's new index, or null if it didn't move.
     */
    fun moveEditing(offset: Int, columns: Int): Int? {
        val session = arrangement.value.editing ?: return null
        val order = session.order
        val from = order.indexOf(session.appId)
        if (from < 0) return null
        var to = from + offset
        val intoLastRow = to / columns == order.lastIndex / columns
        if (to > order.lastIndex && offset >= columns && intoLastRow) {
            to = order.lastIndex
        }
        if (to !in order.indices || to == from) return null
        val moved = order.toMutableList().apply { add(to, removeAt(from)) }
        arrangement.update { it.copy(editing = session.copy(order = moved)) }
        return to
    }

    /** Keeps the new arrangement and leaves Edit Home Screen. */
    fun saveEditing() {
        val session = arrangement.value.editing ?: return
        arrangement.update { Arrangement(savedOrder = session.order) }
        viewModelScope.launch { appOrderRepository.saveOrder(session.order) }
    }

    /** Puts the app back where it was and leaves Edit Home Screen. */
    fun cancelEditing() {
        arrangement.update { it.copy(editing = null) }
    }

    /** Hide App: takes [app] off the home screen; Settings › Apps brings it back. */
    fun onHideApp(app: LaunchableApp) {
        if (app.isLauncherSettings) return
        viewModelScope.launch {
            settingsRepository.update { it.copy(hiddenApps = it.hiddenApps + app.id) }
        }
    }

    private fun LauncherSettings.toLook() = HomeLook(
        wallpaper = wallpaper,
        wallpaperPhoto = photoStore.file(PhotoKind.Wallpaper).takeIf {
            wallpaper == WallpaperStyle.Photo
        },
        avatar = avatar,
        avatarPhoto = photoStore.file(PhotoKind.Avatar).takeIf { avatar == AvatarStyle.Photo },
        photoVersion = photoVersion,
        showClock = showClock,
        clockFormat = clockFormat,
        showAppNames = showAppNames,
        canEditOrder = appSort == AppSort.Custom,
        autoAdvanceFeatured = autoAdvanceFeatured,
    )

    /** Delete App: Android asks the user to confirm; the grid updates once it's gone. */
    fun onDeleteApp(app: LaunchableApp) {
        if (app.isRemovable) appUninstaller.uninstall(app)
    }

    /** Open in Play Store: the app's page, where Play shows Update when one is available. */
    fun onOpenInStore(app: LaunchableApp) {
        if (app.hasStorePage) storePages.open(app)
    }

    companion object {
        private const val STOP_TIMEOUT_MILLIS = 5_000L

        /** The Featured row shows a handful of items, not a whole history. */
        private const val MAX_CONTINUE_WATCHING = 8

        /** Recommendations after Continue watching. */
        const val MAX_RECOMMENDATIONS = 4

        /** Fetched beyond [MAX_RECOMMENDATIONS], in case some are already being watched. */
        private const val RECOMMENDATION_SPARES = 2

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as FrostApplication).container
                HomeViewModel(
                    appsRepository = container.appsRepository,
                    watchNextRepository = container.watchNextRepository,
                    homeButtonStatusRepository = container.homeButtonStatusRepository,
                    settingsRepository = container.settingsRepository,
                    photoStore = container.photoStore,
                    systemActions = container.systemActions,
                    appArtworkRepository = container.appArtworkRepository,
                    appLauncher = container.appLauncher,
                    appOrderRepository = container.appOrderRepository,
                    appUninstaller = container.appUninstaller,
                    storePages = container.storePages,
                    showDetailsRepository = container.showDetailsRepository,
                    recommendationsRepository = container.recommendationsRepository,
                )
            }
        }
    }
}
