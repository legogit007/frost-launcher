package app.frostlauncher.data.settings

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject

/** Source of truth for [LauncherSettings]. */
interface SettingsRepository {

    /** The current settings; updates whenever they change. */
    val settings: StateFlow<LauncherSettings>

    /** Applies [transform] to the current settings and saves the result. */
    suspend fun update(transform: (LauncherSettings) -> LauncherSettings)
}

/**
 * Keeps the settings as one JSON object in [android.content.SharedPreferences]. They are read
 * once, synchronously, when the repository is created, so the first frame already uses them
 * (the grid's column count, for example, must not change after it appears).
 */
class SharedPreferencesSettingsRepository(
    context: Context,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : SettingsRepository {

    private val preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
    private val state = MutableStateFlow(read())
    private val writeLock = Mutex()

    override val settings: StateFlow<LauncherSettings> = state.asStateFlow()

    override suspend fun update(transform: (LauncherSettings) -> LauncherSettings) {
        state.update(transform)
        withContext(ioDispatcher) {
            // Under the lock, each write takes the newest state, so an earlier update that
            // reaches disk last can't put older settings back.
            writeLock.withLock {
                val latest = SettingsCodec.encode(state.value).toString()
                preferences.edit { putString(KEY_SETTINGS, latest) }
            }
        }
    }

    private fun read(): LauncherSettings {
        val stored = preferences.getString(KEY_SETTINGS, null) ?: return LauncherSettings()
        return try {
            SettingsCodec.decode(JSONObject(stored))
        } catch (e: JSONException) {
            Log.w(TAG, "Stored settings unreadable; using defaults", e)
            LauncherSettings()
        }
    }

    private companion object {
        const val TAG = "SettingsRepository"
        const val PREFERENCES = "launcher_settings"
        const val KEY_SETTINGS = "settings"
    }
}
