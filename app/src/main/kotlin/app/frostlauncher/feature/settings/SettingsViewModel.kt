package app.frostlauncher.feature.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.frostlauncher.FrostApplication
import app.frostlauncher.data.apps.AppOrderRepository
import app.frostlauncher.data.apps.AppsRepository
import app.frostlauncher.data.apps.LaunchableApp
import app.frostlauncher.data.apps.Nuvio
import app.frostlauncher.data.settings.AvatarStyle
import app.frostlauncher.data.settings.BackupFile
import app.frostlauncher.data.settings.BackupStore
import app.frostlauncher.data.settings.LauncherSettings
import app.frostlauncher.data.settings.PhotoKind
import app.frostlauncher.data.settings.PhotoStore
import app.frostlauncher.data.settings.SettingsCodec
import app.frostlauncher.data.settings.SettingsRepository
import app.frostlauncher.data.settings.WallpaperStyle
import app.frostlauncher.data.showdetails.KeyCheck
import app.frostlauncher.data.showdetails.ShowDetailsRepository
import app.frostlauncher.data.system.HomeButtonStatusRepository
import app.frostlauncher.data.system.SystemActions
import app.frostlauncher.data.watchnext.WatchNextRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Something to tell the user after an action, shown for a few seconds. */
sealed interface SettingsMessage {
    data class BackupSaved(val location: String) : SettingsMessage
    data object BackupFailed : SettingsMessage
    data object Restored : SettingsMessage
    data object RestoreFailed : SettingsMessage
    data object ResetDone : SettingsMessage
    data object PhotoFailed : SettingsMessage
    data object TmdbKeySaved : SettingsMessage

    /** TMDB couldn't be reached, so the key was saved without being checked. */
    data object TmdbKeyUnchecked : SettingsMessage
    data object TmdbKeyRejected : SettingsMessage
    data object TmdbKeyRemoved : SettingsMessage
}

/** What the Settings screen shows. */
data class SettingsUiState(
    val settings: LauncherSettings = LauncherSettings(),
    /** Every app the user can hide, by label; the Settings tile itself isn't one. */
    val apps: List<LaunchableApp> = emptyList(),
    val isHomeButtonEnabled: Boolean = true,
    val hasContinueWatchingAccess: Boolean = false,
    /** Whether this TV keeps a Watch Next list (Android 8+ with the system's TV provider). */
    val isContinueWatchingAvailable: Boolean = true,
    val backups: List<BackupFile> = emptyList(),
    val message: SettingsMessage? = null,
    /** Whether the user has entered a TMDB key for show details. */
    val hasTmdbKey: Boolean = false,
    /** True while a TMDB key is being checked. */
    val isCheckingTmdbKey: Boolean = false,
    /** Whether Nuvio is installed, so recommendations can open in it. */
    val isNuvioInstalled: Boolean = false,
)

class SettingsViewModel(
    appsRepository: AppsRepository,
    homeButtonStatusRepository: HomeButtonStatusRepository,
    private val settingsRepository: SettingsRepository,
    private val appOrderRepository: AppOrderRepository,
    private val photoStore: PhotoStore,
    private val backupStore: BackupStore,
    private val watchNextRepository: WatchNextRepository,
    private val systemActions: SystemActions,
    private val showDetailsRepository: ShowDetailsRepository,
) : ViewModel() {

    private val access = MutableStateFlow(watchNextRepository.hasAccess())
    private val backups = MutableStateFlow<List<BackupFile>>(emptyList())
    private val message = MutableStateFlow<SettingsMessage?>(null)
    private var messageTimeout: Job? = null
    private val checkingKey = MutableStateFlow(false)

    val uiState: StateFlow<SettingsUiState> = combine(
        settingsRepository.settings,
        appsRepository.getAppsStream(),
        homeButtonStatusRepository.isEnabledStream(),
        combine(access, backups, message, ::Triple),
        combine(showDetailsRepository.tmdbKey, checkingKey) { key, checking ->
            (key != null) to checking
        },
    ) { settings, apps, homeButton, (hasAccess, backupFiles, currentMessage), (hasKey, checking) ->
        SettingsUiState(
            settings = settings,
            apps = apps.filterNot { it.isLauncherSettings },
            isHomeButtonEnabled = homeButton,
            hasContinueWatchingAccess = hasAccess,
            isContinueWatchingAvailable = watchNextRepository.isAvailable,
            backups = backupFiles,
            message = currentMessage,
            hasTmdbKey = hasKey,
            isCheckingTmdbKey = checking,
            isNuvioInstalled = Nuvio.installedPackage(apps.map { it.packageName }) != null,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = SettingsUiState(settings = settingsRepository.settings.value),
    )

    init {
        refreshBackups()
    }

    /** Changes one or more settings. */
    fun update(transform: (LauncherSettings) -> LauncherSettings) {
        viewModelScope.launch { settingsRepository.update(transform) }
    }

    fun setHidden(app: LaunchableApp, hidden: Boolean) = update {
        it.copy(hiddenApps = if (hidden) it.hiddenApps + app.id else it.hiddenApps - app.id)
    }

    /** Checks again whether Continue watching may be read, e.g. after the permission prompt. */
    fun refreshAccess() {
        access.value = watchNextRepository.hasAccess()
        watchNextRepository.onAccessChanged()
    }

    val continueWatchingPermission: String get() = watchNextRepository.accessPermission

    fun onHomeButtonAgree() = systemActions.openHomeButtonSettings()

    /** A photo came back from the picker (or null if the user backed out). */
    fun onPhotoPicked(kind: PhotoKind, uri: Uri?) {
        if (uri == null) return
        viewModelScope.launch {
            if (!photoStore.save(kind, uri)) {
                show(SettingsMessage.PhotoFailed)
                return@launch
            }
            settingsRepository.update {
                when (kind) {
                    PhotoKind.Wallpaper -> it.copy(wallpaper = WallpaperStyle.Photo)
                    PhotoKind.Avatar -> it.copy(avatar = AvatarStyle.Photo)
                }.copy(photoVersion = it.photoVersion + 1)
            }
        }
    }

    fun backUpNow() {
        viewModelScope.launch {
            val text = SettingsCodec.encodeBackup(
                settings = settingsRepository.settings.value,
                appOrder = appOrderRepository.getOrderStream().first(),
            )
            val location = backupStore.save(text)
            show(location?.let(SettingsMessage::BackupSaved) ?: SettingsMessage.BackupFailed)
            refreshBackups()
        }
    }

    fun restore(uri: Uri) {
        viewModelScope.launch {
            val backup = backupStore.read(uri)?.let { text ->
                try {
                    SettingsCodec.decodeBackup(text)
                } catch (e: IllegalArgumentException) {
                    null
                }
            }
            if (backup == null) {
                show(SettingsMessage.RestoreFailed)
                return@launch
            }
            settingsRepository.update { current ->
                // Photos aren't in backups; keep the ones already on this device.
                backup.settings.copy(
                    wallpaper = if (current.wallpaper == WallpaperStyle.Photo) {
                        current.wallpaper
                    } else {
                        backup.settings.wallpaper
                    },
                    avatar = if (current.avatar == AvatarStyle.Photo) {
                        current.avatar
                    } else {
                        backup.settings.avatar
                    },
                    photoVersion = current.photoVersion,
                )
            }
            backup.appOrder?.let { appOrderRepository.saveOrder(it) }
                ?: appOrderRepository.clearOrder()
            show(SettingsMessage.Restored)
        }
    }

    /**
     * Checks [key] with TMDB and saves it if TMDB accepts it, or if TMDB can't be reached (it is
     * checked again by use). Calls [onSaved] once it is saved.
     */
    fun saveTmdbKey(key: String, onSaved: () -> Unit = {}) {
        val trimmed = key.trim()
        if (trimmed.isEmpty() || checkingKey.value) return
        viewModelScope.launch {
            checkingKey.value = true
            val check = try {
                showDetailsRepository.checkTmdbKey(trimmed)
            } finally {
                checkingKey.value = false
            }
            when (check) {
                KeyCheck.Invalid -> show(SettingsMessage.TmdbKeyRejected)

                KeyCheck.Valid, KeyCheck.Unreachable -> {
                    showDetailsRepository.setTmdbKey(trimmed)
                    show(
                        if (check == KeyCheck.Valid) {
                            SettingsMessage.TmdbKeySaved
                        } else {
                            SettingsMessage.TmdbKeyUnchecked
                        },
                    )
                    onSaved()
                }
            }
        }
    }

    fun removeTmdbKey() {
        viewModelScope.launch {
            showDetailsRepository.setTmdbKey(null)
            show(SettingsMessage.TmdbKeyRemoved)
        }
    }

    /**
     * Puts every setting, the app order and the photos back to how they were at install, and
     * forgets the TMDB key.
     */
    fun reset() {
        viewModelScope.launch {
            settingsRepository.update {
                LauncherSettings(homeButtonPromptDismissed = it.homeButtonPromptDismissed)
            }
            appOrderRepository.clearOrder()
            PhotoKind.entries.forEach { photoStore.delete(it) }
            showDetailsRepository.setTmdbKey(null)
            show(SettingsMessage.ResetDone)
        }
    }

    private fun refreshBackups() {
        viewModelScope.launch { backups.value = backupStore.list() }
    }

    private fun show(value: SettingsMessage) {
        message.value = value
        messageTimeout?.cancel()
        messageTimeout = viewModelScope.launch {
            delay(MESSAGE_MILLIS)
            message.value = null
        }
    }

    companion object {
        private const val STOP_TIMEOUT_MILLIS = 5_000L
        private const val MESSAGE_MILLIS = 5_000L

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as FrostApplication).container
                SettingsViewModel(
                    appsRepository = container.appsRepository,
                    homeButtonStatusRepository = container.homeButtonStatusRepository,
                    settingsRepository = container.settingsRepository,
                    appOrderRepository = container.appOrderRepository,
                    photoStore = container.photoStore,
                    backupStore = container.backupStore,
                    watchNextRepository = container.watchNextRepository,
                    systemActions = container.systemActions,
                    showDetailsRepository = container.showDetailsRepository,
                )
            }
        }
    }
}
