// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.system.OsConstants
import com.officialmelock.sunglasses.MainActivity
import com.officialmelock.sunglasses.R
import com.officialmelock.sunglasses.SunglassesApplication
import com.officialmelock.sunglasses.i18n.trNonCompose
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

data class SystemAdBlockVpnState(
    val isRunning: Boolean = false,
    val isLockdownBlockingInternet: Boolean = false,
    val blockedQueries: Long = 0L,
    val allowedQueries: Long = 0L,
    val recentBlockedDomains: List<String> = emptyList(),
    val upstreamDnsIp: String = "94.140.14.14 (AdGuard DNS)"
)

object VpnShieldController {
    private val _state = MutableStateFlow(SystemAdBlockVpnState())
    val state: StateFlow<SystemAdBlockVpnState> = _state.asStateFlow()

    fun updateRunning(running: Boolean, lockdownEnabled: Boolean = false) {
        _state.value = _state.value.copy(
            isRunning = running,
            isLockdownBlockingInternet = lockdownEnabled
        )
    }

    fun recordBlocked(domain: String) {
        val current = _state.value
        val updatedRecent = (listOf(domain) + current.recentBlockedDomains).distinct().take(15)
        _state.value = current.copy(
            blockedQueries = current.blockedQueries + 1,
            recentBlockedDomains = updatedRecent
        )
    }

    fun recordAllowed() {
        val current = _state.value
        _state.value = current.copy(allowedQueries = current.allowedQueries + 1)
    }
}

/**
 * Local DNS-only split-tunnel VpnService (IPv4 + IPv6) that filters ad, tracker, popunder,
 * and malware DNS lookups across ALL apps on the phone — even while Sunglasses is minimized!
 *
 * Key reliability features:
 * - Intercepts ONLY virtual DNS endpoints (10.111.222.2 & fd00:111:222::2); regular web traffic bypasses TUN natively.
 * - Explicitly binds upstream DNS sockets to the active physical non-VPN network (Wi-Fi/5G) + protect(socket).
 * - Detects Android "Block connections without VPN" (isLockdownEnabled) which breaks any split-tunnel DNS VPN.
 */
class SunglassesAdBlockVpnService : VpnService() {

    companion object {
        const val ACTION_START = "com.officialmelock.sunglasses.vpn.START"
        const val ACTION_STOP = "com.officialmelock.sunglasses.vpn.STOP"

        private const val VPN_IPV4_ADDRESS = "10.111.222.1"
        private const val VPN_IPV4_DNS = "10.111.222.2"
        private const val VPN_IPV6_ADDRESS = "fd00:111:222::1"
        private const val VPN_IPV6_DNS = "fd00:111:222::2"

        // AdGuard Ad-Blocking DNS first (blocks 150,000+ live rotating ad/popunder/tracker domains),
        // with Quad9 & Cloudflare as high-availability fallback!
        private val UPSTREAM_DNS_IPV4 = listOf("94.140.14.14", "94.140.15.15", "9.9.9.9", "1.1.1.1")
        private val UPSTREAM_DNS_IPV6 = listOf("2a10:50c0::ad1:ff", "2a10:50c0::ad2:ff", "2620:fe::fe", "2606:4700:4700::1111")

        private const val NOTIFICATION_CHANNEL_ID = "sunglasses_dns_shield"
        private const val NOTIFICATION_ID = 4401

        fun startService(context: Context) {
            val intent = Intent(context, SunglassesAdBlockVpnService::class.java).apply {
                action = ACTION_START
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stopService(context: Context) {
            val intent = Intent(context, SunglassesAdBlockVpnService::class.java).apply {
                action = ACTION_STOP
            }
            try {
                context.startService(intent)
            } catch (_: Exception) {
                VpnShieldController.updateRunning(false, lockdownEnabled = false)
            }
        }
    }

    private val running = AtomicBoolean(false)
    private var vpnInterface: ParcelFileDescriptor? = null
    private var readerThread: Thread? = null
    private var workerPool: ExecutorService? = null
    private val writeLock = Any()

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return when (intent?.action) {
            ACTION_STOP -> {
                stopVpnTunnel()
                stopSelf()
                START_NOT_STICKY
            }
            else -> {
                startVpnTunnel()
                START_STICKY
            }
        }
    }

    override fun onRevoke() {
        stopVpnTunnel()
        super.onRevoke()
    }

    override fun onDestroy() {
        stopVpnTunnel()
        super.onDestroy()
    }

    private fun startVpnTunnel() {
        val lockdown = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            isLockdownEnabled
        } else {
            false
        }

        if (running.getAndSet(true)) {
            VpnShieldController.updateRunning(true, lockdownEnabled = lockdown)
            return
        }

        createNotificationChannel()
        val notification = buildForegroundNotification(lockdown)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        val builder = Builder()
            .setSession(trNonCompose("Sunglasses Werbeschild", "Sunglasses Ad Shield"))
            .setMtu(16384)
            // IPv4 virtual DNS-only split tunnel
            .addAddress(VPN_IPV4_ADDRESS, 32)
            .addDnsServer(VPN_IPV4_DNS)
            .addRoute(VPN_IPV4_DNS, 32)
            // Allow non-DNS traffic to flow natively over Wi-Fi / 5G without VPN slowdown
            .allowBypass()
            .allowFamily(OsConstants.AF_INET)
            .allowFamily(OsConstants.AF_INET6)
            .setBlocking(true)

        // IPv6 virtual DNS-only split tunnel (prevents IPv6 cellular/Wi-Fi DNS leaks & failures)
        try {
            builder.addAddress(VPN_IPV6_ADDRESS, 128)
            builder.addDnsServer(VPN_IPV6_DNS)
            builder.addRoute(VPN_IPV6_DNS, 128)
        } catch (_: Exception) {
            // Device/kernel without IPv6 TUN support falls back cleanly to IPv4
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            builder.setMetered(false)
        }

        val pfd = try {
            builder.establish()
        } catch (_: Exception) {
            null
        }

        if (pfd == null) {
            running.set(false)
            VpnShieldController.updateRunning(false, lockdownEnabled = false)
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }

        try {
            setUnderlyingNetworks(null)
        } catch (_: Exception) {
            // Ignore on restricted ROMs
        }

        vpnInterface = pfd
        workerPool = Executors.newFixedThreadPool(6)
        VpnShieldController.updateRunning(true, lockdownEnabled = lockdown)

        val adBlocker = (application as SunglassesApplication).adBlockerEngine
        val inputStream = FileInputStream(pfd.fileDescriptor)
        val outputStream = FileOutputStream(pfd.fileDescriptor)

        readerThread = Thread({
            val packetBuffer = ByteArray(32767)
            while (running.get()) {
                val readBytes = try {
                    inputStream.read(packetBuffer)
                } catch (_: Exception) {
                    break
                }
                if (readBytes <= 0) continue

                val parsed = DnsPacketCodec.parseUdpDnsQuery(packetBuffer, readBytes) ?: continue
                workerPool?.execute {
                    handleDnsQuery(parsed, outputStream, adBlocker)
                }
            }
        }, "SunglassesDnsVpnReader").apply {
            isDaemon = true
            start()
        }
    }

    private fun handleDnsQuery(
        query: DnsPacketCodec.ParsedUdpDnsPacket,
        outputStream: FileOutputStream,
        adBlocker: com.officialmelock.sunglasses.browser.AdBlockerEngine
    ) {
        val domain = query.queriedDomain
        val isBlocked = !domain.isNullOrBlank() &&
            (adBlocker.isDomainBlocked(domain) || adBlocker.shouldBlock("https://$domain/"))

        val dnsReplyPayload: ByteArray = if (isBlocked) {
            VpnShieldController.recordBlocked(domain!!)
            DnsPacketCodec.buildNxDomainResponse(query.dnsPayload)
        } else {
            val forwarded = forwardDnsUpstream(query.dnsPayload) ?: return
            VpnShieldController.recordAllowed()
            forwarded
        }

        val responsePacket = DnsPacketCodec.wrapUdpIpResponse(
            ipVersion = query.ipVersion,
            srcIp = query.dstIp,
            dstIp = query.srcIp,
            srcPort = query.dstPort,
            dstPort = query.srcPort,
            payload = dnsReplyPayload
        )

        synchronized(writeLock) {
            if (running.get()) {
                try {
                    outputStream.write(responsePacket)
                } catch (_: Exception) {
                    // TUN closed during teardown
                }
            }
        }
    }

    private fun forwardDnsUpstream(queryPayload: ByteArray): ByteArray? {
        val physicalNetwork = findActivePhysicalNetwork()
        val systemDnsCandidates = getPhysicalNetworkDnsAddresses(physicalNetwork)

        // 1. Try Quad9 & Cloudflare IPv4
        for (ip in UPSTREAM_DNS_IPV4) {
            sendUdpDns(queryPayload, InetAddress.getByName(ip), physicalNetwork)?.let { return it }
        }
        // 2. Try Quad9 & Cloudflare IPv6 (essential on IPv6-only German 5G/LTE networks!)
        for (ip in UPSTREAM_DNS_IPV6) {
            sendUdpDns(queryPayload, InetAddress.getByName(ip), physicalNetwork)?.let { return it }
        }
        // 3. Fallback to active Wi-Fi/Cellular router DNS
        for (addr in systemDnsCandidates) {
            sendUdpDns(queryPayload, addr, physicalNetwork)?.let { return it }
        }
        return null
    }

    private fun sendUdpDns(
        queryPayload: ByteArray,
        serverAddress: InetAddress,
        physicalNetwork: Network?
    ): ByteArray? {
        var socket: DatagramSocket? = null
        return try {
            socket = DatagramSocket()
            protect(socket)
            try {
                physicalNetwork?.bindSocket(socket)
            } catch (_: Exception) {
                // protect(socket) already bypasses VPN routing
            }
            socket.soTimeout = 2000
            val sendPacket = DatagramPacket(queryPayload, queryPayload.size, serverAddress, 53)
            socket.send(sendPacket)

            val recvBuf = ByteArray(4096)
            val recvPacket = DatagramPacket(recvBuf, recvBuf.size)
            socket.receive(recvPacket)
            recvBuf.copyOf(recvPacket.length)
        } catch (_: Exception) {
            null
        } finally {
            try {
                socket?.close()
            } catch (_: Exception) {
                // Ignore
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun findActivePhysicalNetwork(): Network? {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return null
        return try {
            cm.allNetworks.firstOrNull { net ->
                val caps = cm.getNetworkCapabilities(net) ?: return@firstOrNull false
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                    !caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun getPhysicalNetworkDnsAddresses(network: Network?): List<InetAddress> {
        if (network == null) return emptyList()
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return emptyList()
        return try {
            cm.getLinkProperties(network)?.dnsServers?.filter { addr ->
                val host = addr.hostAddress.orEmpty()
                host != VPN_IPV4_DNS && host != VPN_IPV6_DNS
            } ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun stopVpnTunnel() {
        running.set(false)
        VpnShieldController.updateRunning(false, lockdownEnabled = false)
        try {
            vpnInterface?.close()
        } catch (_: Exception) {
            // Ignore
        }
        vpnInterface = null
        workerPool?.shutdownNow()
        workerPool = null
        readerThread?.interrupt()
        readerThread = null
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                trNonCompose("App-übergreifender Werbeblocker", "System-Wide Ad Blocker"),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = trNonCompose(
                    "Zeigt an, wenn der lokale DNS-Werbeblocker im Hintergrund aktiv ist.",
                    "Indicates when the local DNS ad blocker is active in the background."
                )
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildForegroundNotification(lockdownEnabled: Boolean): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, SunglassesAdBlockVpnService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, NOTIFICATION_CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }

        val text = if (lockdownEnabled) {
            trNonCompose(
                "Achtung: 'Verbindungen ohne VPN blockieren' in Android-VPN-Optionen ausschalten!",
                "Warning: Turn OFF 'Block connections without VPN' in Android VPN settings!"
            )
        } else {
            trNonCompose(
                "App-übergreifender Werbe- & Tracker-Filter läuft lokal (IPv4 + IPv6).",
                "System-wide ad & tracker filter running locally (IPv4 + IPv6)."
            )
        }

        return builder
            .setContentTitle(trNonCompose("Netzwerkschutz aktiv", "Network Shield Active"))
            .setContentText(text)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .addAction(
                Notification.Action.Builder(
                    null,
                    trNonCompose("Stoppen", "Stop"),
                    stopIntent
                ).build()
            )
            .build()
    }
}
