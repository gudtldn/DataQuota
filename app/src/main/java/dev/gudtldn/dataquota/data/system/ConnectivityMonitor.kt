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
 * 셀룰러로 통신하고 있는지 관찰합니다.
 *
 * 핵심 주의점: VPN 차단이 켜지면 시스템의 "기본 네트워크"가 VPN으로 바뀌어 판정이 왜곡됩니다.
 * 그래서 기본 네트워크를 보는 대신 [NetworkRequest.Builder.addTransportType]로 셀룰러를 명시적으로 요청해
 * VPN 활성 여부와 무관하게 봅니다.
 *
 * 전제: 셀룰러는 Wi-Fi에 붙은 뒤에도 백그라운드 망으로 남는 경우가 많습니다('모바일 데이터 항상 활성화'는 기본값이 켜짐).
 * 그런데도 Wi-Fi로 바뀌면 끊김으로 보이는 것은, `CHANGE_NETWORK_STATE` 권한이 없는 앱의 listen 요청에 시스템이
 * `NET_CAPABILITY_FOREGROUND`를 자동으로 붙여 백그라운드 망을 빼고 보여 주기 때문입니다. 이 권한이 생기면(라이브러리가
 * 끌어오는 경우 포함) Wi-Fi에서도 셀룰러가 연결됨으로 보여 차단이 걸리고, 전체 드롭 VPN이라 Wi-Fi까지 막힙니다.
 * 자세한 내용은 docs/DevelopmentPlan.md 2-2절을 참고하세요.
 */
@Singleton
class ConnectivityMonitor @Inject constructor(@ApplicationContext private val context: Context) {

    private val connectivityManager: ConnectivityManager
        get() = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    val isCellularConnected: Flow<Boolean> = observeTransport(NetworkCapabilities.TRANSPORT_CELLULAR)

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
