package app.frostlauncher.data.apps

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext

/** The order the user arranged the home screen's apps in. */
interface AppOrderRepository {

    /** App ids ([LaunchableApp.id]) in the saved order, or null until the user first arranges. */
    fun getOrderStream(): Flow<List<String>?>

    suspend fun saveOrder(appIds: List<String>)

    /** Forgets the saved order, so apps go back to alphabetical. */
    suspend fun clearOrder()
}

/**
 * Puts [apps] in the [saved] order. Apps the order doesn't know yet, such as ones installed since,
 * go at the end in their given (alphabetical) order; ids of apps no longer installed are skipped.
 * Without a saved order the apps stay as given.
 *
 * The launcher's own Settings tile goes last unless the saved order places it, so the user's
 * apps fill the first row.
 */
fun arrangeApps(apps: List<LaunchableApp>, saved: List<String>?): List<LaunchableApp> {
    val position = saved.orEmpty().withIndex().associate { (index, id) -> id to index }
    val (unplacedSettings, others) =
        apps.partition { it.isLauncherSettings && it.id !in position }
    if (saved == null) return others + unplacedSettings
    val (known, new) = others.partition { it.id in position }
    return known.sortedBy { position.getValue(it.id) } + new + unplacedSettings
}

/** Keeps the order in [SharedPreferences], one id per line. */
class SharedPreferencesAppOrderRepository(
    context: Context,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : AppOrderRepository {

    private val preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)

    override fun getOrderStream(): Flow<List<String>?> = callbackFlow {
        fun emitOrder() {
            trySend(preferences.getString(KEY_ORDER, null)?.split(SEPARATOR))
        }
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == KEY_ORDER) emitOrder()
        }
        preferences.registerOnSharedPreferenceChangeListener(listener)
        emitOrder()
        awaitClose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }.flowOn(ioDispatcher)

    override suspend fun saveOrder(appIds: List<String>) = withContext(ioDispatcher) {
        preferences.edit { putString(KEY_ORDER, appIds.joinToString(SEPARATOR)) }
    }

    override suspend fun clearOrder() = withContext(ioDispatcher) {
        preferences.edit { remove(KEY_ORDER) }
    }

    private companion object {
        const val PREFERENCES = "home_screen"
        const val KEY_ORDER = "app_order"

        /** Ids are "package/activity"; neither part can contain a line break. */
        const val SEPARATOR = "\n"
    }
}
