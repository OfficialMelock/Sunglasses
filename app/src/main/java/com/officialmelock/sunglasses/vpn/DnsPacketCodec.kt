// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.vpn

import java.nio.ByteBuffer
import java.util.Locale

/**
 * Pure JVM IPv4 + IPv6 / UDP / DNS (RFC 1035, RFC 768, RFC 8200) packet codec
 * for Sunglasses' local DNS-only AdBlock VPN.
 */
object DnsPacketCodec {

    private const val IP_PROTO_UDP = 17
    private const val DNS_PORT = 53
    private const val MIN_IPV4_HEADER_BYTES = 20
    private const val IPV6_HEADER_BYTES = 40
    private const val UDP_HEADER_BYTES = 8
    private const val DNS_HEADER_BYTES = 12

    data class ParsedUdpDnsPacket(
        val ipVersion: Int, // 4 or 6
        val srcIp: ByteArray,
        val dstIp: ByteArray,
        val srcPort: Int,
        val dstPort: Int,
        val dnsPayload: ByteArray,
        val queriedDomain: String?
    )

    /**
     * Parses either an IPv4 or IPv6 UDP/53 DNS query packet read from the Android TUN device.
     */
    fun parseUdpDnsQuery(packet: ByteArray, length: Int = packet.size): ParsedUdpDnsPacket? {
        if (length < MIN_IPV4_HEADER_BYTES + UDP_HEADER_BYTES + DNS_HEADER_BYTES) return null
        return when ((packet[0].toInt() ushr 4) and 0x0F) {
            4 -> parseIpv4UdpDnsQuery(packet, length)
            6 -> parseIpv6UdpDnsQuery(packet, length)
            else -> null
        }
    }

    fun parseIpv4UdpDnsQuery(packet: ByteArray, length: Int = packet.size): ParsedUdpDnsPacket? {
        if (length < MIN_IPV4_HEADER_BYTES + UDP_HEADER_BYTES + DNS_HEADER_BYTES) return null

        val version = (packet[0].toInt() ushr 4) and 0x0F
        if (version != 4) return null

        val ihl = (packet[0].toInt() and 0x0F) * 4
        if (ihl < MIN_IPV4_HEADER_BYTES || length < ihl + UDP_HEADER_BYTES + DNS_HEADER_BYTES) return null

        val protocol = packet[9].toInt() and 0xFF
        if (protocol != IP_PROTO_UDP) return null

        val srcIp = packet.copyOfRange(12, 16)
        val dstIp = packet.copyOfRange(16, 20)

        return parseUdpPayload(
            ipVersion = 4,
            srcIp = srcIp,
            dstIp = dstIp,
            packet = packet,
            udpOffset = ihl,
            totalPacketLength = length
        )
    }

    fun parseIpv6UdpDnsQuery(packet: ByteArray, length: Int = packet.size): ParsedUdpDnsPacket? {
        if (length < IPV6_HEADER_BYTES + UDP_HEADER_BYTES + DNS_HEADER_BYTES) return null

        val version = (packet[0].toInt() ushr 4) and 0x0F
        if (version != 6) return null

        val nextHeader = packet[6].toInt() and 0xFF
        if (nextHeader != IP_PROTO_UDP) return null

        val srcIp = packet.copyOfRange(8, 24)
        val dstIp = packet.copyOfRange(24, 40)

        return parseUdpPayload(
            ipVersion = 6,
            srcIp = srcIp,
            dstIp = dstIp,
            packet = packet,
            udpOffset = IPV6_HEADER_BYTES,
            totalPacketLength = length
        )
    }

    private fun parseUdpPayload(
        ipVersion: Int,
        srcIp: ByteArray,
        dstIp: ByteArray,
        packet: ByteArray,
        udpOffset: Int,
        totalPacketLength: Int
    ): ParsedUdpDnsPacket? {
        val srcPort = ((packet[udpOffset].toInt() and 0xFF) shl 8) or (packet[udpOffset + 1].toInt() and 0xFF)
        val dstPort = ((packet[udpOffset + 2].toInt() and 0xFF) shl 8) or (packet[udpOffset + 3].toInt() and 0xFF)
        if (dstPort != DNS_PORT) return null

        val udpLen = ((packet[udpOffset + 4].toInt() and 0xFF) shl 8) or (packet[udpOffset + 5].toInt() and 0xFF)
        val dnsOffset = udpOffset + UDP_HEADER_BYTES
        val availableDnsBytes = (totalPacketLength - dnsOffset).coerceAtMost(udpLen - UDP_HEADER_BYTES)
        if (availableDnsBytes < DNS_HEADER_BYTES) return null

        val dnsPayload = packet.copyOfRange(dnsOffset, dnsOffset + availableDnsBytes)
        val queriedDomain = extractQueryDomain(dnsPayload)

        return ParsedUdpDnsPacket(
            ipVersion = ipVersion,
            srcIp = srcIp,
            dstIp = dstIp,
            srcPort = srcPort,
            dstPort = dstPort,
            dnsPayload = dnsPayload,
            queriedDomain = queriedDomain
        )
    }

    /**
     * Extracts the primary QNAME from a DNS query payload (RFC 1035 label sequence).
     */
    fun extractQueryDomain(dnsPayload: ByteArray): String? {
        if (dnsPayload.size <= DNS_HEADER_BYTES) return null
        val qdCount = ((dnsPayload[4].toInt() and 0xFF) shl 8) or (dnsPayload[5].toInt() and 0xFF)
        if (qdCount < 1) return null

        var offset = DNS_HEADER_BYTES
        val labels = mutableListOf<String>()
        var safety = 0
        while (offset < dnsPayload.size && safety++ < 128) {
            val labelLen = dnsPayload[offset].toInt() and 0xFF
            if (labelLen == 0) break
            if ((labelLen and 0xC0) != 0) return null
            offset++
            if (offset + labelLen > dnsPayload.size) return null
            labels.add(String(dnsPayload, offset, labelLen, Charsets.US_ASCII))
            offset += labelLen
        }
        if (labels.isEmpty()) return null
        return labels.joinToString(".").lowercase(Locale.ROOT)
    }

    /**
     * Builds an RFC 1035 NXDOMAIN (RCODE=3) response for a blocked domain, preserving
     * Transaction ID, Recursion Desired (RD) bit, and the full Question section.
     */
    fun buildNxDomainResponse(dnsQuery: ByteArray): ByteArray {
        if (dnsQuery.size < DNS_HEADER_BYTES) return dnsQuery

        var offset = DNS_HEADER_BYTES
        while (offset < dnsQuery.size) {
            val len = dnsQuery[offset].toInt() and 0xFF
            offset++
            if (len == 0) break
            offset += len
        }
        val questionEnd = (offset + 4).coerceAtMost(dnsQuery.size)
        val response = dnsQuery.copyOfRange(0, questionEnd)

        val origByte2 = dnsQuery[2].toInt() and 0xFF
        val rdBit = origByte2 and 0x01
        response[2] = (0x80 or rdBit).toByte()
        response[3] = (0x80 or 0x03).toByte() // RA=1, RCODE=3 (NXDOMAIN)

        response[4] = 0
        response[5] = 1
        response[6] = 0
        response[7] = 0
        response[8] = 0
        response[9] = 0
        response[10] = 0
        response[11] = 0

        return response
    }

    fun wrapUdpIpResponse(
        ipVersion: Int,
        srcIp: ByteArray,
        dstIp: ByteArray,
        srcPort: Int,
        dstPort: Int,
        payload: ByteArray
    ): ByteArray {
        return if (ipVersion == 6) {
            wrapUdpIpv6Response(srcIp, dstIp, srcPort, dstPort, payload)
        } else {
            wrapUdpIpv4Response(srcIp, dstIp, srcPort, dstPort, payload)
        }
    }

    fun wrapUdpIpv4Response(
        srcIp: ByteArray,
        dstIp: ByteArray,
        srcPort: Int,
        dstPort: Int,
        payload: ByteArray
    ): ByteArray {
        val udpLength = UDP_HEADER_BYTES + payload.size
        val totalLength = MIN_IPV4_HEADER_BYTES + udpLength
        val buf = ByteBuffer.allocate(totalLength)

        buf.put(0x45.toByte())
        buf.put(0x00.toByte())
        buf.putShort(totalLength.toShort())
        buf.putShort(0.toShort())
        buf.putShort(0x4000.toShort())
        buf.put(64.toByte())
        buf.put(IP_PROTO_UDP.toByte())
        buf.putShort(0.toShort())
        buf.put(srcIp, 0, 4)
        buf.put(dstIp, 0, 4)

        buf.putShort(srcPort.toShort())
        buf.putShort(dstPort.toShort())
        buf.putShort(udpLength.toShort())
        buf.putShort(0.toShort())
        buf.put(payload)

        val packet = buf.array()

        val ipChecksum = computeChecksum(packet, 0, MIN_IPV4_HEADER_BYTES)
        packet[10] = ((ipChecksum ushr 8) and 0xFF).toByte()
        packet[11] = (ipChecksum and 0xFF).toByte()

        val udpChecksum = computeUdpIpv4Checksum(srcIp, dstIp, packet, MIN_IPV4_HEADER_BYTES, udpLength)
        packet[MIN_IPV4_HEADER_BYTES + 6] = ((udpChecksum ushr 8) and 0xFF).toByte()
        packet[MIN_IPV4_HEADER_BYTES + 7] = (udpChecksum and 0xFF).toByte()

        return packet
    }

    fun wrapUdpIpv6Response(
        srcIp: ByteArray,
        dstIp: ByteArray,
        srcPort: Int,
        dstPort: Int,
        payload: ByteArray
    ): ByteArray {
        val udpLength = UDP_HEADER_BYTES + payload.size
        val totalLength = IPV6_HEADER_BYTES + udpLength
        val buf = ByteBuffer.allocate(totalLength)

        // IPv6 Header (40 bytes)
        buf.put(0x60.toByte())
        buf.put(0x00.toByte())
        buf.put(0x00.toByte())
        buf.put(0x00.toByte())
        buf.putShort(udpLength.toShort()) // Payload Length
        buf.put(IP_PROTO_UDP.toByte())    // Next Header = UDP (17)
        buf.put(64.toByte())              // Hop Limit
        buf.put(srcIp, 0, 16)             // Source IPv6
        buf.put(dstIp, 0, 16)             // Destination IPv6

        // UDP Header (8 bytes)
        buf.putShort(srcPort.toShort())
        buf.putShort(dstPort.toShort())
        buf.putShort(udpLength.toShort())
        buf.putShort(0.toShort())
        buf.put(payload)

        val packet = buf.array()
        val udpChecksum = computeUdpIpv6Checksum(srcIp, dstIp, packet, IPV6_HEADER_BYTES, udpLength)
        packet[IPV6_HEADER_BYTES + 6] = ((udpChecksum ushr 8) and 0xFF).toByte()
        packet[IPV6_HEADER_BYTES + 7] = (udpChecksum and 0xFF).toByte()

        return packet
    }

    fun computeChecksum(data: ByteArray, offset: Int, length: Int): Int {
        var sum = 0L
        var i = offset
        val end = offset + length
        while (i + 1 < end) {
            val word = ((data[i].toInt() and 0xFF) shl 8) or (data[i + 1].toInt() and 0xFF)
            sum += word
            i += 2
        }
        if (i < end) {
            sum += (data[i].toInt() and 0xFF) shl 8
        }
        while ((sum ushr 16) != 0L) {
            sum = (sum and 0xFFFF) + (sum ushr 16)
        }
        return (sum.inv() and 0xFFFF).toInt()
    }

    private fun computeUdpIpv4Checksum(
        srcIp: ByteArray,
        dstIp: ByteArray,
        packet: ByteArray,
        udpOffset: Int,
        udpLength: Int
    ): Int {
        var sum = 0L
        sum += ((srcIp[0].toInt() and 0xFF) shl 8) or (srcIp[1].toInt() and 0xFF)
        sum += ((srcIp[2].toInt() and 0xFF) shl 8) or (srcIp[3].toInt() and 0xFF)
        sum += ((dstIp[0].toInt() and 0xFF) shl 8) or (dstIp[1].toInt() and 0xFF)
        sum += ((dstIp[2].toInt() and 0xFF) shl 8) or (dstIp[3].toInt() and 0xFF)
        sum += IP_PROTO_UDP.toLong()
        sum += udpLength.toLong()
        return finalizeUdpChecksum(sum, packet, udpOffset, udpLength)
    }

    private fun computeUdpIpv6Checksum(
        srcIp: ByteArray,
        dstIp: ByteArray,
        packet: ByteArray,
        udpOffset: Int,
        udpLength: Int
    ): Int {
        var sum = 0L
        var idx = 0
        while (idx < 16) {
            sum += ((srcIp[idx].toInt() and 0xFF) shl 8) or (srcIp[idx + 1].toInt() and 0xFF)
            sum += ((dstIp[idx].toInt() and 0xFF) shl 8) or (dstIp[idx + 1].toInt() and 0xFF)
            idx += 2
        }
        sum += ((udpLength ushr 16) and 0xFFFF).toLong()
        sum += (udpLength and 0xFFFF).toLong()
        sum += IP_PROTO_UDP.toLong()
        return finalizeUdpChecksum(sum, packet, udpOffset, udpLength)
    }

    private fun finalizeUdpChecksum(
        initialSum: Long,
        packet: ByteArray,
        udpOffset: Int,
        udpLength: Int
    ): Int {
        var sum = initialSum
        var i = udpOffset
        val end = udpOffset + udpLength
        while (i + 1 < end) {
            val word = ((packet[i].toInt() and 0xFF) shl 8) or (packet[i + 1].toInt() and 0xFF)
            sum += word
            i += 2
        }
        if (i < end) {
            sum += (packet[i].toInt() and 0xFF) shl 8
        }
        while ((sum ushr 16) != 0L) {
            sum = (sum and 0xFFFF) + (sum ushr 16)
        }
        val result = (sum.inv() and 0xFFFF).toInt()
        return if (result == 0) 0xFFFF else result
    }
}
