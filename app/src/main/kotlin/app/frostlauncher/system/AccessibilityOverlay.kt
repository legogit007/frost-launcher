package app.frostlauncher.system

import android.accessibilityservice.AccessibilityService
import android.app.Application
import android.graphics.PixelFormat
import android.util.Log
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.HasDefaultViewModelProviderFactory
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.MutableCreationExtras
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner

/**
 * Shows Compose content in a focusable window above every app, using the accessibility overlay
 * window type, which needs no extra permission. Not thread-safe; call from the main thread.
 */
class AccessibilityOverlay(private val service: AccessibilityService) {

    private val windowManager = service.getSystemService(WindowManager::class.java)
    private var window: OverlayWindow? = null

    val isShowing: Boolean get() = window != null

    fun show(content: @Composable () -> Unit) {
        if (window != null) return
        val owner = OverlayOwner(service.application)
        val view = ComposeView(service).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setContent(content)
        }
        try {
            windowManager.addView(view, overlayLayoutParams())
        } catch (e: WindowManager.BadTokenException) {
            // The service lost its window token (being turned off as Home was held).
            Log.w(TAG, "Overlay refused", e)
            owner.destroy()
            return
        }
        window = OverlayWindow(view, owner)
    }

    fun dismiss() {
        val shown = window ?: return
        window = null
        try {
            windowManager.removeView(shown.view)
        } catch (e: IllegalArgumentException) {
            // Android already removed it, as it does when the service is turned off.
            Log.w(TAG, "Overlay already gone", e)
        }
        shown.owner.destroy()
    }

    private fun overlayLayoutParams() = WindowManager.LayoutParams(
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        // Focusable (no FLAG_NOT_FOCUSABLE), so the D-pad drives the overlay.
        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
        PixelFormat.TRANSLUCENT,
    )

    private class OverlayWindow(val view: ComposeView, val owner: OverlayOwner)

    private companion object {
        const val TAG = "AccessibilityOverlay"
    }
}

/**
 * Stands in for an Activity: gives overlay content a resumed lifecycle, a ViewModel store whose
 * creation extras carry the Application (as ViewModel factories expect), and saved state.
 */
private class OverlayOwner(private val application: Application) :
    LifecycleOwner,
    ViewModelStoreOwner,
    SavedStateRegistryOwner,
    HasDefaultViewModelProviderFactory {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val viewModelStore = ViewModelStore()
    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateController.savedStateRegistry
    override val defaultViewModelProviderFactory: ViewModelProvider.Factory =
        ViewModelProvider.NewInstanceFactory()
    override val defaultViewModelCreationExtras: CreationExtras
        get() = MutableCreationExtras().apply { set(APPLICATION_KEY, application) }

    init {
        savedStateController.performAttach()
        savedStateController.performRestore(null)
        lifecycleRegistry.currentState = Lifecycle.State.RESUMED
    }

    fun destroy() {
        lifecycleRegistry.currentState = Lifecycle.State.DESTROYED
        viewModelStore.clear()
    }
}
