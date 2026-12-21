package com.mathgenius.app.domain.model

import com.mathgenius.app.domain.contract.AiBackendHealth
import com.mathgenius.app.domain.contract.ConnectivityStatus

/**
 * Real-time backend reachability distinct from device network state.
 * Android reporting Wi-Fi/cellular does NOT guarantee that the Math Genius Django backend
 * or its configured LLM provider is reachable and ready.
 */
sealed interface BackendReachabilityState {
    data object OfflineDevice : BackendReachabilityState
    data object OfflineOnlyMode : BackendReachabilityState
    data object Checking : BackendReachabilityState
    data class Reachable(
        val health: AiBackendHealth,
        val checkedAtMs: Long
    ) : BackendReachabilityState

    data class AiProviderUnconfigured(
        val health: AiBackendHealth,
        val checkedAtMs: Long
    ) : BackendReachabilityState

    data class Unreachable(
        val reason: String,
        val checkedAtMs: Long,
        val cooldownUntilMs: Long
    ) : BackendReachabilityState
}

/**
 * Clear user-facing online/offline availability states shown across the UI.
 */
enum class AvailabilityPhase(
    val shortLabel: String,
    val bannerLabel: String
) {
    ONLINE_AI_AVAILABLE(
        shortLabel = "Online • AI Ready",
        bannerLabel = "Online — AI available"
    ),
    OFFLINE_LOCAL_ACTIVE(
        shortLabel = "Offline • Local Engine",
        bannerLabel = "Offline — Local mathematics engine active"
    ),
    CONNECTING(
        shortLabel = "Checking AI...",
        bannerLabel = "Connecting — Checking backend availability"
    ),
    AI_UNAVAILABLE_LOCAL_READY(
        shortLabel = "Local Engine Active",
        bannerLabel = "AI unavailable — Local solving still available"
    )
}

data class AppAvailabilitySnapshot(
    val solvingModePreference: SolvingModePreference = SolvingModePreference.AUTOMATIC,
    val connectivityStatus: ConnectivityStatus = ConnectivityStatus.OFFLINE,
    val backendReachability: BackendReachabilityState = BackendReachabilityState.OfflineDevice,
    val phase: AvailabilityPhase = AvailabilityPhase.OFFLINE_LOCAL_ACTIVE,
    val detailMessage: String = "Local mathematics engine active"
) {
    val isOnlineAiReady: Boolean
        get() = phase == AvailabilityPhase.ONLINE_AI_AVAILABLE &&
            solvingModePreference != SolvingModePreference.OFFLINE_ONLY

    val isDeviceOnline: Boolean
        get() = connectivityStatus == ConnectivityStatus.ONLINE_UNMETERED ||
            connectivityStatus == ConnectivityStatus.ONLINE_METERED

    companion object {
        fun resolve(
            mode: SolvingModePreference,
            connectivity: ConnectivityStatus,
            reachability: BackendReachabilityState
        ): AppAvailabilitySnapshot {
            if (mode == SolvingModePreference.OFFLINE_ONLY) {
                return AppAvailabilitySnapshot(
                    solvingModePreference = mode,
                    connectivityStatus = connectivity,
                    backendReachability = BackendReachabilityState.OfflineOnlyMode,
                    phase = AvailabilityPhase.OFFLINE_LOCAL_ACTIVE,
                    detailMessage = "Offline Only mode — all questions stay on your device"
                )
            }

            if (connectivity == ConnectivityStatus.OFFLINE) {
                return AppAvailabilitySnapshot(
                    solvingModePreference = mode,
                    connectivityStatus = connectivity,
                    backendReachability = BackendReachabilityState.OfflineDevice,
                    phase = AvailabilityPhase.OFFLINE_LOCAL_ACTIVE,
                    detailMessage = "No internet connection — local mathematics engine active"
                )
            }

            return when (reachability) {
                BackendReachabilityState.OfflineDevice,
                BackendReachabilityState.OfflineOnlyMode -> AppAvailabilitySnapshot(
                    solvingModePreference = mode,
                    connectivityStatus = connectivity,
                    backendReachability = reachability,
                    phase = AvailabilityPhase.OFFLINE_LOCAL_ACTIVE,
                    detailMessage = "Local mathematics engine active"
                )

                BackendReachabilityState.Checking -> AppAvailabilitySnapshot(
                    solvingModePreference = mode,
                    connectivityStatus = connectivity,
                    backendReachability = reachability,
                    phase = AvailabilityPhase.CONNECTING,
                    detailMessage = "Checking Math Genius backend availability..."
                )

                is BackendReachabilityState.Reachable -> {
                    val networkNote = if (connectivity == ConnectivityStatus.ONLINE_METERED) {
                        "Mobile data"
                    } else {
                        "Wi-Fi"
                    }
                    AppAvailabilitySnapshot(
                        solvingModePreference = mode,
                        connectivityStatus = connectivity,
                        backendReachability = reachability,
                        phase = AvailabilityPhase.ONLINE_AI_AVAILABLE,
                        detailMessage = "$networkNote • ${reachability.health.aiProvider} ready + local verification"
                    )
                }

                is BackendReachabilityState.AiProviderUnconfigured -> AppAvailabilitySnapshot(
                    solvingModePreference = mode,
                    connectivityStatus = connectivity,
                    backendReachability = reachability,
                    phase = AvailabilityPhase.AI_UNAVAILABLE_LOCAL_READY,
                    detailMessage = "Backend reached, but AI provider is unconfigured — local solving ready"
                )

                is BackendReachabilityState.Unreachable -> AppAvailabilitySnapshot(
                    solvingModePreference = mode,
                    connectivityStatus = connectivity,
                    backendReachability = reachability,
                    phase = AvailabilityPhase.AI_UNAVAILABLE_LOCAL_READY,
                    detailMessage = reachability.reason
                )
            }
        }
    }
}
