package dev.gudtldn.dataquota.data.system

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Wi-Fi/셀룰러 연결 상태를 각각 독립적으로 관찰합니다.
 *
 * 핵심 주의점: VPN 차단이 켜지면 시스템의 "기본 네트워크"가 VPN으로 바뀌어 판정이 왜곡됩니다.
 * 그래서 기본 네트워크를 보는 대신 [NetworkRequest.Builder.addTransportType]로 셀룰러/Wi-Fi
 * 각각을 명시적으로 요청해, VPN 활성 여부와 무관하게 "그 전송수단이 실제로 붙어 있는가"만 봅니다.
 */
@Singleton
class ConnectivityMonitor @Inject constructor(@ApplicationContext private val context: Context) {

    private val connectivityManager: ConnectivityManager
        get() = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    val isCellularConnected: Flow<Boolean> = observeTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
    val isWifiConnected: Flow<Boolean> = observeTransport(NetworkCapabilities.TRANSPORT_WIFI)

    private fun observeTransport(transportType: Int): Flow<Boolean> = callbackFlow {
        val request = NetworkRequest.Builder()
            .addTransportType(transportType)
            .build()

        // 동시에 여러 네트워크가 같은 transport로 붙을 수 있어(드물지만) Set으로 추적합니다.
        val connectedNetworks = mutableSetOf<Network>()

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                connectedNetworks.add(network)
                trySend(connectedNetworks.isNotEmpty())
            }

            override fun onLost(network: Network) {
                connectedNetworks.remove(network)
                trySend(connectedNetworks.isNotEmpty())
            }
        }

        // 콜백이 아직 오지 않았을 때의 보수적인 초기값입니다. 콜백은 다른 스레드에서 오므로 등록보다 먼저 보내야
        // 등록 직후 도착한 onAvailable(true)를 이 초기값이 덮어쓰지 않습니다.
        trySend(false)
        connectivityManager.registerNetworkCallback(request, callback)

        awaitClose { connectivityManager.unregisterNetworkCallback(callback) }
    }.distinctUntilChanged()
}
