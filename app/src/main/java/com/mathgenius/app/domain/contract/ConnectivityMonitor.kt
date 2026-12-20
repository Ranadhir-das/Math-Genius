package com.mathgenius.app.domain.contract

import kotlinx.coroutines.flow.Flow

/**
 * Network connectivity states used by future online fallback features (Phase 4).
 */
enum class ConnectivityStatus {
    OFFLINE,
    ONLINE_UNMETERED,
    ONLINE_METERED,
    NOT_MONITORED
}

/**
 * Observes device network availability for optional Phase 4 online AI workflows.
 *
 * ## Phase 1 Boundary
 * Phase 1 intentionally omits `ACCESS_NETWORK_STATE` and `INTERNET` permissions.
 * When Phase 4 introduces optional online AI support, a concrete Android
 * `ConnectivityManager` implementation will fulfill this interface without
 * affecting offline solving or local persistence.
 */
interface ConnectivityMonitor {
    val connectivityStatus: Flow<ConnectivityStatus>
    suspend fun currentStatus(): ConnectivityStatus
}
