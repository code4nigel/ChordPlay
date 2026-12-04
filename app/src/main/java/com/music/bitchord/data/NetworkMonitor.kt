package com.music.bitchord.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.music.bitchord.data.settings.AppSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Single source of truth for whether the app may reach the network, combining
 * device connectivity with [AppSettings.offlineMode].
 */
object NetworkMonitor {
    private val mutableOnline = MutableStateFlow(true)
    val online: StateFlow<Boolean> = mutableOnline.asStateFlow()

    private val mutableMetered = MutableStateFlow(false)
    val metered: StateFlow<Boolean> = mutableMetered.asStateFlow()

    private var started = false

    @Volatile
    private var connected = true

    @Volatile
    private var userOffline = false

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private fun publish() {
        mutableOnline.value = connected && !userOffline
    }

    @Synchronized
    fun start(context: Context) {
        if (started) return
        started = true
        userOffline = AppSettings.offlineMode.value
        scope.launch {
            AppSettings.offlineMode.collect { offline ->
                userOffline = offline
                publish()
            }
        }
        val manager = context.applicationContext.getSystemService(ConnectivityManager::class.java)
        if (manager == null) {
            publish()
            return
        }
        val activeCaps = runCatching { manager.getNetworkCapabilities(manager.activeNetwork) }.getOrNull()
        connected = activeCaps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        mutableMetered.value = runCatching { manager.isActiveNetworkMetered }.getOrDefault(false)
        publish()
        runCatching {
            manager.registerDefaultNetworkCallback(
                object : ConnectivityManager.NetworkCallback() {
                    private var current: Network? = manager.activeNetwork

                    override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                        current = network
                        connected = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                        mutableMetered.value =
                            !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) &&
                            !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_TEMPORARILY_NOT_METERED)
                        publish()
                    }

                    override fun onLost(network: Network) {
                        if (current != network) return
                        current = null
                        connected = false
                        publish()
                    }
                },
            )
        }
    }
}
