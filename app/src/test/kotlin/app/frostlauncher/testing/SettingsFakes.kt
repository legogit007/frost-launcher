package app.frostlauncher.testing

import android.net.Uri
import app.frostlauncher.data.settings.LauncherSettings
import app.frostlauncher.data.settings.PhotoKind
import app.frostlauncher.data.settings.PhotoStore
import app.frostlauncher.data.settings.SettingsRepository
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

class FakeSettingsRepository(initial: LauncherSettings = LauncherSettings()) : SettingsRepository {
    private val state = MutableStateFlow(initial)

    override val settings: StateFlow<LauncherSettings> = state

    override suspend fun update(transform: (LauncherSettings) -> LauncherSettings) {
        state.update(transform)
    }
}

class FakePhotoStore : PhotoStore {
    override fun file(kind: PhotoKind): File = File("/photos/${kind.fileName}")

    override suspend fun save(kind: PhotoKind, source: Uri): Boolean = true

    override suspend fun delete(kind: PhotoKind) = Unit
}
