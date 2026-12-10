package app.frostlauncher.data.system

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ComponentName
import android.content.Context
import android.database.ContentObserver
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

/** Whether the accessibility service that answers the remote's Home button is turned on. */
interface HomeButtonStatusRepository {

    /** Emits whether the service is enabled, and again whenever that changes. */
    fun isEnabledStream(): Flow<Boolean>
}

/**
 * Follows Android's list of enabled accessibility services. Without our service, Home goes to
 * the device's own launcher and holding Home can't open Quick Settings, so the home screen says
 * so.
 */
class AccessibilityHomeButtonStatusRepository(
    private val context: Context,
    private val service: ComponentName,
) : HomeButtonStatusRepository {

    private val accessibilityManager = context.getSystemService(AccessibilityManager::class.java)

    override fun isEnabledStream(): Flow<Boolean> = callbackFlow {
        trySend(isEnabled())
        val unregister: () -> Unit = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val listener = AccessibilityManager.AccessibilityServicesStateChangeListener {
                trySend(isEnabled())
            }
            accessibilityManager.addAccessibilityServicesStateChangeListener(
                context.mainExecutor,
                listener,
            )
            val remove: () -> Unit = {
                accessibilityManager.removeAccessibilityServicesStateChangeListener(listener)
            }
            remove
        } else {
            // Android 12 has no services listener; the enabled list is a secure setting.
            val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) {
                    trySend(isEnabled())
                }
            }
            val resolver = context.contentResolver
            resolver.registerContentObserver(
                Settings.Secure.getUriFor(Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES),
                false,
                observer,
            )
            val remove = { resolver.unregisterContentObserver(observer) }
            remove
        }
        awaitClose { unregister() }
    }.distinctUntilChanged()

    private fun isEnabled(): Boolean = accessibilityManager
        .getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
        // An AccessibilityServiceInfo's id is its flattened component name.
        .any { ComponentName.unflattenFromString(it.id) == service }
}
