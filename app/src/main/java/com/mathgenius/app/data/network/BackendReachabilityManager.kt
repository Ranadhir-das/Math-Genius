package com.mathgenius.app.data.network

import com.mathgenius.app.domain.contract.ConnectivityMonitor
import com.mathgenius.app.domain.contract.ConnectivityStatus
import com.mathgenius.app.domain.contract.OnlineAIService
import com.mathgenius.app.domain.contract.OnlineAiResult
import com.mathgenius.app.domain.model.AppAvailabilitySnapshot
import com.mathgenius.app.domain.model.BackendReachabilityState
import com.mathgenius.app.domain.model.SolvingModePreference
import com.mathgenius.app.domain.repository.PreferencesRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Lightweight manager tracking actual Math Genius backend `/api/v1/health/` reachability.
 *
 * Guarantees:
 * - Never makes paid LLM calls during reachability checks (uses unthrottled `/api/v1/health/`).
 * - Caches healthy checks for [healthyCacheTtlMs] and failed checks for [failureCooldownMs]
 *   so an unreachable backend never causes request storms.
 * - Deduplicates concurrent health requests via a single-flight [Mutex].
 * - Invalidates cache immediately whenever the configured backend URL changes or when
 *   the device transitions from OFFLINE back to ONLINE.
 * - Makes ZERO network calls when [SolvingModePreference.OFFLINE_ONLY] is selected.
 */
interface BackendReachabilityManager {
    val availability: StateFlow<AppAvailabilitySnapshot>
    val reachabilityState: StateFlow<BackendReachabilityState>

    suspend fun refreshHealth(force: Boolean = false): BackendReachabilityState
    suspend fun ensureReachable(forceRefresh: Boolean = false): BackendReachabilityState
    fun reportRuntimeFailure(result: OnlineAiResult<*>)
    fun invalidateCache()
}

class DefaultBackendReachabilityManager(
    private val connectivityMonitor: ConnectivityMonitor,
    private val preferencesRepository: PreferencesRepository,
    private val onlineAiService: OnlineAIService?,
    private val effectiveBaseUrlProvider: (String) -> String,
    private val healthyCacheTtlMs: Long = DEFAULT_HEALTHY_CACHE_TTL_MS,
    private val failureCooldownMs: Long = DEFAULT_FAILURE_COOLDOWN_MS,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + dispatcher)
) : BackendReachabilityManager {

    private val _reachability = MutableStateFlow<BackendReachabilityState>(
        BackendReachabilityState.OfflineDevice
    )
    override val reachabilityState: StateFlow<BackendReachabilityState> = _reachability

    private val _availability = MutableStateFlow(AppAvailabilitySnapshot())
    override val availability: StateFlow<AppAvailabilitySnapshot> = _availability

    private val probeMutex = Mutex()

    @Volatile
    private var lastProbedUrl: String? = null

    @Volatile
    private var lastMode: SolvingModePreference = SolvingModePreference.AUTOMATIC

    @Volatile
    private var lastConnectivity: ConnectivityStatus = ConnectivityStatus.OFFLINE

    private fun updateReachability(next: BackendReachabilityState) {
        _reachability.value = next
        _availability.value = AppAvailabilitySnapshot.resolve(
            mode = lastMode,
            connectivity = lastConnectivity,
            reachability = next
        )
    }

    init {
        // React passively to network state, backend URL, and solving mode changes without polling
        scope.launch {
            combine(
                connectivityMonitor.connectivityStatus,
                preferencesRepository.userPreferences
            ) { connectivity, prefs ->
                Triple(
                    connectivity,
                    prefs.solvingModePreference,
                    effectiveBaseUrlProvider(prefs.aiBackendBaseUrl).trim()
                )
            }
                .distinctUntilChanged()
                .collect { (connectivity, mode, effectiveUrl) ->
                    val prevConnectivity = lastConnectivity
                    val prevUrl = lastProbedUrl
                    val prevMode = lastMode
                    lastConnectivity = connectivity
                    lastMode = mode

                    if (mode == SolvingModePreference.OFFLINE_ONLY) {
                        updateReachability(BackendReachabilityState.OfflineOnlyMode)
                        return@collect
                    }

                    if (connectivity == ConnectivityStatus.OFFLINE) {
                        updateReachability(BackendReachabilityState.OfflineDevice)
                        return@collect
                    }

                    if (effectiveUrl.isEmpty() || onlineAiService == null) {
                        lastProbedUrl = effectiveUrl
                        updateReachability(
                            BackendReachabilityState.Unreachable(
                                reason = "Online AI backend URL is not configured.",
                                checkedAtMs = clockMs(),
                                cooldownUntilMs = clockMs() + failureCooldownMs
                            )
                        )
                        return@collect
                    }

                    val urlChanged = prevUrl != null && prevUrl != effectiveUrl
                    val recoveredFromOffline = prevConnectivity == ConnectivityStatus.OFFLINE &&
                        connectivity != ConnectivityStatus.OFFLINE
                    val leftOfflineOnly = prevMode == SolvingModePreference.OFFLINE_ONLY

                    if (urlChanged || recoveredFromOffline || leftOfflineOnly || prevUrl == null) {
                        // Single non-blocking check triggered only on meaningful state transitions
                        launch { refreshHealth(force = urlChanged || recoveredFromOffline || leftOfflineOnly) }
                    } else {
                        // Keep availability synced when e.g. switching Wi-Fi <-> Mobile data
                        updateReachability(_reachability.value)
                    }
                }
        }
    }

    override suspend fun refreshHealth(force: Boolean): BackendReachabilityState =
        ensureReachable(forceRefresh = force)

    override suspend fun ensureReachable(forceRefresh: Boolean): BackendReachabilityState {
        val prefs = preferencesRepository.userPreferences.first()
        val mode = prefs.solvingModePreference
        lastMode = mode
        if (mode == SolvingModePreference.OFFLINE_ONLY) {
            updateReachability(BackendReachabilityState.OfflineOnlyMode)
            return BackendReachabilityState.OfflineOnlyMode
        }

        val connectivity = connectivityMonitor.currentStatus()
        lastConnectivity = connectivity
        if (connectivity == ConnectivityStatus.OFFLINE) {
            updateReachability(BackendReachabilityState.OfflineDevice)
            return BackendReachabilityState.OfflineDevice
        }

        val effectiveUrl = effectiveBaseUrlProvider(prefs.aiBackendBaseUrl).trim()
        val service = onlineAiService
        if (service == null || effectiveUrl.isEmpty()) {
            val now = clockMs()
            val unconfigured = BackendReachabilityState.Unreachable(
                reason = "Online AI backend URL is not configured.",
                checkedAtMs = now,
                cooldownUntilMs = now + failureCooldownMs
            )
            updateReachability(unconfigured)
            return unconfigured
        }

        val urlChanged = lastProbedUrl != null && lastProbedUrl != effectiveUrl
        val shouldForce = forceRefresh || urlChanged

        // Single-flight lock prevents duplicate concurrent /api/v1/health/ calls
        return probeMutex.withLock {
            val now = clockMs()
            val current = _reachability.value

            if (!shouldForce && lastProbedUrl == effectiveUrl) {
                when (current) {
                    is BackendReachabilityState.Reachable -> {
                        if (now - current.checkedAtMs < healthyCacheTtlMs) {
                            updateReachability(current)
                            return@withLock current
                        }
                    }
                    is BackendReachabilityState.AiProviderUnconfigured -> {
                        if (now - current.checkedAtMs < healthyCacheTtlMs) {
                            updateReachability(current)
                            return@withLock current
                        }
                    }
                    is BackendReachabilityState.Unreachable -> {
                        if (now < current.cooldownUntilMs) {
                            updateReachability(current)
                            return@withLock current
                        }
                    }
                    else -> Unit
                }
            }

            updateReachability(BackendReachabilityState.Checking)
            lastProbedUrl = effectiveUrl

            val nextState = try {
                when (val result = service.checkHealth()) {
                    is OnlineAiResult.Success -> {
                        val health = result.data
                        val ts = clockMs()
                        if (health.status.equals("ok", ignoreCase = true) && health.aiConfigured) {
                            BackendReachabilityState.Reachable(health = health, checkedAtMs = ts)
                        } else {
                            BackendReachabilityState.AiProviderUnconfigured(health = health, checkedAtMs = ts)
                        }
                    }
                    is OnlineAiResult.NotConfigured -> unreachable(result.message)
                    is OnlineAiResult.Timeout -> unreachable(result.message)
                    is OnlineAiResult.NetworkError -> unreachable(result.message)
                    is OnlineAiResult.RateLimited -> unreachable(
                        result.message,
                        customCooldownMs = ((result.retryAfterSeconds ?: 20) * 1000L)
                            .coerceIn(5_000L, 120_000L)
                    )
                    is OnlineAiResult.ServerError -> unreachable(result.message)
                    is OnlineAiResult.InvalidResponse -> unreachable(result.message)
                    is OnlineAiResult.Cancelled -> return@withLock _reachability.value
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                unreachable("Unable to check backend availability.")
            }

            updateReachability(nextState)
            nextState
        }
    }

    override fun reportRuntimeFailure(result: OnlineAiResult<*>) {
        val now = clockMs()
        val updated = when (result) {
            is OnlineAiResult.NetworkError -> unreachable(result.message, now = now)
            is OnlineAiResult.Timeout -> unreachable(result.message, now = now)
            is OnlineAiResult.NotConfigured -> unreachable(result.message, now = now)
            is OnlineAiResult.RateLimited -> unreachable(
                reason = result.message,
                now = now,
                customCooldownMs = ((result.retryAfterSeconds ?: 25) * 1000L)
                    .coerceIn(5_000L, 120_000L)
            )
            is OnlineAiResult.ServerError -> {
                if (result.httpCode >= 500) unreachable(result.message, now = now) else return
            }
            is OnlineAiResult.InvalidResponse -> unreachable(result.message, now = now)
            is OnlineAiResult.Success,
            is OnlineAiResult.Cancelled -> return
        }
        updateReachability(updated)
    }

    override fun invalidateCache() {
        lastProbedUrl = null
        if (_reachability.value !is BackendReachabilityState.OfflineOnlyMode &&
            _reachability.value !is BackendReachabilityState.OfflineDevice
        ) {
            updateReachability(BackendReachabilityState.Checking)
        }
    }

    private fun unreachable(
        reason: String,
        now: Long = clockMs(),
        customCooldownMs: Long = failureCooldownMs
    ): BackendReachabilityState.Unreachable = BackendReachabilityState.Unreachable(
        reason = reason,
        checkedAtMs = now,
        cooldownUntilMs = now + customCooldownMs
    )

    companion object {
        const val DEFAULT_HEALTHY_CACHE_TTL_MS = 30_000L
        const val DEFAULT_FAILURE_COOLDOWN_MS = 20_000L
    }
}
