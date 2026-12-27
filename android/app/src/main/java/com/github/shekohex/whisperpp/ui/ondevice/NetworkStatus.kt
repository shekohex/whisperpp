package com.github.shekohex.whisperpp.ui.ondevice

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

/** Whether there is a network, and whether downloading over it may cost money. */
data class NetworkStatus(val online: Boolean = true, val metered: Boolean = false)

fun networkStatus(context: Context): Flow<NetworkStatus> = callbackFlow {
    val connectivity = context.applicationContext.getSystemService(ConnectivityManager::class.java)
    fun send(capabilities: NetworkCapabilities?) {
        trySend(
            NetworkStatus(
                online = capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true,
                metered = connectivity.isActiveNetworkMetered,
            ),
        )
    }
    val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) = send(capabilities)

        override fun onLost(network: Network) = send(null)
    }
    send(connectivity.getNetworkCapabilities(connectivity.activeNetwork))
    connectivity.registerDefaultNetworkCallback(callback)
    awaitClose { connectivity.unregisterNetworkCallback(callback) }
}.distinctUntilChanged()
