package app.kerno.digitaldiscipline.enforcement

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DnsRelayTest {

    private val dnsQuery = byteArrayOf(
        0x12, 0x34,
        0x01, 0x00,
        0x00, 0x01,
        0x00, 0x00,
        0x00, 0x00,
        0x00, 0x00,
        0x07, 'e'.code.toByte(), 'x'.code.toByte(), 'a'.code.toByte(), 'm'.code.toByte(),
        'p'.code.toByte(), 'l'.code.toByte(), 'e'.code.toByte(),
        0x03, 'c'.code.toByte(), 'o'.code.toByte(), 'm'.code.toByte(),
        0x00,
        0x00, 0x01,
        0x00, 0x01
    )

    private val dnsAnswer = byteArrayOf(
        0x12, 0x34,
        0x81.toByte(), 0x80.toByte(),
        0x00, 0x01, 0x00, 0x01,
        0x00, 0x00, 0x00, 0x00,
        0x07, 'e'.code.toByte(), 'x'.code.toByte(), 'a'.code.toByte(), 'm'.code.toByte(),
        'p'.code.toByte(), 'l'.code.toByte(), 'e'.code.toByte(),
        0x03, 'c'.code.toByte(), 'o'.code.toByte(), 'm'.code.toByte(),
        0x00,
        0x00, 0x01, 0x00, 0x01,
        0x00, 0x00, 0x00, 0x3C,
        0x00, 0x04,
        93, 184.toByte(), 216.toByte(), 34
    )

    private fun queryPacket(
        payload: ByteArray,
        srcIp: IntArray = intArrayOf(10, 111, 222, 1),
        dstIp: IntArray = intArrayOf(10, 111, 222, 1),
        srcPort: Int = 51234,
        dstPort: Int = 53,
        protocol: Int = 17
    ): ByteArray {
        val total = 20 + 8 + payload.size
        val p = ByteArray(total)
        p[0] = 0x45
        p[1] = 0
        p[2] = ((total shr 8) and 0xFF).toByte()
        p[3] = (total and 0xFF).toByte()
        p[4] = 0xAB.toByte(); p[5] = 0xCD.toByte()
        p[6] = 0x40
        p[7] = 0
        p[8] = 64
        p[9] = protocol.toByte()
        p[10] = 0; p[11] = 0
        for (i in 0..3) p[12 + i] = srcIp[i].toByte()
        for (i in 0..3) p[16 + i] = dstIp[i].toByte()
        p[20] = ((srcPort shr 8) and 0xFF).toByte()
        p[21] = (srcPort and 0xFF).toByte()
        p[22] = ((dstPort shr 8) and 0xFF).toByte()
        p[23] = (dstPort and 0xFF).toByte()
        val udpLen = 8 + payload.size
        p[24] = ((udpLen shr 8) and 0xFF).toByte()
        p[25] = (udpLen and 0xFF).toByte()
        p[26] = 0; p[27] = 0
        System.arraycopy(payload, 0, p, 28, payload.size)
        return p
    }

    private fun ipHeaderChecksumValid(p: ByteArray): Boolean {
        var sum = 0
        var i = 0
        while (i < 20) {
            sum += ((p[i].toInt() and 0xFF) shl 8) or (p[i + 1].toInt() and 0xFF)
            i += 2
        }
        while ((sum shr 16) != 0) sum = (sum and 0xFFFF) + (sum shr 16)
        return sum == 0xFFFF
    }

    private fun ints(b: ByteArray, off: Int, n: Int) = (0 until n).map { b[off + it].toInt() and 0xFF }

    @Test
    fun extractsDnsPayloadFromUdpPacket() {
        val p = queryPacket(dnsQuery)
        val q = DnsRelay.extractQuery(p, p.size)
        assertEquals(20, q!!.headerLength)
        assertArrayEquals(dnsQuery, q.payload)
    }

    @Test
    fun dropsNonDnsPackets() {
        val tcp = queryPacket(dnsQuery, protocol = 6)
        assertNull(DnsRelay.extractQuery(tcp, tcp.size))
        val v6 = queryPacket(dnsQuery)
        v6[0] = 0x60
        assertNull(DnsRelay.extractQuery(v6, v6.size))
        val truncated = queryPacket(dnsQuery).copyOf(24)
        assertNull(DnsRelay.extractQuery(truncated, truncated.size))
        val empty = queryPacket(ByteArray(0))
        assertNull(DnsRelay.extractQuery(empty, empty.size))
    }

    @Test
    fun rebuildsReplyForTheClientThatAsked() {
        val query = queryPacket(
            dnsQuery,
            srcIp = intArrayOf(10, 111, 222, 1),
            dstIp = intArrayOf(8, 8, 4, 4),
            srcPort = 51234,
            dstPort = 53
        )
        val q = DnsRelay.extractQuery(query, query.size)!!
        val reply = DnsRelay.buildResponse(query, q.headerLength, dnsAnswer)

        assertEquals("total length", 20 + 8 + dnsAnswer.size, reply.size)
        assertEquals("version/ihl preserved", 0x45, reply[0].toInt() and 0xFF)
        assertEquals("protocol is UDP", 17, reply[9].toInt() and 0xFF)
        assertEquals("source address is the resolver", listOf(8, 8, 4, 4), ints(reply, 12, 4))
        assertEquals("destination address is the client", listOf(10, 111, 222, 1), ints(reply, 16, 4))
        assertEquals("source port is 53", 53, ((reply[20].toInt() and 0xFF) shl 8) or (reply[21].toInt() and 0xFF))
        assertEquals("destination port is the client's", 51234, ((reply[22].toInt() and 0xFF) shl 8) or (reply[23].toInt() and 0xFF))
        assertEquals("udp length", 8 + dnsAnswer.size, ((reply[24].toInt() and 0xFF) shl 8) or (reply[25].toInt() and 0xFF))
        assertEquals("ip total length field", reply.size, ((reply[2].toInt() and 0xFF) shl 8) or (reply[3].toInt() and 0xFF))
        assertEquals("ttl", 64, reply[8].toInt() and 0xFF)
        assertArrayEquals("dns answer is carried verbatim", dnsAnswer, reply.copyOfRange(28, reply.size))
        assertEquals("ip header checksum is valid", true, ipHeaderChecksumValid(reply))
    }

    @Test
    fun replyIsValidWhenClientAndServerAddressMatch() {
        val query = queryPacket(dnsQuery)
        val q = DnsRelay.extractQuery(query, query.size)!!
        val reply = DnsRelay.buildResponse(query, q.headerLength, dnsAnswer)
        assertEquals(reply.size, ((reply[2].toInt() and 0xFF) shl 8) or (reply[3].toInt() and 0xFF))
        assertEquals(53, ((reply[20].toInt() and 0xFF) shl 8) or (reply[21].toInt() and 0xFF))
        assertEquals(51234, ((reply[22].toInt() and 0xFF) shl 8) or (reply[23].toInt() and 0xFF))
        assertArrayEquals(dnsAnswer, reply.copyOfRange(28, reply.size))
        assertEquals(true, ipHeaderChecksumValid(reply))
    }

    @Test
    fun nxDomainResponseIsAddressedBackToTheClient() {
        val query = queryPacket(dnsQuery)
        val q = DnsPacketParser.tryParseQuery(query)!!
        assertEquals("example.com", q.queriedDomain)
        val nx = DnsPacketParser.buildNxDomainResponse(query, q)

        // DNS header starts after the 20-byte IP header and 8-byte UDP header.
        assertEquals("QR bit set", 0x80, nx[30].toInt() and 0x80)
        assertEquals("rcode is NXDOMAIN", 3, nx[31].toInt() and 0x0F)
        assertEquals("transaction id preserved", 0x1234, ((nx[28].toInt() and 0xFF) shl 8) or (nx[29].toInt() and 0xFF))
        assertEquals("source port is 53", 53, ((nx[20].toInt() and 0xFF) shl 8) or (nx[21].toInt() and 0xFF))
        assertEquals("destination port is the client's", 51234, ((nx[22].toInt() and 0xFF) shl 8) or (nx[23].toInt() and 0xFF))
        assertArrayEquals("question echoed back", dnsQuery.copyOfRange(12, dnsQuery.size), nx.copyOfRange(40, nx.size))
        assertEquals("ip header checksum is valid", true, ipHeaderChecksumValid(nx))
    }
}
