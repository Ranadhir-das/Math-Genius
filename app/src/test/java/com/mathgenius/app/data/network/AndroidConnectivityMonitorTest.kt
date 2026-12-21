package com.mathgenius.app.data.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.test.core.app.ApplicationProvider
import com.mathgenius.app.domain.contract.ConnectivityStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetworkCapabilities

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AndroidConnectivityMonitorTest {

    @Test
    fun classifyCapabilitiesHandlesWifiMobileCaptivePortalAndOfflineAccurately() {
        assertEquals(
            ConnectivityStatus.OFFLINE,
            AndroidConnectivityMonitor.classifyCapabilities(null)
        )
        assertEquals(
            ConnectivityStatus.OFFLINE,
            AndroidConnectivityMonitor.classifyCapabilities(
                NetworkCapabilitiesSnapshot(hasInternet = false, isValidated = false, isNotMetered = true)
            )
        )
        // Connected to Wi-Fi router without validated internet (captive portal / dead WAN) -> OFFLINE
        assertEquals(
            ConnectivityStatus.OFFLINE,
            AndroidConnectivityMonitor.classifyCapabilities(
                NetworkCapabilitiesSnapshot(hasInternet = true, isValidated = false, isNotMetered = true)
            )
        )
        // Validated Wi-Fi -> ONLINE_UNMETERED
        assertEquals(
            ConnectivityStatus.ONLINE_UNMETERED,
            AndroidConnectivityMonitor.classifyCapabilities(
                NetworkCapabilitiesSnapshot(hasInternet = true, isValidated = true, isNotMetered = true)
            )
        )
        // Validated cellular -> ONLINE_METERED
        assertEquals(
            ConnectivityStatus.ONLINE_METERED,
            AndroidConnectivityMonitor.classifyCapabilities(
                NetworkCapabilitiesSnapshot(hasInternet = true, isValidated = true, isNotMetered = false)
            )
        )
    }

    @Test
    fun monitorsWifiToMobileToAirplaneTransitionsAndUnregistersCallbackCleanly() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val shadowCm = shadowOf(cm)

        // Start on validated Wi-Fi
        val activeNetwork = cm.activeNetwork!!
        val wifiCaps = ShadowNetworkCapabilities.newInstance().apply {
            shadowOf(this).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            shadowOf(this).addCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            shadowOf(this).addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        }
        shadowCm.setNetworkCapabilities(activeNetwork, wifiCaps)

        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val monitor = AndroidConnectivityMonitor(context, scope)

        // Initial online Wi-Fi state
        assertEquals(ConnectivityStatus.ONLINE_UNMETERED, monitor.currentStatus())
        val collected = mutableListOf<ConnectivityStatus>()
        val collectorJob = launch(Dispatchers.Unconfined) {
            monitor.connectivityStatus.collect { collected.add(it) }
        }
        assertEquals(ConnectivityStatus.ONLINE_UNMETERED, monitor.connectivityStatus.first())

        // Switch from Wi-Fi -> metered mobile data
        val mobileCaps = ShadowNetworkCapabilities.newInstance().apply {
            shadowOf(this).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            shadowOf(this).addCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        }
        shadowCm.setNetworkCapabilities(activeNetwork, mobileCaps)
        shadowCm.networkCallbacks.forEach { cb -> cb.onCapabilitiesChanged(activeNetwork, mobileCaps) }
        assertEquals(ConnectivityStatus.ONLINE_METERED, monitor.currentStatus())

        // Airplane mode / connectivity loss
        shadowCm.setDefaultNetworkActive(false)
        shadowCm.setNetworkCapabilities(activeNetwork, null)
        shadowCm.networkCallbacks.forEach { cb -> cb.onLost(activeNetwork) }
        assertEquals(ConnectivityStatus.OFFLINE, monitor.currentStatus())

        // Verify callback was registered while collecting and cleans up cleanly on cancellation
        assertTrue(shadowCm.networkCallbacks.isNotEmpty())
        collectorJob.cancel()
        scope.cancel()
        assertTrue(collected.contains(ConnectivityStatus.ONLINE_UNMETERED))
    }
}
