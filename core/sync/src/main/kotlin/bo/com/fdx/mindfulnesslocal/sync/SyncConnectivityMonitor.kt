package bo.com.fdx.mindfulnesslocal.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import bo.com.fdx.mindfulnesslocal.domain.sync.SyncNetworkPolicy
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class NetworkAvailability(
    val hasInternet: Boolean = false,
    val isWifiOrUnmetered: Boolean = false,
) {
    fun isSyncAllowed(policy: SyncNetworkPolicy): Boolean = when (policy) {
        SyncNetworkPolicy.REALTIME_ALWAYS -> hasInternet
        SyncNetworkPolicy.WIFI_ONLY -> hasInternet && isWifiOrUnmetered
    }
}

interface ConnectivityStateSource {
    val availability: StateFlow<NetworkAvailability>
    fun refreshNow(): NetworkAvailability
}

class StaticConnectivityStateSource(
    initial: NetworkAvailability = NetworkAvailability(hasInternet = true, isWifiOrUnmetered = true),
) : ConnectivityStateSource {
    private val _availability = MutableStateFlow(initial)
    override val availability: StateFlow<NetworkAvailability> = _availability.asStateFlow()

    fun setAvailability(next: NetworkAvailability) {
        _availability.value = next
    }

    override fun refreshNow(): NetworkAvailability = _availability.value
}

class AndroidSyncConnectivityMonitor(
    context: Context,
) : ConnectivityStateSource {
    private val connectivityManager =
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private val _availability = MutableStateFlow(readCurrentAvailability())
    override val availability: StateFlow<NetworkAvailability> = _availability.asStateFlow()

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            _availability.value = readCurrentAvailability()
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            _availability.value = readCurrentAvailability()
        }

        override fun onLost(network: Network) {
            _availability.value = readCurrentAvailability()
        }
    }

    init {
        runCatching {
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            connectivityManager.registerNetworkCallback(request, callback)
        }
    }

    override fun refreshNow(): NetworkAvailability {
        val current = readCurrentAvailability()
        _availability.value = current
        return current
    }

    private fun readCurrentAvailability(): NetworkAvailability = runCatching {
        val active = connectivityManager.activeNetwork ?: return@runCatching NetworkAvailability()
        val caps = connectivityManager.getNetworkCapabilities(active) ?: return@runCatching NetworkAvailability()
        val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        val isWifiOrUnmetered = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        NetworkAvailability(
            hasInternet = hasInternet,
            isWifiOrUnmetered = isWifiOrUnmetered,
        )
    }.getOrDefault(NetworkAvailability())
}
