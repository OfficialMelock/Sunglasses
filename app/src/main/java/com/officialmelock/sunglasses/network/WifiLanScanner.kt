// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.network

import android.annotation.SuppressLint
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import com.officialmelock.sunglasses.i18n.trNonCompose
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.BufferedInputStream
import java.net.ConnectException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

data class WifiLanContextInfo(
    val isWifiConnected: Boolean,
    val localIpv4: String?,
    val prefixLength: Int,
    val gatewayIp: String?,
    val ssid: String?,
    val wifiNetwork: Network?
)

data class WifiScanState(
    val isScanning: Boolean = false,
    val scannedHosts: Int = 0,
    val totalHosts: Int = 0,
    val statusText: String = "",
    val wifiInfo: WifiLanContextInfo? = null,
    val devices: List<DiscoveredLanDevice> = emptyList(),
    val nearbyHotspots: List<NearbyWifiHotspot> = emptyList(),
    val errorMessage: String? = null
)

/**
 * Multi-layer non-root Android 10–15 Wi-Fi LAN & Spy-Camera Discovery Engine.
 * Works reliably on modern Android (incl. Samsung Galaxy Z Flip 6) WITHOUT /proc/net/arp or root
 * by combining:
 * 1. Physical Wi-Fi socket binding (works even while Sunglasses DNS VPN is active!)
 * 2. Parallel TCP liveness sweep (open ports + TCP RST ECONNREFUSED host detection)
 * 3. Deep camera/IoT port probing + RTSP OPTIONS & HTTP banner/title fingerprinting
 * 4. SSDP/UPnP Multicast M-SEARCH + Android NsdManager (mDNS/Bonjour)
 * 5. Nearby Wi-Fi AP Hotspot check for standalone offline/AP spy cameras
 */
class WifiLanScanner(context: Context) {

    private val appContext = context.applicationContext
    private val connectivityManager = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    private val wifiManager = appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
    private val nsdManager = appContext.getSystemService(Context.NSD_SERVICE) as? NsdManager

    private val _state = MutableStateFlow(WifiScanState())
    val state: StateFlow<WifiScanState> = _state.asStateFlow()

    private var activeScanJob: Job? = null

    fun inspectCurrentWifi(): WifiLanContextInfo {
        val cm = connectivityManager ?: return WifiLanContextInfo(false, null, 24, null, null, null)

        @Suppress("DEPRECATION")
        val wifiNet = cm.allNetworks.firstOrNull { net ->
            val caps = cm.getNetworkCapabilities(net)
            caps != null &&
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
                !caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
        }

        if (wifiNet == null) {
            return WifiLanContextInfo(false, null, 24, null, null, null)
        }

        val linkProps = cm.getLinkProperties(wifiNet)
        val ipv4LinkAddr = linkProps?.linkAddresses?.firstOrNull {
            it.address is Inet4Address && !it.address.isLoopbackAddress
        }
        val localIp = ipv4LinkAddr?.address?.hostAddress
        val prefix = ipv4LinkAddr?.prefixLength ?: 24
        val gateway = linkProps?.routes?.firstOrNull { route ->
            route.isDefaultRoute && route.gateway is Inet4Address
        }?.gateway?.hostAddress

        val rawSsid = readCurrentSsid()
        return WifiLanContextInfo(
            isWifiConnected = localIp != null,
            localIpv4 = localIp,
            prefixLength = prefix,
            gatewayIp = gateway,
            ssid = rawSsid,
            wifiNetwork = wifiNet
        )
    }

    @Suppress("DEPRECATION")
    @SuppressLint("MissingPermission")
    private fun readCurrentSsid(): String? {
        return try {
            val info = wifiManager?.connectionInfo ?: return null
            val ssid = info.ssid?.trim()?.removeSurrounding("\"")
            if (ssid.isNullOrBlank() || ssid == "<unknown ssid>") null else ssid
        } catch (_: Exception) {
            null
        }
    }

    @Suppress("DEPRECATION")
    @SuppressLint("MissingPermission")
    fun scanNearbyCameraHotspots(): List<NearbyWifiHotspot> {
        val wm = wifiManager ?: return emptyList()
        return try {
            runCatching { wm.startScan() }
            val results = wm.scanResults ?: emptyList()
            val mapped = results.mapNotNull { sr ->
                val bssid = sr.BSSID?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val ssid = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    sr.wifiSsid?.toString()?.removeSurrounding("\"") ?: ""
                } else {
                    sr.SSID.orEmpty()
                }
                WifiCameraClassifier.classifyNearbyHotspot(
                    ssid = ssid,
                    bssid = bssid,
                    rssi = sr.level,
                    frequencyMhz = sr.frequency
                )
            }.distinctBy { it.bssid }
                .sortedWith(
                    compareBy<NearbyWifiHotspot> { it.risk.sortPriority }
                        .thenByDescending { it.rssi }
                )

            _state.value = _state.value.copy(nearbyHotspots = mapped)
            mapped
        } catch (_: SecurityException) {
            emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun startLanScan(scope: CoroutineScope) {
        activeScanJob?.cancel()

        val wifiInfo = inspectCurrentWifi()
        // Always refresh nearby hotspots too (works even if not joined to a Wi-Fi!)
        val hotspots = scanNearbyCameraHotspots()

        if (!wifiInfo.isWifiConnected || wifiInfo.localIpv4 == null || wifiInfo.wifiNetwork == null) {
            _state.value = _state.value.copy(
                isScanning = false,
                wifiInfo = wifiInfo,
                nearbyHotspots = hotspots,
                statusText = trNonCompose("Kein aktives WLAN verbunden", "No active Wi-Fi connected"),
                errorMessage = trNonCompose(
                    "Verbinde dich zuerst mit dem WLAN, das du auf versteckte Kameras & Geräte prüfen möchtest.",
                    "Connect to the Wi-Fi network you want to inspect for hidden cameras & devices first."
                )
            )
            return
        }

        val hosts = WifiCameraClassifier.buildSubnetHosts(wifiInfo.localIpv4, wifiInfo.prefixLength)
        val ssidLabel = wifiInfo.ssid ?: trNonCompose("WLAN", "Wi-Fi")
        _state.value = WifiScanState(
            isScanning = true,
            scannedHosts = 0,
            totalHosts = hosts.size,
            statusText = trNonCompose(
                "Starte 4-Stufen-Scan in $ssidLabel (${hosts.size} Adressen)...",
                "Starting 4-stage scan on $ssidLabel (${hosts.size} addresses)..."
            ),
            wifiInfo = wifiInfo,
            devices = emptyList(),
            nearbyHotspots = hotspots,
            errorMessage = null
        )

        activeScanJob = scope.launch(Dispatchers.IO) {
            val ssdpHints = ConcurrentHashMap<String, MutableList<String>>()
            val mdnsHints = ConcurrentHashMap<String, MutableList<String>>()
            val mdnsNames = ConcurrentHashMap<String, String>()
            val discoveredMap = ConcurrentHashMap<String, DiscoveredLanDevice>()
            val multicastLock = acquireMulticastLock()
            val activeNsdListeners = startMdnsDiscovery(mdnsHints, mdnsNames)

            try {
                // Launch SSDP / UPnP Multicast M-SEARCH concurrently with TCP subnet sweep
                val ssdpJob = launch {
                    runSsdpDiscovery(wifiInfo.wifiNetwork, ssdpHints)
                }

                val scannedCounter = AtomicInteger(0)
                val semaphore = Semaphore(56)

                coroutineScope {
                    hosts.map { ip ->
                        async {
                            semaphore.withPermit {
                                if (!isActive) return@withPermit
                                val isSelf = ip == wifiInfo.localIpv4
                                val isGw = ip == wifiInfo.gatewayIp

                                val aliveAndInitialPorts = if (isSelf) {
                                    emptyList<Int>() to true
                                } else {
                                    quickLivenessProbe(ip, wifiInfo.wifiNetwork)
                                }

                                val done = scannedCounter.incrementAndGet()
                                if (aliveAndInitialPorts.second || isGw || ssdpHints.containsKey(ip) || mdnsHints.containsKey(ip)) {
                                    val device = inspectAliveHost(
                                        ip = ip,
                                        wifiNetwork = wifiInfo.wifiNetwork,
                                        initialOpenPorts = aliveAndInitialPorts.first,
                                        ssdpHints = ssdpHints[ip].orEmpty(),
                                        mdnsHints = mdnsHints[ip].orEmpty(),
                                        mdnsName = mdnsNames[ip],
                                        isThisDevice = isSelf,
                                        isGateway = isGw
                                    )
                                    discoveredMap[ip] = device
                                }

                                if (done % 6 == 0 || done == hosts.size || discoveredMap.containsKey(ip)) {
                                    publishProgress(done, hosts.size, discoveredMap)
                                }
                            }
                        }
                    }.awaitAll()
                }

                // Give SSDP/mDNS a brief final moment and re-enrich any newly arrived UPnP/mDNS hosts
                ssdpJob.join()
                delay(250L)

                val extraIps = (ssdpHints.keys + mdnsHints.keys)
                    .filter { it.startsWith(wifiInfo.localIpv4.substringBeforeLast(".") + ".") }
                extraIps.forEach { ip ->
                    if (!discoveredMap.containsKey(ip) || !ssdpHints[ip].isNullOrEmpty() || !mdnsHints[ip].isNullOrEmpty()) {
                        val existing = discoveredMap[ip]
                        val updated = inspectAliveHost(
                            ip = ip,
                            wifiNetwork = wifiInfo.wifiNetwork,
                            initialOpenPorts = existing?.openPorts.orEmpty(),
                            ssdpHints = ssdpHints[ip].orEmpty(),
                            mdnsHints = mdnsHints[ip].orEmpty(),
                            mdnsName = mdnsNames[ip],
                            isThisDevice = ip == wifiInfo.localIpv4,
                            isGateway = ip == wifiInfo.gatewayIp
                        )
                        discoveredMap[ip] = updated
                    }
                }

                val sorted = sortDevices(discoveredMap.values)
                val camCount = sorted.count { it.risk == LanDeviceRisk.SUSPICIOUS_CAMERA }
                val iotCount = sorted.count { it.risk == LanDeviceRisk.UNKNOWN_IOT }
                val summary = when {
                    camCount > 0 -> trNonCompose(
                        "$camCount mögliche Kamera(s) & ${sorted.size} Geräte im WLAN gefunden!",
                        "$camCount possible camera(s) & ${sorted.size} devices found on Wi-Fi!"
                    )
                    iotCount > 0 -> trNonCompose(
                        "${sorted.size} Geräte gefunden ($iotCount unbekannte IoT-Geräte prüfen)",
                        "${sorted.size} devices found (inspect $iotCount unknown IoT devices)"
                    )
                    else -> trNonCompose(
                        "${sorted.size} Geräte im WLAN gefunden – keine auffälligen IP-Kameras erkannt.",
                        "${sorted.size} devices found on Wi-Fi – no suspicious IP cameras detected."
                    )
                }
                _state.value = _state.value.copy(
                    isScanning = false,
                    scannedHosts = hosts.size,
                    totalHosts = hosts.size,
                    statusText = summary,
                    devices = sorted
                )
            } catch (_: CancellationException) {
                _state.value = _state.value.copy(
                    isScanning = false,
                    statusText = trNonCompose("Scan abgebrochen.", "Scan canceled.")
                )
            } catch (e: Exception) {
                _state.value = _state.value.copy(
                    isScanning = false,
                    statusText = trNonCompose("WLAN-Scan fehlgeschlagen.", "Wi-Fi scan failed."),
                    errorMessage = e.message ?: trNonCompose("Unbekannter Netzwerkfehler.", "Unknown network error.")
                )
            } finally {
                stopMdnsDiscovery(activeNsdListeners)
                releaseMulticastLock(multicastLock)
            }
        }
    }

    fun stopScan() {
        activeScanJob?.cancel()
        activeScanJob = null
        _state.value = _state.value.copy(isScanning = false)
    }

    private fun publishProgress(
        done: Int,
        total: Int,
        map: ConcurrentHashMap<String, DiscoveredLanDevice>
    ) {
        val sorted = sortDevices(map.values)
        _state.value = _state.value.copy(
            scannedHosts = done,
            totalHosts = total,
            statusText = trNonCompose(
                "Prüfe Netzwerk ($done / $total) · ${sorted.size} Geräte erkannt...",
                "Scanning network ($done / $total) · ${sorted.size} devices found..."
            ),
            devices = sorted
        )
    }

    private fun sortDevices(values: Collection<DiscoveredLanDevice>): List<DiscoveredLanDevice> {
        return values.sortedWith(
            compareBy<DiscoveredLanDevice> { it.risk.sortPriority }
                .thenBy { ipToLong(it.ip) }
        )
    }

    /**
     * Fast non-root host liveness check:
     * - TCP connect success -> host ALIVE & port OPEN
     * - TCP ConnectException ("Connection refused" / RST) -> host ALIVE even if all ports are closed!
     * - Fallback: InetAddress.isReachable (ICMP/TCP echo)
     */
    private fun quickLivenessProbe(ip: String, wifiNetwork: Network): Pair<List<Int>, Boolean> {
        val openPorts = mutableListOf<Int>()
        var sawRstAlive = false

        // Probe top 3 fast ports (HTTP 80, RTSP 554, HTTPS 443) — alive hosts respond with SYN-ACK or RST in <15ms!
        val fastPorts = intArrayOf(80, 554, 443, 34567)
        for (port in fastPorts) {
            when (probeTcpPort(ip, port, wifiNetwork, timeoutMs = 210)) {
                TcpProbeOutcome.OPEN -> {
                    openPorts.add(port)
                    return openPorts to true
                }
                TcpProbeOutcome.REFUSED_ALIVE -> {
                    sawRstAlive = true
                    break // Confirmed alive via TCP RST! No need to waste more timeouts in liveness phase.
                }
                TcpProbeOutcome.TIMEOUT_OR_UNREACHABLE -> Unit
            }
        }

        if (sawRstAlive) {
            return openPorts to true
        }

        // Last quick check via ICMP / echo for silent devices that drop TCP packets
        val icmpAlive = try {
            InetAddress.getByName(ip).isReachable(160)
        } catch (_: Exception) {
            false
        }
        return openPorts to icmpAlive
    }

    private fun inspectAliveHost(
        ip: String,
        wifiNetwork: Network,
        initialOpenPorts: List<Int>,
        ssdpHints: List<String>,
        mdnsHints: List<String>,
        mdnsName: String?,
        isThisDevice: Boolean,
        isGateway: Boolean
    ): DiscoveredLanDevice {
        if (isThisDevice) {
            return WifiCameraClassifier.classifyLanDevice(
                ip = ip,
                hostname = Build.MODEL,
                openPorts = emptyList(),
                serviceHints = emptyList(),
                bannerSummary = "${Build.MANUFACTURER} ${Build.MODEL}",
                isThisDevice = true
            )
        }

        val openPorts = LinkedHashSet<Int>(initialOpenPorts)
        val deepPorts = intArrayOf(
            554, 8554, 34567, 37777, 8899, 8000, 1935, 5000,
            80, 443, 8080, 8081, 23, 22, 53, 445, 5357, 62078, 8008, 5555
        )
        for (port in deepPorts) {
            if (port in openPorts) continue
            if (probeTcpPort(ip, port, wifiNetwork, timeoutMs = 240) == TcpProbeOutcome.OPEN) {
                openPorts.add(port)
            }
        }

        // Verify RTSP camera stream banner on port 554 / 8554
        var rtspConfirmed = false
        var rtspBanner: String? = null
        val rtspPort = when {
            554 in openPorts -> 554
            8554 in openPorts -> 8554
            else -> null
        }
        if (rtspPort != null) {
            val probe = probeRtspBanner(ip, rtspPort, wifiNetwork)
            if (probe != null) {
                rtspConfirmed = true
                rtspBanner = probe
            }
        }

        // Grab HTTP server/title banner on port 80 / 8080 / 8081 / 8000
        var httpBanner: String? = null
        val httpPort = listOf(80, 8080, 8081, 8000).firstOrNull { it in openPorts }
        if (httpPort != null) {
            httpBanner = probeHttpBanner(ip, httpPort, wifiNetwork)
        }

        // Reverse DNS hostname (e.g. "esp-42a1.fritz.box", "Tapo-C200.local")
        val reverseHost = try {
            val addr = InetAddress.getByName(ip)
            addr.canonicalHostName?.takeIf { it.isNotBlank() && it != ip }
        } catch (_: Exception) {
            null
        }

        val resolvedName = mdnsName ?: reverseHost
        val allHints = (ssdpHints + mdnsHints).distinct()
        val combinedBanner = listOfNotNull(rtspBanner, httpBanner, ssdpHints.firstOrNull())
            .distinct()
            .joinToString(" · ")
            .takeIf { it.isNotBlank() }

        return WifiCameraClassifier.classifyLanDevice(
            ip = ip,
            hostname = resolvedName,
            openPorts = openPorts.toList(),
            serviceHints = allHints,
            bannerSummary = combinedBanner,
            rtspConfirmed = rtspConfirmed,
            isThisDevice = false,
            isGateway = isGateway
        )
    }

    private enum class TcpProbeOutcome { OPEN, REFUSED_ALIVE, TIMEOUT_OR_UNREACHABLE }

    private fun probeTcpPort(
        ip: String,
        port: Int,
        wifiNetwork: Network,
        timeoutMs: Int
    ): TcpProbeOutcome {
        var socket: Socket? = null
        return try {
            socket = Socket()
            try {
                wifiNetwork.bindSocket(socket)
            } catch (_: Exception) {
                // Fallback to default routing if bindSocket restricted
            }
            socket.connect(InetSocketAddress(ip, port), timeoutMs)
            TcpProbeOutcome.OPEN
        } catch (e: ConnectException) {
            val msg = e.message?.lowercase().orEmpty()
            // ECONNREFUSED means the target device actively replied with TCP RST -> host IS alive!
            if (msg.contains("refused") || msg.contains("econnrefused")) {
                TcpProbeOutcome.REFUSED_ALIVE
            } else {
                TcpProbeOutcome.TIMEOUT_OR_UNREACHABLE
            }
        } catch (_: Exception) {
            TcpProbeOutcome.TIMEOUT_OR_UNREACHABLE
        } finally {
            runCatching { socket?.close() }
        }
    }

    private fun probeRtspBanner(ip: String, port: Int, wifiNetwork: Network): String? {
        var socket: Socket? = null
        return try {
            socket = Socket()
            runCatching { wifiNetwork.bindSocket(socket) }
            socket.connect(InetSocketAddress(ip, port), 350)
            socket.soTimeout = 450
            val req = "OPTIONS rtsp://$ip:$port/ RTSP/1.0\r\nCSeq: 1\r\nUser-Agent: Sunglasses-Scan\r\n\r\n"
            socket.getOutputStream().write(req.toByteArray(Charsets.US_ASCII))
            socket.getOutputStream().flush()
            val buf = ByteArray(1024)
            val read = BufferedInputStream(socket.getInputStream()).read(buf)
            if (read <= 0) return null
            val text = String(buf, 0, read, Charsets.UTF_8)
            if (!text.startsWith("RTSP/", ignoreCase = true)) return null
            val server = Regex("(?im)^Server:\\s*(.+)$").find(text)?.groupValues?.getOrNull(1)?.trim()
            if (!server.isNullOrBlank()) "RTSP ($server)" else "RTSP-Kamera-Stream"
        } catch (_: Exception) {
            null
        } finally {
            runCatching { socket?.close() }
        }
    }

    private fun probeHttpBanner(ip: String, port: Int, wifiNetwork: Network): String? {
        var socket: Socket? = null
        return try {
            socket = Socket()
            runCatching { wifiNetwork.bindSocket(socket) }
            socket.connect(InetSocketAddress(ip, port), 350)
            socket.soTimeout = 450
            val req = "GET / HTTP/1.0\r\nHost: $ip\r\nConnection: close\r\n\r\n"
            socket.getOutputStream().write(req.toByteArray(Charsets.US_ASCII))
            socket.getOutputStream().flush()
            val buf = ByteArray(4096)
            val input = BufferedInputStream(socket.getInputStream())
            var total = 0
            while (total < buf.size) {
                val n = input.read(buf, total, buf.size - total)
                if (n <= 0) break
                total += n
            }
            if (total <= 0) return null
            WifiCameraClassifier.parseHttpBanner(String(buf, 0, total, Charsets.UTF_8))
        } catch (_: Exception) {
            null
        } finally {
            runCatching { socket?.close() }
        }
    }

    /**
     * Broadcasts UPnP / SSDP M-SEARCH to 239.255.255.250:1900 to uncover IP cameras,
     * Smart TVs, routers, and media servers that advertise via UPnP.
     */
    private fun runSsdpDiscovery(
        wifiNetwork: Network,
        hintsOut: ConcurrentHashMap<String, MutableList<String>>
    ) {
        var socket: DatagramSocket? = null
        try {
            socket = DatagramSocket()
            runCatching { wifiNetwork.bindSocket(socket) }
            socket.soTimeout = 400
            val mSearch = (
                "M-SEARCH * HTTP/1.1\r\n" +
                    "HOST: 239.255.255.250:1900\r\n" +
                    "MAN: \"ssdp:discover\"\r\n" +
                    "MX: 2\r\n" +
                    "ST: ssdp:all\r\n\r\n"
                ).toByteArray(Charsets.US_ASCII)

            val group = InetAddress.getByName("239.255.255.250")
            socket.send(DatagramPacket(mSearch, mSearch.size, group, 1900))
            // Send twice for UDP reliability
            socket.send(DatagramPacket(mSearch, mSearch.size, group, 1900))

            val deadline = System.currentTimeMillis() + 2_200L
            val recvBuf = ByteArray(2048)
            while (System.currentTimeMillis() < deadline) {
                val packet = DatagramPacket(recvBuf, recvBuf.size)
                try {
                    socket.receive(packet)
                    val senderIp = packet.address?.hostAddress ?: continue
                    val payload = String(packet.data, 0, packet.length, Charsets.UTF_8)
                    val server = Regex("(?im)^SERVER:\\s*(.+)$").find(payload)?.groupValues?.getOrNull(1)?.trim()
                    val st = Regex("(?im)^ST:\\s*(.+)$").find(payload)?.groupValues?.getOrNull(1)?.trim()
                    val summary = listOfNotNull(server, st?.takeIf { !it.equals("upnp:rootdevice", ignoreCase = true) })
                        .joinToString(" · ")
                        .take(90)
                    if (summary.isNotBlank()) {
                        hintsOut.computeIfAbsent(senderIp) { mutableListOf() }.add("UPnP: $summary")
                    }
                } catch (_: Exception) {
                    // Socket timeout iteration
                }
            }
        } catch (_: Exception) {
            // Multicast blocked on guest Wi-Fi (AP isolation) -> ignore cleanly
        } finally {
            runCatching { socket?.close() }
        }
    }

    private fun startMdnsDiscovery(
        mdnsHints: ConcurrentHashMap<String, MutableList<String>>,
        mdnsNames: ConcurrentHashMap<String, String>
    ): List<NsdManager.DiscoveryListener> {
        val manager = nsdManager ?: return emptyList()
        val serviceTypes = listOf(
            "_rtsp._tcp.",
            "_http._tcp.",
            "_hap._tcp.",
            "_airplay._tcp.",
            "_googlecast._tcp."
        )
        val listeners = mutableListOf<NsdManager.DiscoveryListener>()

        serviceTypes.forEach { serviceType ->
            val listener = object : NsdManager.DiscoveryListener {
                override fun onDiscoveryStarted(regType: String) = Unit
                override fun onDiscoveryStopped(serviceType: String) = Unit
                override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                    runCatching { manager.stopServiceDiscovery(this) }
                }
                override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
                override fun onServiceLost(service: NsdServiceInfo) = Unit

                @Suppress("DEPRECATION")
                override fun onServiceFound(service: NsdServiceInfo) {
                    runCatching {
                        manager.resolveService(service, object : NsdManager.ResolveListener {
                            override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = Unit
                            override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                                val hostIp = serviceInfo.host?.hostAddress ?: return
                                val name = serviceInfo.serviceName?.trim().orEmpty()
                                if (name.isNotBlank()) {
                                    mdnsNames.putIfAbsent(hostIp, name)
                                }
                                mdnsHints.computeIfAbsent(hostIp) { mutableListOf() }
                                    .add("mDNS: $name (${serviceInfo.serviceType})")
                            }
                        })
                    }
                }
            }
            try {
                manager.discoverServices(serviceType, NsdManager.PROTOCOL_DNS_SD, listener)
                listeners.add(listener)
            } catch (_: Exception) {
                // Ignore NSD slot limits
            }
        }
        return listeners
    }

    private fun stopMdnsDiscovery(listeners: List<NsdManager.DiscoveryListener>) {
        val manager = nsdManager ?: return
        listeners.forEach { listener ->
            runCatching { manager.stopServiceDiscovery(listener) }
        }
    }

    private fun acquireMulticastLock(): WifiManager.MulticastLock? {
        return try {
            wifiManager?.createMulticastLock("SunglassesLanCameraScan")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun releaseMulticastLock(lock: WifiManager.MulticastLock?) {
        runCatching {
            if (lock?.isHeld == true) lock.release()
        }
    }

    private fun ipToLong(ip: String): Long {
        val parts = ip.split(".")
        if (parts.size != 4) return 0L
        return parts.fold(0L) { acc, part -> (acc shl 8) or (part.toLongOrNull() ?: 0L) }
    }
}
