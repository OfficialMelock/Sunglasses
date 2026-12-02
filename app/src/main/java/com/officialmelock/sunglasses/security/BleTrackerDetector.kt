// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.security

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Build
import com.officialmelock.sunglasses.i18n.AppI18n
import com.officialmelock.sunglasses.i18n.trNonCompose
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

enum class TrackerBrand(
    private val displayNameDe: String,
    private val displayNameEn: String,
    val referenceRssiAt1m: Double
) {
    APPLE_AIRTAG("Apple AirTag", "Apple AirTag", -59.0),
    APPLE_FINDMY("Find-My-Tracker (Drittanbieter)", "Find My Tracker (Third-Party)", -59.0),
    SAMSUNG_SMARTTAG("Samsung SmartTag", "Samsung SmartTag", -58.0),
    TILE("Tile Tracker", "Tile Tracker", -60.0),
    GOOGLE_FINDMY("Google Find My Device Tracker", "Google Find My Device Tracker", -59.0),
    OTHER_TRACKER("Bluetooth-Ortungs-Tracker", "Bluetooth Location Tracker", -60.0);

    val displayName: String
        get() = trNonCompose(displayNameDe, displayNameEn)
}

enum class SignalTrend(private val labelDe: String, private val labelEn: String) {
    APPROACHING("↑ Näher", "↑ Closer"),
    MOVING_AWAY("↓ Weiter weg", "↓ Farther"),
    STEADY("→ Stabil", "→ Steady"),
    SIGNAL_LOST("✕ Signal weg", "✕ Signal lost");

    val label: String
        get() = trNonCompose(labelDe, labelEn)
}

data class TrackerClassification(
    val brand: TrackerBrand,
    val isSeparatedFromOwner: Boolean,
    val detailNote: String
)

data class TrackerProximity(
    val label: String,
    val distanceText: String,
    val estimatedMeters: Double,
    val strengthFraction: Float,
    val percent: Int
)

/**
 * Pure JVM outlier-rejecting median + Exponential Moving Average (EMA) RSSI filter.
 * Eliminates the typical ±12..18 dBm 2.4 GHz multipath jitter on smartphones (incl. foldables like
 * Galaxy Z Flip 6) while staying fast enough for walking-speed Geiger-counter homing.
 */
class RssiSignalFilter(initialRssi: Int) {

    private val rawWindow = ArrayDeque<Int>(10)
    private val filteredHistory = ArrayDeque<Int>(30)
    private var emaRssi: Double = initialRssi.coerceIn(-115, -20).toDouble()
    private var consecutiveSpikeDir: Int = 0
    private var peakFiltered: Int = emaRssi.roundToInt()

    init {
        val clamped = initialRssi.coerceIn(-115, -20)
        rawWindow.addLast(clamped)
        filteredHistory.addLast(clamped)
    }

    val currentFilteredRssi: Int
        get() = emaRssi.roundToInt()

    val peakFilteredRssi: Int
        get() = peakFiltered

    val historySnapshot: List<Int>
        get() = filteredHistory.toList()

    fun addSample(rawRssi: Int): Int {
        val clamped = rawRssi.coerceIn(-115, -20)

        // Hampel-style multipath spike rejection: dampen isolated single-packet >14 dBm jumps
        val effectiveSample: Double = if (rawWindow.size >= 3) {
            val sorted = rawWindow.sorted()
            val median = sorted[sorted.size / 2]
            val diff = clamped - median
            if (abs(diff) > 14) {
                val dir = if (diff > 0) 1 else -1
                if (dir == consecutiveSpikeDir) {
                    // Two consecutive samples moved in the same direction -> real movement!
                    consecutiveSpikeDir = 0
                    clamped.toDouble()
                } else {
                    consecutiveSpikeDir = dir
                    median * 0.7 + clamped * 0.3
                }
            } else {
                consecutiveSpikeDir = 0
                clamped.toDouble()
            }
        } else {
            clamped.toDouble()
        }

        if (rawWindow.size >= 9) rawWindow.removeFirst()
        rawWindow.addLast(clamped)

        // Responsive EMA (alpha = 0.35 balances stability & quick homing feedback)
        emaRssi += 0.35 * (effectiveSample - emaRssi)
        val rounded = emaRssi.roundToInt()
        if (rounded > peakFiltered) {
            peakFiltered = rounded
        }
        if (filteredHistory.size >= 30) filteredHistory.removeFirst()
        filteredHistory.addLast(rounded)
        return rounded
    }

    fun resetPeak() {
        peakFiltered = currentFilteredRssi
    }

    fun computeTrend(nowMs: Long, lastSeenMs: Long): SignalTrend {
        if (nowMs - lastSeenMs > 12_000L) return SignalTrend.SIGNAL_LOST
        if (filteredHistory.size < 4) return SignalTrend.STEADY

        val list = filteredHistory.toList()
        val recentCount = minOf(3, list.size / 2)
        val recentAvg = list.takeLast(recentCount).average()
        val prevAvg = list.dropLast(recentCount).takeLast(recentCount).average()
        val delta = recentAvg - prevAvg

        return when {
            delta >= 2.0 -> SignalTrend.APPROACHING
            delta <= -2.0 -> SignalTrend.MOVING_AWAY
            else -> SignalTrend.STEADY
        }
    }
}

data class DetectedBleTracker(
    val address: String,
    val brand: TrackerBrand,
    val deviceName: String?,
    val isSeparatedFromOwner: Boolean,
    val detailNote: String,
    val rssi: Int,
    val rawRssi: Int = rssi,
    val peakRssi: Int = rssi,
    val txPowerDbm: Int? = null,
    val trend: SignalTrend = SignalTrend.STEADY,
    val rssiHistory: List<Int> = listOf(rssi),
    val firstSeenMs: Long,
    val lastSeenMs: Long,
    val sightingCount: Int
) {
    val isPersistentFollowing: Boolean
        get() = (lastSeenMs - firstSeenMs) >= 120_000L && sightingCount >= 6

    val isHighAlert: Boolean
        get() = isPersistentFollowing || (isSeparatedFromOwner && rssi >= -76)

    fun isSignalStale(nowMs: Long): Boolean = (nowMs - lastSeenMs) > 12_000L
}

/**
 * Pure JVM BLE advertisement fingerprint & calibrated proximity engine for detecting hidden
 * tracking tags (Apple AirTag / Third-Party Find My, Samsung SmartTag, Tile, Google FMDN)
 * while strictly filtering out nearby smartphones, laptops, headphones, TVs, and Fast Pair devices.
 */
object BleTrackerClassifier {

    const val COMPANY_ID_APPLE = 0x004C
    const val COMPANY_ID_SAMSUNG = 0x0075

    private val NON_TRACKER_SAMSUNG_KEYWORDS = listOf(
        "galaxy", "buds", "watch", "soundbar", "qled", "oled", "neo qled",
        "frame", "fridge", "washer", "dryer", "flip", "fold", "book", "tab", "tv", "monitor"
    )

    fun classify(
        deviceName: String?,
        manufacturerData: Map<Int, ByteArray>,
        serviceUuidShorts: Set<String>,
        serviceData: Map<String, ByteArray> = emptyMap()
    ): TrackerClassification? {
        val uuidsUpper = serviceUuidShorts.map { it.uppercase(Locale.ROOT) }.toSet()
        val serviceDataUpper = serviceData.mapKeys { it.key.uppercase(Locale.ROOT) }
        val nameLower = deviceName?.trim()?.lowercase(Locale.ROOT).orEmpty()

        // 1. Apple AirTag / Third-Party Find My Tracker (Company ID 0x004C, Type 0x12)
        // Strictly ignore regular iPhones, iPads, MacBooks (deviceTypeBits == 0x00) and AirPods (0x03)!
        val applePayload = manufacturerData[COMPANY_ID_APPLE]
        if (applePayload != null && applePayload.size >= 2) {
            val payloadType = applePayload[0].toInt() and 0xFF
            val payloadLen = applePayload[1].toInt() and 0xFF

            if (payloadType == 0x12) {
                if (payloadLen >= 0x19 && applePayload.size >= 3) {
                    val statusByte = applePayload[2].toInt() and 0xFF
                    val deviceTypeBits = (statusByte and 0x30) ushr 4

                    return when {
                        deviceTypeBits == 0x01 || nameLower.contains("airtag") -> TrackerClassification(
                            brand = TrackerBrand.APPLE_AIRTAG,
                            isSeparatedFromOwner = true,
                            detailNote = trNonCompose(
                                "Apple AirTag im getrennten Ortungsmodus (nicht beim Besitzer-iPhone!)",
                                "Apple AirTag in separated tracking mode (away from owner's iPhone!)"
                            )
                        )
                        deviceTypeBits == 0x02 -> TrackerClassification(
                            brand = TrackerBrand.APPLE_FINDMY,
                            isSeparatedFromOwner = true,
                            detailNote = trNonCompose(
                                "Fremder Apple-Find-My-Tracker (z. B. Chipolo / Pebblebee / Eufy) – getrennt vom Besitzer!",
                                "Third-party Apple Find My tracker (e.g., Chipolo / Pebblebee / Eufy) – separated from owner!"
                            )
                        )
                        // 0x00 = iPhone / iPad / MacBook / Watch; 0x03 = AirPods / Beats -> NOT a tracker!
                        else -> null
                    }
                } else if (payloadLen == 0x02 && nameLower.contains("airtag")) {
                    return TrackerClassification(
                        brand = TrackerBrand.APPLE_AIRTAG,
                        isSeparatedFromOwner = false,
                        detailNote = trNonCompose(
                            "Apple AirTag im Nahbereich seines Besitzer-Geräts erkannt",
                            "Apple AirTag detected near its owner's device"
                        )
                    )
                }
            }
        }

        // 2. Samsung SmartTag / SmartTag2 (Service UUID 0xFD59 or 0xFD5A)
        // Exclude regular Samsung phones, watches, earbuds, TVs & Continuity frames (0x0075 type 0x42).
        val isKnownSamsungConsumerDevice = NON_TRACKER_SAMSUNG_KEYWORDS.any { nameLower.contains(it) }
        if ("FD59" in uuidsUpper || nameLower.contains("smarttag")) {
            return TrackerClassification(
                brand = TrackerBrand.SAMSUNG_SMARTTAG,
                isSeparatedFromOwner = "FD5A" in uuidsUpper,
                detailNote = trNonCompose(
                    "Samsung SmartTag / SmartTag2 BLE-Signal erkannt",
                    "Samsung SmartTag / SmartTag2 BLE beacon detected"
                )
            )
        }
        if ("FD5A" in uuidsUpper && !isKnownSamsungConsumerDevice) {
            val samsungMfg = manufacturerData[COMPANY_ID_SAMSUNG]
            val isContinuityConsumerFrame = samsungMfg != null &&
                samsungMfg.isNotEmpty() &&
                (samsungMfg[0].toInt() and 0xFF) == 0x42

            if (!isContinuityConsumerFrame) {
                val fd5aBytes = serviceDataUpper["FD5A"]
                val stateNibble = if (fd5aBytes != null && fd5aBytes.isNotEmpty()) {
                    (fd5aBytes[0].toInt() and 0xF0) ushr 4
                } else {
                    0x2 // Assume offline finding if payload wasn't stripped/provided
                }
                val isOfflineSeparated = stateNibble in 1..3
                return TrackerClassification(
                    brand = TrackerBrand.SAMSUNG_SMARTTAG,
                    isSeparatedFromOwner = isOfflineSeparated,
                    detailNote = if (isOfflineSeparated) {
                        trNonCompose(
                            "Samsung SmartThings Offline-Ortung (0xFD5A · Status 0x${stateNibble.toString(16).uppercase(Locale.ROOT)}) – SmartTag getrennt vom Besitzer!",
                            "Samsung SmartThings offline finding (0xFD5A · status 0x${stateNibble.toString(16).uppercase(Locale.ROOT)}) – SmartTag separated from owner!"
                        )
                    } else {
                        trNonCompose(
                            "Samsung SmartThings Find Beacon (0xFD5A · Besitzer in Nähe)",
                            "Samsung SmartThings Find beacon (0xFD5A · owner nearby)"
                        )
                    }
                )
            }
        }

        // 3. Tile Tracker (Service UUID 0xFEED / 0xFEEC)
        if ("FEED" in uuidsUpper || "FEEC" in uuidsUpper || nameLower.startsWith("tile")) {
            return TrackerClassification(
                brand = TrackerBrand.TILE,
                isSeparatedFromOwner = true,
                detailNote = trNonCompose(
                    "Tile Bluetooth-Ortungs-Beacon (0xFEED) erkannt",
                    "Tile Bluetooth tracking beacon (0xFEED) detected"
                )
            )
        }

        // 4. Google Find My Device Network (FMDN) — STRICTLY 0xFEAA with FMDN EID frame 0x40 / 0x41!
        // NOTE: 0xFE2C (Google Fast Pair) is intentionally NOT matched because every headset/speaker/phone sends it!
        if ("FEAA" in uuidsUpper || "FEAA" in serviceDataUpper) {
            val feaaData = serviceDataUpper["FEAA"]
            if (feaaData != null && feaaData.isNotEmpty()) {
                val frameType = feaaData[0].toInt() and 0xFF
                if (frameType == 0x40 || frameType == 0x41) {
                    val separated = frameType == 0x41
                    return TrackerClassification(
                        brand = TrackerBrand.GOOGLE_FINDMY,
                        isSeparatedFromOwner = separated,
                        detailNote = if (separated) {
                            trNonCompose(
                                "Google Find-My-Device-Tracker (0xFEAA · UTP-Modus, getrennt vom Besitzer!)",
                                "Google Find My Device tracker (0xFEAA · UTP mode, separated from owner!)"
                            )
                        } else {
                            trNonCompose(
                                "Google Find-My-Device-Tracker (z. B. Moto Tag / Pebblebee / Chipolo FMDN)",
                                "Google Find My Device tracker (e.g., Moto Tag / Pebblebee / Chipolo FMDN)"
                            )
                        }
                    )
                }
                // Non-0x40/0x41 on 0xFEAA = ordinary Eddystone URL/UID/TLM retail beacon -> ignore!
                return null
            } else if (serviceDataUpper.isEmpty()) {
                // Synthetic/truncated UUID-only advertisement fallback
                return TrackerClassification(
                    brand = TrackerBrand.GOOGLE_FINDMY,
                    isSeparatedFromOwner = true,
                    detailNote = trNonCompose(
                        "Google Find-My-Device-Tracker (0xFEAA) erkannt",
                        "Google Find My Device tracker (0xFEAA) detected"
                    )
                )
            }
        }

        // 5. Known standalone third-party tracker UUIDs / names (Chipolo 0xFE65, Pebblebee, Eufy)
        if ("FE65" in uuidsUpper ||
            nameLower.contains("chipolo") ||
            nameLower.contains("pebblebee") ||
            nameLower.contains("eufy smarttrack")
        ) {
            return TrackerClassification(
                brand = TrackerBrand.OTHER_TRACKER,
                isSeparatedFromOwner = true,
                detailNote = trNonCompose(
                    "Drittanbieter-Ortungs-Tracker erkannt",
                    "Third-party location tracker detected"
                )
            )
        }

        return null
    }

    fun extractShortUuid(fullUuid: String): String {
        val clean = fullUuid.trim().uppercase(Locale.ROOT)
        // Standard Bluetooth Base UUID: 0000XXXX-0000-1000-8000-00805F9B34FB
        return if (clean.length >= 8 && clean.startsWith("0000")) {
            clean.substring(4, 8)
        } else {
            clean.take(8)
        }
    }

    /**
     * Calibrated indoor Log-Distance Path Loss proximity estimator.
     * Uses real advertised TX power when present, otherwise per-brand 1m reference RSSI.
     */
    fun estimateProximity(
        filteredRssi: Int,
        brand: TrackerBrand = TrackerBrand.APPLE_AIRTAG,
        txPowerDbm: Int? = null
    ): TrackerProximity {
        val ref1m = if (txPowerDbm != null && txPowerDbm in -30..15) {
            (txPowerDbm - 41.0).coerceIn(-68.0, -50.0)
        } else {
            brand.referenceRssiAt1m
        }

        val pathLossExponent = 2.55
        val meters = 10.0.pow((ref1m - filteredRssi) / (10.0 * pathLossExponent)).coerceIn(0.15, 25.0)
        val fraction = ((filteredRssi + 98f) / 56f).coerceIn(0.04f, 1.0f)
        val percent = (fraction * 100f).roundToInt().coerceIn(4, 100)

        val distanceText = when {
            meters < 0.5 -> trNonCompose("< 0,5 m", "< 0.5 m")
            meters < 10.0 -> String.format(AppI18n.activeLocale(), "~%.1f m", meters)
            else -> "> 10 m"
        }

        val label = when {
            meters < 0.6 -> trNonCompose("Direkt daneben ($distanceText)", "Right next to you ($distanceText)")
            meters < 1.6 -> trNonCompose("Sehr nah ($distanceText)", "Very close ($distanceText)")
            meters < 4.0 -> trNonCompose("Nahbereich ($distanceText)", "Nearby ($distanceText)")
            meters < 8.5 -> trNonCompose("Im Raum / Auto ($distanceText)", "In room / car ($distanceText)")
            else -> trNonCompose("Weiter entfernt ($distanceText)", "Farther away ($distanceText)")
        }

        return TrackerProximity(
            label = label,
            distanceText = distanceText,
            estimatedMeters = meters,
            strengthFraction = fraction,
            percent = percent
        )
    }
}

/**
 * Android BLE Live Scanner tuned for high-responsiveness precision homing on modern Android 12–15
 * devices (including Samsung Galaxy Z Flip 6 with BT 5.3 Extended Advertising & aggressive matching).
 */
class BleTrackerScanner(context: Context) {

    private val bluetoothManager = context.applicationContext.getSystemService(BluetoothManager::class.java)
    private var scanner: BluetoothLeScanner? = null

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _trackers = MutableStateFlow<List<DetectedBleTracker>>(emptyList())
    val trackers: StateFlow<List<DetectedBleTracker>> = _trackers.asStateFlow()

    private val _totalBleDevicesSeen = MutableStateFlow(0)
    val totalBleDevicesSeen: StateFlow<Int> = _totalBleDevicesSeen.asStateFlow()

    private val seenAllAddresses = mutableSetOf<String>()
    private val trackerMap = LinkedHashMap<String, DetectedBleTracker>()
    private val filterMap = HashMap<String, RssiSignalFilter>()

    fun isBluetoothEnabled(): Boolean = bluetoothManager?.adapter?.isEnabled == true

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            processScanResult(result)
        }

        override fun onBatchScanResults(results: MutableList<ScanResult>) {
            results.forEach { processScanResult(it) }
        }

        override fun onScanFailed(errorCode: Int) {
            _isScanning.value = false
        }
    }

    @SuppressLint("MissingPermission")
    fun startScan(): Boolean {
        val adapter = bluetoothManager?.adapter ?: return false
        if (!adapter.isEnabled) return false
        val leScanner = adapter.bluetoothLeScanner ?: return false
        if (_isScanning.value) return true

        scanner = leScanner
        val settingsBuilder = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .setCallbackType(ScanSettings.CALLBACK_TYPE_ALL_MATCHES)
            .setMatchMode(ScanSettings.MATCH_MODE_AGGRESSIVE)
            .setNumOfMatches(ScanSettings.MATCH_NUM_MAX_ADVERTISEMENT)
            .setReportDelay(0L)

        // Enable Bluetooth 5.x Extended Advertisements (SmartTag2 / Google FMDN) on supported chipsets like Z Flip 6
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && adapter.isLeExtendedAdvertisingSupported) {
            settingsBuilder
                .setLegacy(false)
                .setPhy(ScanSettings.PHY_LE_ALL_SUPPORTED)
        }

        return try {
            leScanner.startScan(null, settingsBuilder.build(), scanCallback)
            _isScanning.value = true
            true
        } catch (_: SecurityException) {
            _isScanning.value = false
            false
        } catch (_: Exception) {
            _isScanning.value = false
            false
        }
    }

    @SuppressLint("MissingPermission")
    fun stopScan() {
        if (!_isScanning.value) return
        try {
            scanner?.stopScan(scanCallback)
        } catch (_: Exception) {
            // Safe ignore
        } finally {
            _isScanning.value = false
        }
    }

    fun clearResults() {
        synchronized(trackerMap) {
            trackerMap.clear()
            filterMap.clear()
            seenAllAddresses.clear()
            _trackers.value = emptyList()
            _totalBleDevicesSeen.value = 0
        }
    }

    fun resetPeakForTracker(address: String) {
        synchronized(trackerMap) {
            val filter = filterMap[address] ?: return
            val existing = trackerMap[address] ?: return
            filter.resetPeak()
            trackerMap[address] = existing.copy(peakRssi = filter.peakFilteredRssi)
            publishSortedLocked()
        }
    }

    /**
     * Refreshes staleness / SIGNAL_LOST trends every second so trackers you walk away from
     * visibly decay instead of staying frozen at an old strong RSSI.
     */
    fun refreshStaleness(nowMs: Long = System.currentTimeMillis()) {
        synchronized(trackerMap) {
            var changed = false
            trackerMap.forEach { (addr, tracker) ->
                val filter = filterMap[addr] ?: return@forEach
                val freshTrend = filter.computeTrend(nowMs, tracker.lastSeenMs)
                if (freshTrend != tracker.trend) {
                    trackerMap[addr] = tracker.copy(trend = freshTrend)
                    changed = true
                }
            }
            if (changed) {
                publishSortedLocked()
            }
        }
    }

    private fun processScanResult(result: ScanResult) {
        val address = result.device?.address ?: return
        val record = result.scanRecord ?: return
        val now = System.currentTimeMillis()
        val rawRssi = result.rssi
        if (rawRssi == 127 || rawRssi < -118) return // Invalid BLE RSSI sentinel

        val manufacturerMap = mutableMapOf<Int, ByteArray>()
        val sparse = record.manufacturerSpecificData
        if (sparse != null) {
            for (i in 0 until sparse.size()) {
                val id = sparse.keyAt(i)
                val bytes = sparse.valueAt(i)
                if (bytes != null) {
                    manufacturerMap[id] = bytes
                }
            }
        }

        val serviceShorts = mutableSetOf<String>()
        val serviceDataMap = mutableMapOf<String, ByteArray>()
        record.serviceUuids?.forEach { parcelUuid ->
            serviceShorts.add(BleTrackerClassifier.extractShortUuid(parcelUuid.uuid.toString()))
        }
        record.serviceData?.forEach { (parcelUuid, bytes) ->
            val shortUuid = BleTrackerClassifier.extractShortUuid(parcelUuid.uuid.toString())
            serviceShorts.add(shortUuid)
            if (bytes != null) {
                serviceDataMap[shortUuid] = bytes
            }
        }

        // Extract advertised TX power when available (API 26+ ScanResult or ScanRecord)
        val txPowerFromResult = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            result.txPower != ScanResult.TX_POWER_NOT_PRESENT
        ) {
            result.txPower
        } else {
            null
        }
        val txPowerFromRecord = record.txPowerLevel.takeIf { it != Int.MIN_VALUE && it in -30..15 }
        val txPowerDbm = txPowerFromResult ?: txPowerFromRecord

        val deviceName = record.deviceName

        synchronized(trackerMap) {
            seenAllAddresses.add(address)
            _totalBleDevicesSeen.value = seenAllAddresses.size

            val classified = BleTrackerClassifier.classify(
                deviceName = deviceName,
                manufacturerData = manufacturerMap,
                serviceUuidShorts = serviceShorts,
                serviceData = serviceDataMap
            ) ?: return

            val filter = filterMap[address]
            val filteredRssi = if (filter == null) {
                val created = RssiSignalFilter(rawRssi)
                filterMap[address] = created
                created.currentFilteredRssi
            } else {
                filter.addSample(rawRssi)
            }
            val activeFilter = filterMap[address]!!
            val trend = activeFilter.computeTrend(now, now)

            val existing = trackerMap[address]
            val updated = if (existing == null) {
                DetectedBleTracker(
                    address = address,
                    brand = classified.brand,
                    deviceName = deviceName,
                    isSeparatedFromOwner = classified.isSeparatedFromOwner,
                    detailNote = classified.detailNote,
                    rssi = filteredRssi,
                    rawRssi = rawRssi,
                    peakRssi = activeFilter.peakFilteredRssi,
                    txPowerDbm = txPowerDbm,
                    trend = trend,
                    rssiHistory = activeFilter.historySnapshot,
                    firstSeenMs = now,
                    lastSeenMs = now,
                    sightingCount = 1
                )
            } else {
                existing.copy(
                    brand = classified.brand,
                    deviceName = deviceName ?: existing.deviceName,
                    isSeparatedFromOwner = existing.isSeparatedFromOwner || classified.isSeparatedFromOwner,
                    detailNote = classified.detailNote,
                    rssi = filteredRssi,
                    rawRssi = rawRssi,
                    peakRssi = activeFilter.peakFilteredRssi,
                    txPowerDbm = txPowerDbm ?: existing.txPowerDbm,
                    trend = trend,
                    rssiHistory = activeFilter.historySnapshot,
                    lastSeenMs = now,
                    sightingCount = existing.sightingCount + 1
                )
            }
            trackerMap[address] = updated
            publishSortedLocked()
        }
    }

    private fun publishSortedLocked() {
        val now = System.currentTimeMillis()
        _trackers.value = trackerMap.values.sortedWith(
            compareBy<DetectedBleTracker> { it.isSignalStale(now) }
                .thenByDescending { it.isHighAlert }
                .thenByDescending { it.rssi }
        )
    }
}
