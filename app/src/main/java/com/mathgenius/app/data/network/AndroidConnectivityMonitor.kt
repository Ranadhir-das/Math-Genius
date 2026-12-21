package com.mathgenius.app.data.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.mathgenius.app.domain.contract.ConnectivityMonitor
import com.mathgenius.app.domain.contract.ConnectivityStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.shareIn

/**
 * Pure snapshot of Android [NetworkCapabilities] flags so connectivity classification
 * can be verified deterministically in JVM unit tests without mocking final platform types.
 */
data class NetworkCapabilitiesSnapshot(
    val hasInternet: Boolean,
    val isValidated: Boolean,
    val isNotMetered: Boolean
)

/**
 * Reactive Android [ConnectivityManager] implementation of [ConnectivityMonitor].
 *
 * Key properties for 3GB/4GB RAM devices:
 * - Uses `registerDefaultNetworkCallback` (API 26+) with zero background polling.
 * - Shares a single underlying callback via `shareIn(WhileSubscribed(5_000L))` and
 *   automatically unregisters inside `awaitClose` when no UI collectors remain.
 * - Requires ONLY `ACCESS_NETWORK_STATE` (zero location or phone-state permissions).
 * - Distinguishes metered mobile networks, unmetered Wi-Fi, captive/unvalidated networks,
 *   airplane mode, and full connectivity loss.
 */
class AndroidConnectivityMonitor(
    context: Context,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
) : ConnectivityMonitor {

    private val connectivityManager: ConnectivityManager? =
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    override val connectivityStatus: Flow<ConnectivityStatus> = callbackFlow {
        val cm = connectivityManager
        if (cm == null) {
            trySend(ConnectivityStatus.NOT_MONITORED)
            close()
            return@callbackFlow
        }

        // Emit immediate snapshot before waiting for callback events
        trySend(readCurrentStatus(cm))

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                trySend(readCurrentStatus(cm))
            }

            override fun onCapabilitiesChanged(
                network: Network,
                networkCapabilities: NetworkCapabilities
            ) {
                trySend(classifyCapabilities(networkCapabilities.toSnapshot()))
            }

            override fun onLost(network: Network) {
                // Re-query active network so Wi-Fi -> mobile handover stays ONLINE_METERED
                // instead of flashing OFFLINE unnecessarily when a backup network is active.
                trySend(readCurrentStatus(cm))
            }

            override fun onUnavailable() {
                trySend(ConnectivityStatus.OFFLINE)
            }
        }

        val registered = try {
            cm.registerDefaultNetworkCallback(callback)
            true
        } catch (_: SecurityException) {
            trySend(ConnectivityStatus.NOT_MONITORED)
            false
        } catch (_: Exception) {
            trySend(ConnectivityStatus.OFFLINE)
            false
        }

        awaitClose {
            if (registered) {
                runCatching { cm.unregisterNetworkCallback(callback) }
            }
        }
    }
        .distinctUntilChanged()
        .shareIn(
            scope = scope,
            started = SharingStarted.WhileSubscribed(stopTimeoutMillis = 5_000L),
            replay = 1
        )

    override suspend fun currentStatus(): ConnectivityStatus {
        val cm = connectivityManager ?: return ConnectivityStatus.NOT_MONITORED
        return readCurrentStatus(cm)
    }

    private fun readCurrentStatus(cm: ConnectivityManager): ConnectivityStatus {
        return try {
            val activeNetwork = cm.activeNetwork ?: return ConnectivityStatus.OFFLINE
            val capabilities = cm.getNetworkCapabilities(activeNetwork)
                ?: return ConnectivityStatus.OFFLINE
            classifyCapabilities(capabilities.toSnapshot())
        } catch (_: SecurityException) {
            ConnectivityStatus.NOT_MONITORED
        } catch (_: Exception) {
            ConnectivityStatus.OFFLINE
        }
    }

    private fun NetworkCapabilities.toSnapshot(): NetworkCapabilitiesSnapshot =
        NetworkCapabilitiesSnapshot(
            hasInternet = hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET),
            isValidated = hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED),
            isNotMetered = hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        )

    companion object {
        /**
         * Classifies capabilities conservatively: requires both INTERNET and VALIDATED
         * so airplane mode, dead Wi-Fi routers, or unauthenticated captive portals report
         * [ConnectivityStatus.OFFLINE] instead of triggering doomed cloud requests.
         */
        fun classifyCapabilities(snapshot: NetworkCapabilitiesSnapshot?): ConnectivityStatus {
            if (snapshot == null || !snapshot.hasInternet || !snapshot.isValidated) {
                return ConnectivityStatus.OFFLINE
            }
            return if (snapshot.isNotMetered) {
                ConnectivityStatus.ONLINE_UNMETERED
            } else {
                ConnectivityStatus.ONLINE_METERED
            }
        }
    }
}
