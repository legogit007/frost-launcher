package app.frostlauncher.feature.home

import app.frostlauncher.R
import app.frostlauncher.data.apps.AppArtwork
import app.frostlauncher.data.apps.AppArtworkRepository
import app.frostlauncher.data.apps.AppLauncher
import app.frostlauncher.data.apps.AppOrderRepository
import app.frostlauncher.data.apps.AppStore
import app.frostlauncher.data.apps.AppUninstaller
import app.frostlauncher.data.apps.AppsRepository
import app.frostlauncher.data.apps.LaunchableApp
import app.frostlauncher.data.apps.Nuvio
import app.frostlauncher.data.apps.StorePages
import app.frostlauncher.data.recommendations.RETRY_AFTER_FAILURE_MILLIS
import app.frostlauncher.data.recommendations.Recommendation
import app.frostlauncher.data.recommendations.RecommendationsRepository
import app.frostlauncher.data.settings.AppSort
import app.frostlauncher.data.showdetails.KeyCheck
import app.frostlauncher.data.showdetails.ShowDetails
import app.frostlauncher.data.showdetails.ShowDetailsRepository
import app.frostlauncher.data.showdetails.ShowQuery
import app.frostlauncher.data.system.HomeButtonStatusRepository
import app.frostlauncher.data.system.SystemActions
import app.frostlauncher.data.watchnext.WatchNextItem
import app.frostlauncher.data.watchnext.WatchNextRepository
import app.frostlauncher.testing.FakePhotoStore
import app.frostlauncher.testing.FakeSettingsRepository
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {

    private val appsRepository = FakeAppsRepository()
    private val watchNextRepository = FakeWatchNextRepository()
    private val appLauncher = FakeAppLauncher()
    private val homeButtonStatusRepository = FakeHomeButtonStatusRepository()
    private val appOrderRepository = FakeAppOrderRepository()
    private val appUninstaller = FakeAppUninstaller()
    private val storePages = FakeStorePages()
    private val settingsRepository = FakeSettingsRepository()
    private val systemActions = FakeHomeSystemActions()
    private val days = MutableStateFlow(TEST_DAY)
    private lateinit var viewModel: HomeViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        viewModel = HomeViewModel(
            appsRepository = appsRepository,
            watchNextRepository = watchNextRepository,
            homeButtonStatusRepository = homeButtonStatusRepository,
            appArtworkRepository = FakeAppArtworkRepository(),
            appLauncher = appLauncher,
            appOrderRepository = appOrderRepository,
            appUninstaller = appUninstaller,
            storePages = storePages,
            settingsRepository = settingsRepository,
            photoStore = FakePhotoStore(),
            systemActions = systemActions,
            epochDays = days,
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun uiState_isLoadingBeforeAppsArrive() = runTest {
        collectUiState()

        assertThat(viewModel.uiState.value).isEqualTo(HomeUiState.Loading)
    }

    @Test
    fun uiState_showsAppsFromRepository() = runTest {
        collectUiState()

        appsRepository.emit(listOf(nimbus, yarrow))

        assertThat(viewModel.uiState.value)
            .isEqualTo(HomeUiState.Ready(listOf(nimbus, yarrow), continueWatching = emptyList()))
    }

    @Test
    fun uiState_followsPackageChanges() = runTest {
        collectUiState()

        appsRepository.emit(listOf(nimbus, yarrow))
        appsRepository.emit(listOf(yarrow))

        assertThat((viewModel.uiState.value as HomeUiState.Ready).apps).containsExactly(yarrow)
    }

    @Test
    fun hiddenApps_areLeftOffTheHomeScreen() = runTest {
        collectUiState()
        settingsRepository.update { it.copy(hiddenApps = setOf(nimbus.id)) }

        appsRepository.emit(listOf(nimbus, yarrow))

        assertThat((viewModel.uiState.value as HomeUiState.Ready).apps).containsExactly(yarrow)
    }

    @Test
    fun hideApp_hidesItAndKeepsTheLauncherSettingsTile() = runTest {
        collectUiState()
        val settingsTile = LaunchableApp(
            packageName = "app.frostlauncher",
            activityName = "Settings",
            label = "Frost Settings",
            isRemovable = false,
            isLauncherSettings = true,
        )
        appsRepository.emit(listOf(nimbus, settingsTile))

        viewModel.onHideApp(nimbus)
        viewModel.onHideApp(settingsTile)

        assertThat((viewModel.uiState.value as HomeUiState.Ready).apps)
            .containsExactly(settingsTile)
    }

    @Test
    fun alphabeticalOrder_ignoresTheSavedOrderAndDisablesEditing() = runTest {
        collectUiState()
        appOrderRepository.order.value = listOf(yarrow.id, nimbus.id)
        settingsRepository.update { it.copy(appSort = AppSort.Alphabetical) }

        appsRepository.emit(listOf(nimbus, yarrow))

        val ready = viewModel.uiState.value as HomeUiState.Ready
        assertThat(ready.apps).containsExactly(nimbus, yarrow).inOrder()
        assertThat(ready.look.canEditOrder).isFalse()
    }

    @Test
    fun continueWatchingOff_showsNothingInTheFeaturedRow() = runTest {
        collectUiState()
        watchNextRepository.items.value = listOf(show(id = 1, packageName = nimbus.packageName))
        settingsRepository.update { it.copy(showContinueWatching = false) }

        appsRepository.emit(listOf(nimbus))

        assertThat((viewModel.uiState.value as HomeUiState.Ready).continueWatching).isEmpty()
    }

    @Test
    fun homeButtonPrompt_showsWhileTheServiceIsOffUntilNotNow() = runTest {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.showHomeButtonPrompt.collect {}
        }
        assertThat(viewModel.showHomeButtonPrompt.value).isFalse()

        homeButtonStatusRepository.isEnabled.value = false
        assertThat(viewModel.showHomeButtonPrompt.value).isTrue()

        viewModel.onHomeButtonPromptAgree()
        assertThat(systemActions.openedHomeButtonSettings).isEqualTo(1)

        viewModel.onHomeButtonPromptNotNow()
        assertThat(viewModel.showHomeButtonPrompt.value).isFalse()
        assertThat(settingsRepository.settings.value.homeButtonPromptDismissed).isTrue()
    }

    @Test
    fun continueWatching_namesTheAppEachShowPlaysIn() = runTest {
        collectUiState()
        watchNextRepository.items.value = listOf(show(id = 1, packageName = nimbus.packageName))

        appsRepository.emit(listOf(nimbus, yarrow))

        val continueWatching = (viewModel.uiState.value as HomeUiState.Ready).continueWatching
        assertThat(continueWatching.single().appLabel).isEqualTo("Nimbus")
    }

    @Test
    fun continueWatching_keepsTheMostRecentEight() = runTest {
        collectUiState()
        watchNextRepository.items.value = List(12) { show(id = it.toLong(), "com.example") }

        appsRepository.emit(listOf(nimbus))

        val continueWatching = (viewModel.uiState.value as HomeUiState.Ready).continueWatching
        assertThat(continueWatching.map { it.item.id }).containsExactlyElementsIn(0L..7L)
    }

    @Test
    fun continueWatching_takesTheDaysOrder_andANewOneTheNextDay() = runTest {
        collectUiState()
        appsRepository.emit(listOf(nimbus))
        watchNextRepository.items.value = List(8) { show(id = it.toLong(), "com.example") }
        val today = ready().continueWatching.map { it.item.id }
        assertThat(today).isEqualTo(dailyShuffle((0L..7L).toList(), TEST_DAY) { it })

        // An app updating its row (same row, new progress) leaves the order alone.
        watchNextRepository.items.value = List(8) {
            show(id = it.toLong(), "com.example").copy(progress = 0.5f)
        }
        assertThat(ready().continueWatching.map { it.item.id }).isEqualTo(today)

        days.value = TEST_DAY + 1
        val tomorrow = ready().continueWatching.map { it.item.id }
        assertThat(tomorrow).containsExactlyElementsIn(today)
        assertThat(tomorrow).isNotEqualTo(today)
    }

    @Test
    fun onAppClick_launchesThatApp() {
        viewModel.onAppClick(yarrow)

        assertThat(appLauncher.launched).containsExactly(yarrow)
    }

    @Test
    fun onResumeClick_resumesThatShow() {
        val item = show(id = 3, packageName = nimbus.packageName)

        viewModel.onResumeClick(ContinueWatchingItem(item, appLabel = "Nimbus"))

        assertThat(appLauncher.resumed).containsExactly(item)
    }

    @Test
    fun isHomeButtonEnabled_assumesOnUntilKnown() {
        assertThat(viewModel.isHomeButtonEnabled.value).isTrue()
    }

    @Test
    fun isHomeButtonEnabled_followsTheService() = runTest {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.isHomeButtonEnabled.collect {}
        }

        homeButtonStatusRepository.isEnabled.value = false
        assertThat(viewModel.isHomeButtonEnabled.value).isFalse()

        homeButtonStatusRepository.isEnabled.value = true
        assertThat(viewModel.isHomeButtonEnabled.value).isTrue()
    }

    @Test
    fun uiState_followsTheSavedOrder() = runTest {
        collectUiState()
        appOrderRepository.order.value = listOf(yarrow.id, nimbus.id)

        appsRepository.emit(listOf(nimbus, yarrow))

        assertThat(apps()).containsExactly(yarrow, nimbus).inOrder()
    }

    @Test
    fun editing_movesTheHeldAppAndSaves() = runTest {
        collectUiState()
        appsRepository.emit(listOf(nimbus, pebble, yarrow))

        viewModel.startEditing(nimbus)
        assertThat(ready().editingAppId).isEqualTo(nimbus.id)
        assertThat(viewModel.moveEditing(offset = 1, columns = 6)).isEqualTo(1)
        assertThat(apps()).containsExactly(pebble, nimbus, yarrow).inOrder()

        viewModel.saveEditing()

        assertThat(ready().editingAppId).isNull()
        assertThat(apps()).containsExactly(pebble, nimbus, yarrow).inOrder()
        assertThat(appOrderRepository.order.value)
            .containsExactly(pebble.id, nimbus.id, yarrow.id).inOrder()
    }

    @Test
    fun editing_cancelPutsTheAppBack() = runTest {
        collectUiState()
        appsRepository.emit(listOf(nimbus, pebble, yarrow))

        viewModel.startEditing(nimbus)
        viewModel.moveEditing(offset = 1, columns = 6)
        viewModel.cancelEditing()

        assertThat(apps()).containsExactly(nimbus, pebble, yarrow).inOrder()
        assertThat(appOrderRepository.order.value).isNull()
    }

    @Test
    fun editing_doesNotMovePastTheEnds() = runTest {
        collectUiState()
        appsRepository.emit(listOf(nimbus, pebble, yarrow))

        viewModel.startEditing(nimbus)

        assertThat(viewModel.moveEditing(offset = -1, columns = 6)).isNull()
        assertThat(viewModel.moveEditing(offset = -6, columns = 6)).isNull()
        assertThat(viewModel.moveEditing(offset = 6, columns = 6)).isNull()
        assertThat(apps()).containsExactly(nimbus, pebble, yarrow).inOrder()
    }

    @Test
    fun editing_downIntoAShorterLastRow_landsAtItsEnd() = runTest {
        collectUiState()
        val eight = List(8) { LaunchableApp("pkg$it", "Main", "App $it") }
        appsRepository.emit(eight)

        viewModel.startEditing(eight[5])

        // Below index 5 would be index 11; the second row ends at index 7.
        assertThat(viewModel.moveEditing(offset = 6, columns = 6)).isEqualTo(7)
        assertThat(apps().last()).isEqualTo(eight[5])
    }

    @Test
    fun lookupsOff_neverAskOnline_butUseTheAppsOwnWords() = runTest {
        val online = FakeShowDetailsRepository()
        viewModel = viewModelWith(online)
        collectUiState()
        appsRepository.emit(listOf(nimbus))

        watchNextRepository.items.value = listOf(
            show(1, nimbus.packageName).copy(shortDescription = "From the app."),
        )

        assertThat(online.asked).isEmpty()
        assertThat(ready().continueWatching.single().details.summary).isEqualTo("From the app.")
    }

    @Test
    fun lookupsOn_fillGapsFromOnline_keepingTheAppsOwnWords() = runTest {
        val online = FakeShowDetailsRepository(
            answer = ShowDetails(summary = "From TVmaze.", cast = listOf("A")),
        )
        viewModel = viewModelWith(online)
        settingsRepository.update { it.copy(lookUpShowDetails = true) }
        collectUiState()
        appsRepository.emit(listOf(nimbus))

        watchNextRepository.items.value = listOf(
            show(1, nimbus.packageName).copy(shortDescription = "From the app."),
            show(2, nimbus.packageName),
        )

        val shown = ready().continueWatching
        val first = shown.single { it.item.id == 1L }
        val second = shown.single { it.item.id == 2L }
        assertThat(first.details.summary).isEqualTo("From the app.")
        assertThat(first.details.cast).containsExactly("A")
        assertThat(second.details.summary).isEqualTo("From TVmaze.")
        assertThat(online.asked.map { it.name }).containsExactly("Show 1", "Show 2")

        // Turned off again: nothing more is asked, and online details go.
        settingsRepository.update { it.copy(lookUpShowDetails = false) }
        watchNextRepository.items.value = listOf(show(3, nimbus.packageName))
        assertThat(online.asked).hasSize(2)
        assertThat(ready().continueWatching.single().details.summary).isNull()
    }

    @Test
    fun recommendations_followTheShows_fourAtMost_leavingOutOnesBeingWatched() = runTest {
        val online = FakeShowDetailsRepository().apply { tmdbKey.value = "key" }
        val picks = FakeRecommendationsRepository(
            listOf("Show 1", "Pick A", "Pick B", "Pick C", "Pick D", "Pick E").mapIndexed(::pick),
        )
        viewModel = viewModelWith(online, picks)
        collectUiState()
        appsRepository.emit(listOf(nimbus))

        watchNextRepository.items.value = listOf(show(1, nimbus.packageName))

        val shown = ready().continueWatching
        assertThat(shown.map { it.item.title })
            .containsExactly("Show 1", "Pick A", "Pick B", "Pick C", "Pick D").inOrder()
        val first = shown[1]
        assertThat(first.recommendation?.title).isEqualTo("Pick A")
        assertThat(first.item.id).isLessThan(0L)
        assertThat(first.details.summary).isEqualTo("About Pick A.")
        assertThat(shown.map { it.item.id }.toSet()).hasSize(shown.size)
        // Looked up online only for shows being watched, never for picks.
        assertThat(online.asked).isEmpty()
        assertThat(picks.asked).containsExactly(TEST_DAY)
    }

    @Test
    fun recommendations_needTheSettingAndAKey_andComeAgainEachDay() = runTest {
        val online = FakeShowDetailsRepository()
        val picks = FakeRecommendationsRepository(listOf(pick(0, "Pick A")))
        viewModel = viewModelWith(online, picks)
        collectUiState()
        appsRepository.emit(listOf(nimbus))

        // No key: nothing asked, nothing shown.
        assertThat(ready().continueWatching).isEmpty()
        assertThat(picks.asked).isEmpty()

        online.tmdbKey.value = "key"
        assertThat(ready().continueWatching.single().item.title).isEqualTo("Pick A")

        days.value = TEST_DAY + 1
        assertThat(picks.asked).containsExactly(TEST_DAY, TEST_DAY + 1).inOrder()

        settingsRepository.update { it.copy(showRecommendations = false) }
        assertThat(ready().continueWatching).isEmpty()
        assertThat(picks.asked).hasSize(2)

        // Continue watching off takes the whole row away, recommendations too.
        settingsRepository.update {
            it.copy(showRecommendations = true, showContinueWatching = false)
        }
        assertThat(ready().continueWatching).isEmpty()
        assertThat(picks.asked).hasSize(2)
    }

    @Test
    fun recommendations_whenTmdbCantBeReached_askAgainLater() = runTest {
        val online = FakeShowDetailsRepository()
        online.tmdbKey.value = "key"
        val picks = FakeRecommendationsRepository(listOf(pick(0, "Pick A")), failures = 1)
        viewModel = viewModelWith(online, picks)
        collectUiState()
        appsRepository.emit(listOf(nimbus))

        assertThat(ready().continueWatching).isEmpty()
        assertThat(picks.asked).hasSize(1)

        advanceTimeBy(RETRY_AFTER_FAILURE_MILLIS + 1)
        assertThat(picks.asked).hasSize(2)
        assertThat(ready().continueWatching.single().item.title).isEqualTo("Pick A")
    }

    @Test
    fun recommendations_rememberedToday_showWithoutAsking() = runTest {
        val online = FakeShowDetailsRepository().apply { tmdbKey.value = "key" }
        val picks = FakeRecommendationsRepository(listOf(pick(0, "Pick A")), remembers = true)
        viewModel = viewModelWith(online, picks)
        collectUiState()
        appsRepository.emit(listOf(nimbus))

        assertThat(ready().continueWatching.single().item.title).isEqualTo("Pick A")
        assertThat(picks.asked).isEmpty()
    }

    @Test
    fun onResumeClick_searchesForARecommendation_andResumesAShow() = runTest {
        val online = FakeShowDetailsRepository().apply { tmdbKey.value = "key" }
        viewModel = viewModelWith(online, FakeRecommendationsRepository(listOf(pick(0, "Pick A"))))
        collectUiState()
        appsRepository.emit(listOf(nimbus))
        watchNextRepository.items.value = listOf(show(1, nimbus.packageName))
        val (watching, recommended) = ready().continueWatching

        viewModel.onResumeClick(recommended)
        viewModel.onResumeClick(watching)

        assertThat(systemActions.searches).containsExactly("Pick A")
        assertThat(appLauncher.resumed).containsExactly(watching.item)
    }

    @Test
    fun recommendations_openInNuvio_onlyWhenChosenAndInstalled() = runTest {
        val online = FakeShowDetailsRepository().apply { tmdbKey.value = "key" }
        // pick(0) is a series, pick(1) a movie.
        val picks = listOf(pick(0, "Pick A"), pick(1, "Pick B"))
        viewModel = viewModelWith(online, FakeRecommendationsRepository(picks))
        collectUiState()
        appsRepository.emit(listOf(nimbus, nuvio))

        // Off by default: the TV's search, as before.
        assertThat(ready().continueWatching.none { it.opensInNuvio }).isTrue()

        settingsRepository.update { it.copy(openPicksInNuvio = true) }
        val (series, movie) = ready().continueWatching
        assertThat(series.opensInNuvio).isTrue()
        assertThat(resumeButtonOf(series).label).isEqualTo(R.string.featured_watch_in_nuvio)
        viewModel.onResumeClick(series)
        viewModel.onResumeClick(movie)
        assertThat(appLauncher.links).containsExactly(
            nuvio.packageName to "nuvio://tmdb/tv/100",
            nuvio.packageName to "nuvio://tmdb/movie/101",
        ).inOrder()
        assertThat(systemActions.searches).isEmpty()

        // Hidden from the home screen, it's still installed and still opens them.
        settingsRepository.update { it.copy(hiddenApps = setOf(nuvio.id)) }
        assertThat(ready().continueWatching.all { it.opensInNuvio }).isTrue()

        // Uninstalled: back to the search, with the setting kept for when it returns.
        appsRepository.emit(listOf(nimbus))
        val searched = ready().continueWatching.first()
        assertThat(searched.opensInNuvio).isFalse()
        assertThat(resumeButtonOf(searched).label).isEqualTo(R.string.featured_search)
        viewModel.onResumeClick(searched)
        assertThat(systemActions.searches).containsExactly("Pick A")
        assertThat(settingsRepository.settings.value.openPicksInNuvio).isTrue()
    }

    @Test
    fun recommendations_searchTheTv_whenNuvioCantOpenThem() = runTest {
        val online = FakeShowDetailsRepository().apply { tmdbKey.value = "key" }
        viewModel = viewModelWith(online, FakeRecommendationsRepository(listOf(pick(0, "Pick A"))))
        collectUiState()
        appsRepository.emit(listOf(nuvio))
        settingsRepository.update { it.copy(openPicksInNuvio = true) }
        appLauncher.opensLinks = false

        viewModel.onResumeClick(ready().continueWatching.single())

        assertThat(appLauncher.links).hasSize(1)
        assertThat(systemActions.searches).containsExactly("Pick A")
    }

    @Test
    fun opensInNuvio_neverForAShowBeingWatched() {
        val watching = ContinueWatchingItem(
            item = show(1, nimbus.packageName),
            appLabel = "Nimbus",
            nuvioPackage = "com.example.player",
        )

        assertThat(watching.opensInNuvio).isFalse()
        assertThat(resumeButtonOf(watching).label).isEqualTo(R.string.featured_resume)
    }

    private fun viewModelWith(
        online: ShowDetailsRepository,
        recommendations: RecommendationsRepository? = null,
    ) = HomeViewModel(
        appsRepository = appsRepository,
        watchNextRepository = watchNextRepository,
        homeButtonStatusRepository = homeButtonStatusRepository,
        appArtworkRepository = FakeAppArtworkRepository(),
        appLauncher = appLauncher,
        appOrderRepository = appOrderRepository,
        appUninstaller = appUninstaller,
        storePages = storePages,
        settingsRepository = settingsRepository,
        photoStore = FakePhotoStore(),
        systemActions = systemActions,
        showDetailsRepository = online,
        epochDays = days,
        recommendationsRepository = recommendations,
    )

    @Test
    fun onDeleteApp_uninstallsRemovableAppsOnly() {
        val system =
            LaunchableApp("com.android.tv.settings", "Settings", "Settings", isRemovable = false)

        viewModel.onDeleteApp(nimbus)
        viewModel.onDeleteApp(system)

        assertThat(appUninstaller.uninstalled).containsExactly(nimbus)
    }

    @Test
    fun onOpenInStore_opensOnlyAppsWithAStorePage() {
        val fromStore = nimbus.copy(store = AppStore.GooglePlay)
        val sideloaded = nimbus.copy(packageName = "com.example.sideloaded")

        viewModel.onOpenInStore(fromStore)
        viewModel.onOpenInStore(sideloaded)

        assertThat(storePages.opened).containsExactly(fromStore)
    }

    private fun ready() = viewModel.uiState.value as HomeUiState.Ready

    private fun apps() = ready().apps

    /** Keeps the WhileSubscribed state flow active for the duration of the test. */
    private fun TestScope.collectUiState() {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect {}
        }
    }

    private companion object {
        /** A fixed day, so the Featured row's daily order is the same on every run. */
        const val TEST_DAY = 20_000L

        val nimbus = LaunchableApp("com.example.nimbus", "com.example.nimbus.Main", "Nimbus")
        val yarrow = LaunchableApp("com.example.yarrow", "Main", "Yarrow")
        val pebble = LaunchableApp("com.example.pebble", "Main", "Pebble")
        val nuvio = LaunchableApp(Nuvio.packages.first(), "Main", "Nuvio")

        fun pick(index: Int, title: String) = Recommendation(
            tmdbId = 100L + index,
            isMovie = index % 2 == 1,
            title = title,
            overview = "About $title.",
            year = 2026,
            backdropUrl = "https://images.example.test/$index.jpg",
            logoUrl = null,
        )

        fun show(id: Long, packageName: String) = WatchNextItem(
            id = id,
            packageName = packageName,
            title = "Show $id",
            episodeTitle = null,
            seasonNumber = null,
            episodeNumber = null,
            posterUri = null,
            thumbnailUri = null,
            logoUri = null,
            intentUri = null,
            progress = null,
            lastEngagementMillis = 0L,
        )
    }
}

private class FakeAppsRepository : AppsRepository {
    private val apps = MutableSharedFlow<List<LaunchableApp>>()

    suspend fun emit(value: List<LaunchableApp>) = apps.emit(value)

    override fun getAppsStream(): Flow<List<LaunchableApp>> = apps
}

private class FakeWatchNextRepository : WatchNextRepository {
    val items = MutableStateFlow<List<WatchNextItem>>(emptyList())

    override fun getWatchNextStream(): Flow<List<WatchNextItem>> = items

    override fun hasAccess(): Boolean = true

    override fun onAccessChanged() = Unit

    override val accessPermission: String = "permission"
}

private class FakeShowDetailsRepository(private val answer: ShowDetails? = null) :
    ShowDetailsRepository {
    val asked = mutableListOf<ShowQuery>()
    override val tmdbKey = MutableStateFlow<String?>(null)
    override suspend fun setTmdbKey(key: String?) {
        tmdbKey.value = key
    }

    override suspend fun checkTmdbKey(key: String) = KeyCheck.Valid

    override suspend fun lookUp(query: ShowQuery): ShowDetails? {
        asked += query
        return answer
    }
}

private class FakeRecommendationsRepository(
    private val picks: List<Recommendation>,
    private val remembers: Boolean = false,
    /** How many times to answer nothing first, as when TMDB can't be reached. */
    private var failures: Int = 0,
) : RecommendationsRepository {
    /** The days asked about online. */
    val asked = mutableListOf<Long>()

    override fun remembered(day: Long) = picks.takeIf { remembers }

    override suspend fun picks(day: Long, count: Int): List<Recommendation> {
        asked += day
        if (failures > 0) {
            failures--
            return emptyList()
        }
        return picks.take(count)
    }
}

private class FakeAppArtworkRepository : AppArtworkRepository {
    override fun getArtwork(app: LaunchableApp): Flow<AppArtwork?> = flowOf(null)
}

private class FakeAppLauncher : AppLauncher {
    val launched = mutableListOf<LaunchableApp>()
    val resumed = mutableListOf<WatchNextItem>()

    override fun launch(app: LaunchableApp) {
        launched += app
    }

    override fun resume(item: WatchNextItem) {
        resumed += item
    }

    val links = mutableListOf<Pair<String, String>>()

    /** Whether [openLink] succeeds. */
    var opensLinks = true

    override fun openLink(packageName: String, link: String): Boolean {
        links += packageName to link
        return opensLinks
    }
}

private class FakeHomeButtonStatusRepository : HomeButtonStatusRepository {
    val isEnabled = MutableStateFlow(true)

    override fun isEnabledStream(): Flow<Boolean> = isEnabled
}

private class FakeAppOrderRepository : AppOrderRepository {
    val order = MutableStateFlow<List<String>?>(null)

    override fun getOrderStream(): Flow<List<String>?> = order

    override suspend fun saveOrder(appIds: List<String>) {
        order.value = appIds
    }

    override suspend fun clearOrder() {
        order.value = null
    }
}

private class FakeHomeSystemActions : SystemActions {
    var openedHomeButtonSettings = 0

    override fun sleep() = Unit
    override fun openSettings() = Unit
    override fun openNetworkSettings() = Unit
    override fun openSoundSettings() = Unit
    override fun openAccessibilitySettings() = Unit
    override fun openBluetoothPairing() = Unit
    override fun openSearch() = Unit
    override fun openGoogleHome() = Unit
    val searches = mutableListOf<String>()

    override fun searchFor(query: String) {
        searches += query
    }

    override fun openHomeButtonSettings() {
        openedHomeButtonSettings++
    }
}

private class FakeStorePages : StorePages {
    val opened = mutableListOf<LaunchableApp>()

    override val storePackageName = "com.example.store"

    override fun isAvailable() = true

    override fun open(app: LaunchableApp) {
        opened += app
    }
}

private class FakeAppUninstaller : AppUninstaller {
    val uninstalled = mutableListOf<LaunchableApp>()

    override fun uninstall(app: LaunchableApp) {
        uninstalled += app
    }
}
