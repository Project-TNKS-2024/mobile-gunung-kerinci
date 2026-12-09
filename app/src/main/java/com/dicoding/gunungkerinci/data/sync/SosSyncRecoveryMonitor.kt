package com.dicoding.gunungkerinci.data.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.dicoding.gunungkerinci.pref.UserPreference

/** Dipasang selama aplikasi terlihat; WorkManager tetap menangani antrean saat aplikasi ditutup. */
internal class SosSyncRecoveryMonitor(context: Context) {
    private val context = context.applicationContext
    private val connectivity = this.context.getSystemService(ConnectivityManager::class.java)
    private var callback: ConnectivityManager.NetworkCallback? = null

    // Daftarkan pemantau jaringan dan coba jadwalkan pemulihan saat layar aktif.
    fun start() {
        if (callback != null) return
        val listener = object : ConnectivityManager.NetworkCallback() {
            private val online = mutableSetOf<Network>()

            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                val available = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                    capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                if (available) {
                    if (online.add(network)) recover()
                } else online.remove(network)
            }

            override fun onLost(network: Network) { online.remove(network) }
        }
        callback = listener
        connectivity.registerDefaultNetworkCallback(listener)
        // Termasuk sesudah login ulang atau kembali ke aplikasi, tanpa perlu membuka panel SOS.
        recover()
    }

    // Lepaskan pemantau jaringan ketika tidak digunakan.
    fun stop() {
        callback?.let { connectivity.unregisterNetworkCallback(it) }
        callback = null
    }

    private fun recover() {
        if (!UserPreference(context).getToken().isNullOrBlank()) SyncScheduler(context).scheduleSosSync()
    }
}
