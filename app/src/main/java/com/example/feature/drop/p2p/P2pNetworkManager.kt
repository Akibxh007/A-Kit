package com.example.feature.drop.p2p

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.net.wifi.WifiNetworkSpecifier
import android.net.wifi.p2p.WifiP2pManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import com.example.feature.drop.DropOfflineWifiManager
import com.example.feature.drop.LocalNetworkUtils
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

data class P2pHotspotStartResult(
    val ssid: String,
    val password: String,
    val is5Ghz: Boolean,
)

data class P2pBoundNetwork(
    val network: Network,
    val gatewayIp: String?,
)

/**
 * Offline Wi-Fi transport, Local-Only Hotspot, `WifiNetworkSpecifier` auto-connect,
 * `NsdManager` (`_akitp2p._tcp.`) beacon/discovery, Wi-Fi Direct peer radar, and `WifiLock`.
 *
 * Strictly zero Google Play Services and zero internet requirements.
 */
object P2pNetworkManager {

    const val NSD_SERVICE_TYPE = "_akitp2p._tcp."
    private const val NSD_SERVICE_PREFIX = "AKitP2P-"

    private var hotspotReservation: WifiManager.LocalOnlyHotspotReservation? = null
    private var specifierCallback: ConnectivityManager.NetworkCallback? = null
    private var wifiLock: WifiManager.WifiLock? = null

    private var nsdManager: NsdManager? = null
    private var nsdRegistrationListener: NsdManager.RegistrationListener? = null
    private var nsdDiscoveryListener: NsdManager.DiscoveryListener? = null

    private var p2pManager: WifiP2pManager? = null
    private var p2pChannel: WifiP2pManager.Channel? = null
    private var p2pReceiver: BroadcastReceiver? = null
    private var p2pAppContext: Context? = null

    private val discoveredMap = ConcurrentHashMap<String, P2pDiscoveredPeer>()

    @Volatile
    var activeBoundNetwork: Network? = null
        private set

    @Volatile
    var activeBoundGatewayIp: String? = null
        private set

    @Volatile
    var isHotspotActive: Boolean = false
        private set

    @SuppressLint("MissingPermission")
    fun startLocalOnlyHotspot(
        context: Context,
        onStarted: (P2pHotspotStartResult) -> Unit,
        onStopped: () -> Unit,
        onError: (String) -> Unit,
    ) {
        val app = context.applicationContext
        if (!FastP2pPermissions.hasWifiDiscoveryPermission(app)) {
            onError("Grant Nearby Wi-Fi / Location permission to start an offline hotspot.")
            return
        }
        val wm = app.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        if (wm == null) {
            onError("Wi-Fi hardware is unavailable.")
            return
        }
        stopLocalOnlyHotspot()
        val prefers5Ghz = runCatching { wm.is5GHzBandSupported }.getOrDefault(false)
        val callback = object : WifiManager.LocalOnlyHotspotCallback() {
            override fun onStarted(reservation: WifiManager.LocalOnlyHotspotReservation) {
                hotspotReservation = reservation
                isHotspotActive = true
                onStarted(extractHotspotDetails(reservation))
            }

            override fun onStopped() {
                hotspotReservation = null
                isHotspotActive = false
                onStopped()
            }

            override fun onFailed(reason: Int) {
                hotspotReservation = null
                isHotspotActive = false
                val msg = when (reason) {
                    ERROR_INCOMPATIBLE_MODE ->
                        "Portable Hotspot is already ON — sharing via your active hotspot/LAN IP."
                    ERROR_TETHERING_DISALLOWED ->
                        "Offline Hotspot restricted by ROM — falling back to current Wi-Fi/Hotspot IP."
                    ERROR_NO_CHANNEL ->
                        "Wi-Fi channel busy — falling back to active Wi-Fi/Hotspot IP."
                    else ->
                        "Local-Only Hotspot unavailable (code $reason) — using active Wi-Fi/Hotspot IP."
                }
                onError(msg)
            }
        }
        val mainHandler = Handler(Looper.getMainLooper())
        try {
            // Explicitly prefer 5 GHz band on Android 13+ when supported by hardware;
            // fall back cleanly to standard auto-band startLocalOnlyHotspot() if unsupported/rejected.
            val startedWith5Ghz = if (prefers5Ghz && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                tryStartLocalOnlyHotspot5Ghz(wm, app, callback, mainHandler)
            } else {
                false
            }
            if (!startedWith5Ghz) {
                wm.startLocalOnlyHotspot(callback, mainHandler)
            }
        } catch (se: SecurityException) {
            onError("Permission required for Local-Only Hotspot. Using active Wi-Fi/Hotspot IP.")
        } catch (t: Throwable) {
            onError("Hotspot unavailable (${t.message ?: "OEM limit"}). Using active Wi-Fi/Hotspot IP.")
        }
    }

    /**
     * Attempts to launch a 5 GHz Local-Only Hotspot via `SoftApConfiguration` on Android 13+
     * (using reflection so public compile SDK builds cleanly). Returns `false` if unavailable
     * or rejected so the caller immediately falls back to auto-band 2.4/5 GHz.
     */
    private fun tryStartLocalOnlyHotspot5Ghz(
        wm: WifiManager,
        context: Context,
        callback: WifiManager.LocalOnlyHotspotCallback,
        handler: Handler,
    ): Boolean {
        return runCatching {
            val builderClass = Class.forName("android.net.wifi.SoftApConfiguration\$Builder")
            val builder = builderClass.getDeclaredConstructor().newInstance()
            // BAND_5GHZ = 2
            builderClass.getMethod("setBand", Int::class.javaPrimitiveType).invoke(builder, 2)
            val softApConfig = builderClass.getMethod("build").invoke(builder)
            val executor = ContextCompat.getMainExecutor(context)
            val startMethod = wm.javaClass.getMethod(
                "startLocalOnlyHotspot",
                softApConfig.javaClass,
                java.util.concurrent.Executor::class.java,
                WifiManager.LocalOnlyHotspotCallback::class.java,
            )
            startMethod.invoke(wm, softApConfig, executor, callback)
            true
        }.getOrElse {
            false
        }
    }

    fun stopLocalOnlyHotspot() {
        runCatching { hotspotReservation?.close() }
        hotspotReservation = null
        isHotspotActive = false
    }

    /**
     * Auto-joins a scanned Local-Only Hotspot via `WifiNetworkSpecifier` (Android 10–16).
     * Keeps the [ConnectivityManager.NetworkCallback] alive across the entire transfer session
     * and binds both sockets and process traffic strictly to the Wi-Fi [Network] so cellular data
     * never hijacks local P2P packets.
     */
    suspend fun awaitHotspotConnection(
        context: Context,
        ssid: String,
        password: String?,
        timeoutMs: Int = 15_000,
    ): Result<P2pBoundNetwork> {
        val app = context.applicationContext
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return Result.failure(
                IllegalStateException("Auto-join requires Android 10+. Join \"$ssid\" in Wi-Fi Settings."),
            )
        }
        val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return Result.failure(IllegalStateException("ConnectivityManager unavailable."))

        // Always clear any stale NetworkCallback and unbind previous process network BEFORE requesting
        disconnectBoundNetwork(app)

        val specBuilder = WifiNetworkSpecifier.Builder().setSsid(ssid)
        if (!password.isNullOrBlank()) {
            specBuilder.setWpa2Passphrase(password)
        }

        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .setNetworkSpecifier(specBuilder.build())
            .build()

        val mainHandler = Handler(Looper.getMainLooper())

        return suspendCancellableCoroutine { cont ->
            val resumed = AtomicBoolean(false)
            var fallbackRunnable: Runnable? = null

            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    activeBoundNetwork = network
                    runCatching { cm.bindProcessToNetwork(network) }
                    val gw = DropOfflineWifiManager.resolveGatewayIpv4(app, network)
                    if (gw != null) {
                        activeBoundGatewayIp = gw
                        if (resumed.compareAndSet(false, true) && cont.isActive) {
                            cont.resume(Result.success(P2pBoundNetwork(network, gw)))
                        }
                    } else {
                        val late = Runnable {
                            val lateGw = DropOfflineWifiManager.resolveGatewayIpv4(app, network)
                            if (resumed.compareAndSet(false, true) && cont.isActive) {
                                cont.resume(Result.success(P2pBoundNetwork(network, lateGw)))
                            }
                        }
                        fallbackRunnable = late
                        mainHandler.postDelayed(late, 1_200L)
                    }
                }

                override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
                    val gw = DropOfflineWifiManager.extractGatewayIpv4(linkProperties)
                    if (gw != null && activeBoundNetwork == network) {
                        activeBoundGatewayIp = gw
                        fallbackRunnable?.let { mainHandler.removeCallbacks(it) }
                        fallbackRunnable = null
                        if (resumed.compareAndSet(false, true) && cont.isActive) {
                            cont.resume(Result.success(P2pBoundNetwork(network, gw)))
                        }
                    }
                }

                override fun onUnavailable() {
                    fallbackRunnable?.let { mainHandler.removeCallbacks(it) }
                    fallbackRunnable = null
                    if (specifierCallback === this) {
                        runCatching { cm.unregisterNetworkCallback(this) }
                        specifierCallback = null
                    }
                    activeBoundNetwork = null
                    activeBoundGatewayIp = null
                    if (resumed.compareAndSet(false, true) && cont.isActive) {
                        cont.resume(
                            Result.failure(
                                IllegalStateException(
                                    "Could not auto-join \"$ssid\". Open Wi-Fi Settings to connect manually.",
                                ),
                            ),
                        )
                    }
                }

                override fun onLost(network: Network) {
                    if (activeBoundNetwork == network) {
                        activeBoundNetwork = null
                        activeBoundGatewayIp = null
                        runCatching { cm.bindProcessToNetwork(null) }
                    }
                }
            }

            specifierCallback = callback
            cont.invokeOnCancellation {
                fallbackRunnable?.let { mainHandler.removeCallbacks(it) }
                fallbackRunnable = null
                if (activeBoundNetwork == null && specifierCallback === callback) {
                    runCatching { cm.unregisterNetworkCallback(callback) }
                    specifierCallback = null
                }
            }

            try {
                cm.requestNetwork(request, callback, timeoutMs)
            } catch (t: Throwable) {
                if (specifierCallback === callback) specifierCallback = null
                if (resumed.compareAndSet(false, true) && cont.isActive) {
                    cont.resume(
                        Result.failure(
                            IllegalStateException("Auto-join unavailable (${t.message ?: "OEM restriction"})."),
                        ),
                    )
                }
            }
        }
    }

    fun disconnectBoundNetwork(context: Context) {
        val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        specifierCallback?.let { cb ->
            runCatching { cm?.unregisterNetworkCallback(cb) }
        }
        specifierCallback = null
        activeBoundNetwork = null
        activeBoundGatewayIp = null
        runCatching { cm?.bindProcessToNetwork(null) }
    }

    fun findActiveWifiNetwork(context: Context): Network? {
        return activeBoundNetwork ?: DropOfflineWifiManager.findActiveWifiNetwork(context)
    }

    fun detectBestLocalIp(preferHotspot: Boolean): String? {
        return if (preferHotspot) {
            LocalNetworkUtils.detectHotspotGatewayIpv4()
                ?: LocalNetworkUtils.detectLocalIpv4Address(preferHotspotInterface = true)
        } else {
            LocalNetworkUtils.detectLocalIpv4Address(preferHotspotInterface = false)
                ?: LocalNetworkUtils.detectHotspotGatewayIpv4()
        }
    }

    fun acquireWifiLock(context: Context) {
        releaseWifiLock()
        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager ?: return
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            WifiManager.WIFI_MODE_FULL_LOW_LATENCY
        } else {
            @Suppress("DEPRECATION")
            WifiManager.WIFI_MODE_FULL_HIGH_PERF
        }
        wifiLock = runCatching {
            wm.createWifiLock(mode, "A-Kit:FastP2pTransfer").apply {
                setReferenceCounted(false)
                acquire()
            }
        }.getOrNull()
    }

    fun releaseWifiLock() {
        runCatching {
            if (wifiLock?.isHeld == true) wifiLock?.release()
        }
        wifiLock = null
    }

    // --- NSD Local Beacon & Discovery (`_akitp2p._tcp.`) ---

    fun registerNsdBeacon(context: Context, deviceName: String, port: Int) {
        unregisterNsdBeacon()
        val mgr = context.applicationContext.getSystemService(Context.NSD_SERVICE) as? NsdManager ?: return
        nsdManager = mgr
        val info = NsdServiceInfo().apply {
            serviceName = "$NSD_SERVICE_PREFIX${deviceName.take(24).replace(" ", "_")}"
            serviceType = NSD_SERVICE_TYPE
            setPort(port)
        }
        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(serviceInfo: NsdServiceInfo) = Unit
            override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = Unit
            override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) = Unit
            override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = Unit
        }
        nsdRegistrationListener = listener
        runCatching { mgr.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener) }
    }

    fun unregisterNsdBeacon() {
        val mgr = nsdManager
        val listener = nsdRegistrationListener
        nsdRegistrationListener = null
        if (mgr != null && listener != null) {
            runCatching { mgr.unregisterService(listener) }
        }
    }

    fun startDiscovery(
        context: Context,
        onPeersChanged: (List<P2pDiscoveredPeer>) -> Unit,
    ) {
        stopDiscovery()
        discoveredMap.clear()
        onPeersChanged(emptyList())

        val app = context.applicationContext
        val mgr = app.getSystemService(Context.NSD_SERVICE) as? NsdManager
        nsdManager = mgr

        if (mgr != null) {
            val discovery = object : NsdManager.DiscoveryListener {
                override fun onDiscoveryStarted(regType: String) = Unit
                override fun onDiscoveryStopped(serviceType: String) = Unit
                override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
                override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit

                override fun onServiceFound(service: NsdServiceInfo) {
                    if (!service.serviceType.contains("akitp2p", ignoreCase = true)) return
                    val resolveListener = object : NsdManager.ResolveListener {
                        override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = Unit
                        override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                            val host = serviceInfo.host?.hostAddress ?: return
                            val port = serviceInfo.port.takeIf { it in 1..65535 } ?: return
                            val label = serviceInfo.serviceName
                                .removePrefix(NSD_SERVICE_PREFIX)
                                .replace("_", " ")
                                .ifBlank { host }
                            val peer = P2pDiscoveredPeer(
                                id = "nsd:$host:$port",
                                name = label,
                                host = host,
                                port = port,
                                source = P2pDiscoverySource.NSD,
                            )
                            discoveredMap[peer.id] = peer
                            onPeersChanged(discoveredMap.values.toList())
                        }
                    }
                    runCatching { mgr.resolveService(service, resolveListener) }
                }

                override fun onServiceLost(service: NsdServiceInfo) {
                    val clean = service.serviceName.removePrefix(NSD_SERVICE_PREFIX).replace("_", " ")
                    discoveredMap.entries.removeAll { it.value.source == P2pDiscoverySource.NSD && it.value.name == clean }
                    onPeersChanged(discoveredMap.values.toList())
                }
            }
            nsdDiscoveryListener = discovery
            runCatching { mgr.discoverServices(NSD_SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, discovery) }
        }

        // Companion Wi-Fi Direct peer scan (only when permissions allow)
        if (FastP2pPermissions.hasWifiDiscoveryPermission(app)) {
            startWifiDirectScan(app, onPeersChanged)
        }
    }

    @SuppressLint("MissingPermission")
    private fun startWifiDirectScan(
        app: Context,
        onPeersChanged: (List<P2pDiscoveredPeer>) -> Unit,
    ) {
        val manager = app.getSystemService(Context.WIFI_P2P_SERVICE) as? WifiP2pManager ?: return
        val channel = manager.initialize(app, Looper.getMainLooper(), null) ?: return
        p2pManager = manager
        p2pChannel = channel
        p2pAppContext = app

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.action == WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION) {
                    runCatching {
                        manager.requestPeers(channel) { peerList ->
                            val entries = peerList?.deviceList.orEmpty()
                            discoveredMap.entries.removeAll { it.value.source == P2pDiscoverySource.WIFI_DIRECT }
                            entries.forEach { dev ->
                                val id = "wfd:${dev.deviceAddress}"
                                discoveredMap[id] = P2pDiscoveredPeer(
                                    id = id,
                                    name = dev.deviceName.orEmpty().ifBlank { "Nearby Android" },
                                    host = dev.deviceAddress.orEmpty(),
                                    port = P2pQrPayload.DEFAULT_P2P_PORT,
                                    source = P2pDiscoverySource.WIFI_DIRECT,
                                )
                            }
                            onPeersChanged(discoveredMap.values.toList())
                        }
                    }
                }
            }
        }
        p2pReceiver = receiver
        runCatching {
            ContextCompat.registerReceiver(
                app,
                receiver,
                IntentFilter(WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            manager.discoverPeers(channel, null)
        }
    }

    fun stopDiscovery() {
        val mgr = nsdManager
        val listener = nsdDiscoveryListener
        nsdDiscoveryListener = null
        if (mgr != null && listener != null) {
            runCatching { mgr.stopServiceDiscovery(listener) }
        }
        val app = p2pAppContext
        val recv = p2pReceiver
        p2pReceiver = null
        if (app != null && recv != null) {
            runCatching { app.unregisterReceiver(recv) }
        }
        p2pManager?.let { m ->
            p2pChannel?.let { c -> runCatching { m.stopPeerDiscovery(c, null) } }
        }
        p2pManager = null
        p2pChannel = null
        p2pAppContext = null
        discoveredMap.clear()
    }

    private fun extractHotspotDetails(
        reservation: WifiManager.LocalOnlyHotspotReservation,
    ): P2pHotspotStartResult {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val softAp = reservation.softApConfiguration
            val ssid = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                softAp.wifiSsid?.bytes?.toString(Charsets.UTF_8)
                    ?.removeSurrounding("\"")
                    ?.takeIf { it.isNotBlank() }
                    ?: @Suppress("DEPRECATION") softAp.ssid?.removeSurrounding("\"").orEmpty()
            } else {
                @Suppress("DEPRECATION") softAp.ssid?.removeSurrounding("\"").orEmpty()
            }.ifBlank { "A-Kit_FastP2P" }
            val pass = softAp.passphrase.orEmpty()
            val is5Ghz = detectSoftAp5Ghz(softAp)
            return P2pHotspotStartResult(ssid = ssid, password = pass, is5Ghz = is5Ghz)
        }
        @Suppress("DEPRECATION")
        val legacy = reservation.wifiConfiguration
        return P2pHotspotStartResult(
            ssid = legacy?.SSID?.removeSurrounding("\"").orEmpty().ifBlank { "A-Kit_FastP2P" },
            password = legacy?.preSharedKey?.removeSurrounding("\"").orEmpty(),
            is5Ghz = false,
        )
    }

    private fun detectSoftAp5Ghz(softAp: Any): Boolean {
        val band5GhzMask = 2 // SoftApConfiguration.BAND_5GHZ
        // Check getBands(): IntArray (API 31+)
        val bandsRes = runCatching {
            val method = softAp.javaClass.getMethod("getBands")
            val arr = method.invoke(softAp) as? IntArray
            arr?.any { (it and band5GhzMask) != 0 } == true
        }.getOrNull()
        if (bandsRes != null) return bandsRes

        // Fallback: check getBand(): Int (API 30)
        return runCatching {
            val method = softAp.javaClass.getMethod("getBand")
            val band = method.invoke(softAp) as? Int
            band != null && (band and band5GhzMask) != 0
        }.getOrDefault(false)
    }
}
