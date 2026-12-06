package app.kerno.digitaldiscipline.enforcement

/**
 * Pure packet logic for the DNS relay in [DomainFilterVpnService]. Kept free of
 * Android imports on purpose: this is the part of the relay that decides
 * whether a packet is a DNS query at all and how the resolver's answer is
 * turned back into an IPv4/UDP packet for the client, so it can be exercised
 * by a plain JVM unit test (see DnsRelayTest) instead of only on a device.
 */
object DnsRelay {

    /** An IPv4/UDP packet that carries a DNS payload. */
    class Query(val headerLength: Int, val payload: ByteArray)

    /**
     * Returns the DNS payload of an IPv4/UDP packet, or null when the packet
     * is anything else (IPv6, TCP, truncated, empty). A null return is the
     * caller's signal to drop the packet rather than write it back into the
     * tunnel, which would just feed it to this service again.
     */
    fun extractQuery(packet: ByteArray, length: Int): Query? {
        if (length < 28) return null
        if (((packet[0].toInt() shr 4) and 0x0F) != 4) return null
        val headerLength = (packet[0].toInt() and 0x0F) * 4
        if (headerLength < 20 || length < headerLength + 8) return null
        if ((packet[9].toInt() and 0xFF) != UDP_PROTOCOL) return null
        val payloadLength = length - headerLength - 8
        if (payloadLength <= 0) return null
        return Query(headerLength, packet.copyOfRange(headerLength + 8, length))
    }

    /**
     * Rebuilds the resolver's [dnsAnswer] as an IPv4/UDP packet addressed back
     * to whoever sent [queryPacket]: source/destination addresses and ports
     * swapped, lengths rewritten, IP checksum recomputed. The UDP checksum is
     * left at zero, which IPv4 permits.
     */
    fun buildResponse(queryPacket: ByteArray, headerLength: Int, dnsAnswer: ByteArray): ByteArray {
        val totalLength = headerLength + 8 + dnsAnswer.size
        val out = ByteArray(totalLength)
        System.arraycopy(queryPacket, 0, out, 0, headerLength)

        System.arraycopy(queryPacket, 16, out, 12, 4)
        System.arraycopy(queryPacket, 12, out, 16, 4)
        System.arraycopy(queryPacket, headerLength + 2, out, headerLength, 2)
        System.arraycopy(queryPacket, headerLength, out, headerLength + 2, 2)

        val udpLength = 8 + dnsAnswer.size
        out[headerLength + 4] = ((udpLength shr 8) and 0xFF).toByte()
        out[headerLength + 5] = (udpLength and 0xFF).toByte()
        out[headerLength + 6] = 0
        out[headerLength + 7] = 0
        System.arraycopy(dnsAnswer, 0, out, headerLength + 8, dnsAnswer.size)

        out[2] = ((totalLength shr 8) and 0xFF).toByte()
        out[3] = (totalLength and 0xFF).toByte()
        out[8] = DEFAULT_TTL.toByte()
        out[10] = 0
        out[11] = 0
        var sum = 0
        var index = 0
        while (index < headerLength) {
            sum += ((out[index].toInt() and 0xFF) shl 8) or (out[index + 1].toInt() and 0xFF)
            index += 2
        }
        while ((sum shr 16) != 0) sum = (sum and 0xFFFF) + (sum shr 16)
        val checksum = sum.inv() and 0xFFFF
        out[10] = ((checksum shr 8) and 0xFF).toByte()
        out[11] = (checksum and 0xFF).toByte()
        return out
    }

    const val UDP_PROTOCOL = 17
    const val DEFAULT_TTL = 64
}
