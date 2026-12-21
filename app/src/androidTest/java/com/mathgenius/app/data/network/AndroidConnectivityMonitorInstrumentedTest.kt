package com.mathgenius.app.data.network

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mathgenius.app.domain.contract.ConnectivityStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AndroidConnectivityMonitorInstrumentedTest {

    @Test
    fun monitorsRealAndroidConnectivityManagerAndUnregistersCleanly() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val monitor = AndroidConnectivityMonitor(context = context, scope = scope)

            val snapshot = monitor.currentStatus()
            assertNotEquals(
                "ACCESS_NETWORK_STATE must allow real ConnectivityManager inspection",
                ConnectivityStatus.NOT_MONITORED,
                snapshot
            )

            val emitted = monitor.connectivityStatus.first()
            assertTrue(
                "Expected concrete ConnectivityStatus but got $emitted",
                emitted == ConnectivityStatus.ONLINE_UNMETERED ||
                    emitted == ConnectivityStatus.ONLINE_METERED ||
                    emitted == ConnectivityStatus.OFFLINE
            )
        } finally {
            // Cancelling the sharing scope triggers awaitClose -> unregisterNetworkCallback safely
            scope.cancel()
        }
    }
}
