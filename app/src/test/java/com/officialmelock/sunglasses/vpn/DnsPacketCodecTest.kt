// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.vpn

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.io.ByteArrayOutputStream

class DnsPacketCodecTest {

    private fun buildSampleDnsQuery(domain: String, txId: Int = 0x1A2B): ByteArray {
        val out = ByteArrayOutputStream()
        // Header (12 bytes): txId, RD=1 (0x0100), QDCOUNT=1, AN/NS/AR=0
        out.write((txId ushr 8) and 0xFF)
        out.write(txId and 0xFF)
        out.write(0x01)
        out.write(0x00)
        out.write(0x00); out.write(0x01)
        out.write(0x00); out.write(0x00)
        out.write(0x00); out.write(0x00)
        out.write(0x00); out.write(0x00)
        // Question QNAME
        domain.split('.').forEach { label ->
            val bytes = label.toByteArray(Charsets.US_ASCII)
            out.write(bytes.size)
            out.write(bytes)
        }
        out.write(0x00) // root terminator
        // QTYPE = A (1), QCLASS = IN (1)
        out.write(0x00); out.write(0x01)
        out.write(0x00); out.write(0x01)
        return out.toByteArray()
    }

    @Test
    fun extractsQueriedDomainFromDnsPayload() {
        val query = buildSampleDnsQuery("googleads.g.doubleclick.net")
        assertEquals("googleads.g.doubleclick.net", DnsPacketCodec.extractQueryDomain(query))
    }

    @Test
    fun buildsValidNxDomainResponsePreservingTxIdAndQuestion() {
        val query = buildSampleDnsQuery("ads.example.com", txId = 0xBEEF)
        val response = DnsPacketCodec.buildNxDomainResponse(query)

        assertEquals(0xBE.toByte(), response[0])
        assertEquals(0xEF.toByte(), response[1])
        // QR=1 (0x80) & RD=1 (0x01)
        assertEquals(0x81.toByte(), response[2])
        // RA=1 (0x80) & RCODE=3 NXDOMAIN (0x03)
        assertEquals(0x83.toByte(), response[3])
        // Domain question still intact
        assertEquals("ads.example.com", DnsPacketCodec.extractQueryDomain(response))
    }

    @Test
    fun roundTripsIpv4UdpDnsPacketWithValidIpChecksum() {
        val clientIp = byteArrayOf(10, 111, 222.toByte(), 1)
        val dnsIp = byteArrayOf(10, 111, 222.toByte(), 2)
        val queryPayload = buildSampleDnsQuery("doubleclick.net", txId = 0x4242)

        val requestPacket = DnsPacketCodec.wrapUdpIpv4Response(
            srcIp = clientIp,
            dstIp = dnsIp,
            srcPort = 54321,
            dstPort = 53,
            payload = queryPayload
        )

        // Verify IPv4 header checksum validates to 0
        assertEquals(0, DnsPacketCodec.computeChecksum(requestPacket, 0, 20))

        // Parse it back as an incoming TUN query
        val parsed = DnsPacketCodec.parseIpv4UdpDnsQuery(requestPacket)
        assertNotNull(parsed)
        assertArrayEquals(clientIp, parsed?.srcIp)
        assertArrayEquals(dnsIp, parsed?.dstIp)
        assertEquals(54321, parsed?.srcPort)
        assertEquals(53, parsed?.dstPort)
        assertEquals("doubleclick.net", parsed?.queriedDomain)

        // Build swapped NXDOMAIN response packet and verify IP checksum
        val nxResponse = DnsPacketCodec.buildNxDomainResponse(parsed!!.dnsPayload)
        val replyPacket = DnsPacketCodec.wrapUdpIpv4Response(
            srcIp = parsed.dstIp,
            dstIp = parsed.srcIp,
            srcPort = parsed.dstPort,
            dstPort = parsed.srcPort,
            payload = nxResponse
        )
        assertEquals(0, DnsPacketCodec.computeChecksum(replyPacket, 0, 20))
    }

    @Test
    fun roundTripsIpv6UdpDnsPacketCleanly() {
        val clientIpv6 = java.net.InetAddress.getByName("fd00:111:222::1").address
        val dnsIpv6 = java.net.InetAddress.getByName("fd00:111:222::2").address
        val queryPayload = buildSampleDnsQuery("pagead2.googlesyndication.com", txId = 0x7788)

        val requestPacket = DnsPacketCodec.wrapUdpIpv6Response(
            srcIp = clientIpv6,
            dstIp = dnsIpv6,
            srcPort = 51234,
            dstPort = 53,
            payload = queryPayload
        )

        val parsed = DnsPacketCodec.parseUdpDnsQuery(requestPacket)
        assertNotNull(parsed)
        assertEquals(6, parsed?.ipVersion)
        assertArrayEquals(clientIpv6, parsed?.srcIp)
        assertArrayEquals(dnsIpv6, parsed?.dstIp)
        assertEquals("pagead2.googlesyndication.com", parsed?.queriedDomain)

        val nxResponse = DnsPacketCodec.buildNxDomainResponse(parsed!!.dnsPayload)
        val replyPacket = DnsPacketCodec.wrapUdpIpResponse(
            ipVersion = parsed.ipVersion,
            srcIp = parsed.dstIp,
            dstIp = parsed.srcIp,
            srcPort = parsed.dstPort,
            dstPort = parsed.srcPort,
            payload = nxResponse
        )
        assertEquals(0x60.toByte(), replyPacket[0])
        assertEquals(17.toByte(), replyPacket[6]) // Next Header = UDP
    }
}
