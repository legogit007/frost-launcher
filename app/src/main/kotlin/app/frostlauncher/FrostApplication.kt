package app.frostlauncher

import android.app.Application
import app.frostlauncher.core.crash.CrashReporter
import app.frostlauncher.core.network.UrlConnectionNetworkClient
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.annotation.ExperimentalCoilApi
import coil3.network.NetworkFetcher

class FrostApplication :
    Application(),
    SingletonImageLoader.Factory {
    val container: AppContainer by lazy { AppContainer(this) }

    override fun onCreate() {
        super.onCreate()
        CrashReporter.install(this)
    }

    /** Coil's defaults, with images downloaded over the platform's own HTTP client. */
    @OptIn(ExperimentalCoilApi::class) // Plugging in a NetworkClient; checked at each Coil update.
    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components {
                add(NetworkFetcher.Factory(networkClient = { UrlConnectionNetworkClient() }))
            }
            .build()
}
