package app.frostlauncher.data.apps

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Apps opened since Frost started (in practice, since the TV started), newest first, for the
 * recent-apps switcher. Package names only, kept in memory and never saved.
 */
class RecentApps(private val maxSize: Int = MAX_SIZE) {

    private val _packages = MutableStateFlow<List<String>>(emptyList())

    /** Newest first, at most [maxSize]. */
    val packages: StateFlow<List<String>> = _packages.asStateFlow()

    /** A package whose windows don't count as opening it, such as Settings showing App info. */
    @Volatile
    private var ignored: String? = null

    /** [packageName] came to the front: it moves to the start of the list. */
    fun onOpened(packageName: String) {
        if (packageName == ignored) return
        _packages.update { current ->
            (listOf(packageName) + current.filter { it != packageName }).take(maxSize)
        }
    }

    fun remove(packageName: String) {
        _packages.update { current -> current.filter { it != packageName } }
    }

    /**
     * Until [stopIgnoring], [packageName] opening doesn't change the list: Frost opened it on the
     * user's behalf (App info, to force stop an app), and it shouldn't become the newest app.
     */
    fun ignore(packageName: String) {
        ignored = packageName
    }

    fun stopIgnoring() {
        ignored = null
    }

    private companion object {
        const val MAX_SIZE = 10
    }
}
