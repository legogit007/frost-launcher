package app.frostlauncher.data.system

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.util.Log
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

/** How the TV is connected to the internet. */
enum class NetworkStatus { WIFI, ETHERNET, OFFLINE }

/** Source of truth for the TV's network connection. */
interface NetworkStatusRepository {

    /** Emits the current [NetworkStatus] and again whenever it changes. */
    fun getNetworkStatusStream(): Flow<NetworkStatus>
}

/** Follows the system's default network through [ConnectivityManager]. */
class ConnectivityNetworkStatusRepository(context: Context) : NetworkStatusRepository {

    private val connectivityManager = context.getSystemService(ConnectivityManager::class.java)

    override fun getNetworkStatusStream(): Flow<NetworkStatus> = callbackFlow {
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(
                network: Network,
                networkCapabilities: NetworkCapabilities,
            ) {
                trySend(networkCapabilities.toNetworkStatus())
            }

            override fun onLost(network: Network) {
                trySend(NetworkStatus.OFFLINE)
            }
        }
        // The callback fires immediately if a default network exists; otherwise we're offline.
        trySend(NetworkStatus.OFFLINE)
        // Some devices refuse the request (SecurityException on some Android 11 builds,
        // IllegalArgumentException elsewhere); AndroidX WorkManager catches both here too.
        // Quick Settings then shows offline rather than taking the launcher down.
        val registered = try {
            connectivityManager.registerDefaultNetworkCallback(callback)
            true
        } catch (e: SecurityException) {
            Log.w(TAG, "Can't follow the network", e)
            false
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "Can't follow the network", e)
            false
        }
        awaitClose {
            if (registered) {
                try {
                    connectivityManager.unregisterNetworkCallback(callback)
                } catch (e: IllegalArgumentException) {
                    Log.w(TAG, "Network callback already gone", e)
                }
            }
        }
    }.distinctUntilChanged()

    private fun NetworkCapabilities.toNetworkStatus(): NetworkStatus = when {
        hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> NetworkStatus.ETHERNET
        hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkStatus.WIFI
        else -> NetworkStatus.OFFLINE
    }

    private companion object {
        const val TAG = "NetworkStatus"
    }
}
