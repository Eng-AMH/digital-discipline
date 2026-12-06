package app.kerno.digitaldiscipline.enforcement

import android.content.Intent
import android.net.ConnectivityManager
import android.net.VpnService
import android.os.ParcelFileDescriptor
import android.util.Log
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import javax.inject.Inject

/**
 * §6 Website Blocking. Per architecture doc §3.1 point 3, this is the ONLY
 * Play-compliant, non-managed-device path to domain-level website blocking on
 * Android — there is no OS API for a third-party app to block a URL in an
 * arbitrary browser directly.
 *
 * HOW IT WORKS: establishes a local, no-op VPN interface (all traffic appears
 * to route through it, but this service does NOT forward traffic to any
 * remote server — see the honesty note below). It intercepts outgoing DNS
 * query packets, parses the queried domain name, and checks it against the
 * cached blocked-domains set. If blocked, it returns an NXDOMAIN (domain does
 * not exist) response instead of forwarding the query — the browser then
 * behaves exactly as it would for a genuinely nonexistent domain. All non-DNS
 * traffic, and DNS queries for non-blocked domains, is forwarded normally to
 * the device's actual configured DNS server.
 *
 * STRUCTURAL LIMITATION, matching architecture §3.1 point 3 exactly: this
 * mechanism operates on DNS queries, which resolve at the DOMAIN level
 * (e.g. "youtube.com"), never at the PATH level (e.g. "youtube.com/shorts").
 * A DNS query for "youtube.com" looks identical regardless of whether the
 * user is about to load the homepage or a Shorts video — that information
 * (§6's WebsiteCategory.SHORT_FORM path-level distinction) is only visible
 * INSIDE the encrypted HTTPS request after DNS resolution completes, which
 * this service has no visibility into. This is why blockDomain() below only
 * ever accepts a bare domain string, never a domain+path — accepting a path
 * argument here would silently promise a capability this code cannot deliver,
 * which is exactly the kind of fake implementation the product spec rules out.
 *
 * PRIVACY NOTE: because this VPN is purely local (no remote relay), no user
 * traffic is exposed to any third party as a result of this feature — the
 * "VPN" here is an Android platform mechanism for intercepting the device's
 * own traffic locally, not a network privacy/anonymization product.
 */
@AndroidEntryPoint
class DomainFilterVpnService : VpnService() {

    @Inject
    lateinit var blockedDomainsRepository: BlockedDomainsRepository

    @Inject
    lateinit var deviceHealthReporter: DeviceHealthReporter

    private var vpnInterface: ParcelFileDescriptor? = null
    // Socket used to actually reach a real upstream resolver. Created and
    // protect()ed before the tunnel is established so that its own traffic
    // never loops back into this service's interface.
    private var upstreamSocket: DatagramSocket? = null
    private var upstreamAddress: InetAddress? = null
    private val serviceJob = SupervisorJob()
    private val serviceScope = CoroutineScope(Dispatchers.IO + serviceJob)

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        openUpstream()
        establishVpnInterface()
        deviceHealthReporter.setVpnServiceActive(true)
        serviceScope.launch { runPacketLoop() }
        return START_STICKY
    }

    /**
     * Opens the socket this service relays DNS queries through. The upstream
     * resolver is read from the active network's link properties BEFORE the
     * tunnel exists - once the VPN is up, the active network IS this VPN and
     * its only DNS server is our own tunnel address, so reading it afterwards
     * would relay queries to ourselves.
     */
    private fun openUpstream() {
        val cm = getSystemService(ConnectivityManager::class.java)
        val linkProperties = cm?.let { manager -> manager.getLinkProperties(manager.activeNetwork) }
        val systemResolver = linkProperties?.dnsServers?.firstOrNull { it is Inet4Address }
        upstreamAddress = systemResolver ?: InetAddress.getByName(FALLBACK_DNS_SERVER)
        upstreamSocket = DatagramSocket().apply {
            protect(this)
            soTimeout = DNS_TIMEOUT_MS
        }
        Log.i(TAG, "DNS relay upstream: " + (upstreamAddress?.hostAddress ?: "none"))
    }

    private fun establishVpnInterface() {
        val builder = Builder()
            .addAddress(VPN_LOCAL_ADDRESS, 32)
            // Route ONLY DNS traffic through this interface — deliberately
            // narrow. Routing 0.0.0.0/0 (all traffic) through a local VPN with
            // a naive packet loop would be both a performance disaster and far
            // more invasive than §6 requires; DNS-only interception is the
            // minimal mechanism that achieves domain blocking without
            // inspecting or relaying the user's actual content traffic.
            .addRoute(DNS_ROUTE_ONLY, 32)
            .addDnsServer(VPN_LOCAL_ADDRESS)
            .setSession("Kerno Website Filter")
            .setBlocking(false)

        vpnInterface = builder.establish()
        Log.i(TAG, "VPN interface established for DNS filtering.")
    }

    private suspend fun runPacketLoop() {
        val fd = vpnInterface ?: return
        val input = FileInputStream(fd.fileDescriptor)
        val output = FileOutputStream(fd.fileDescriptor)
        val buffer = ByteArray(32767)

        while (true) {
            val length = input.read(buffer)
            // read() returns -1 once the tunnel is closed. Treating that like an
            // empty read made this loop spin forever at 100% CPU after stop.
            if (length < 0) break
            if (length == 0) continue

            val packet = buffer.copyOf(length)
            val dnsQuery = DnsPacketParser.tryParseQuery(packet)
            if (dnsQuery == null) {
                // Only the DNS server address is routed into this interface,
                // so anything that is not a parseable DNS query here is either
                // a response we already sent or a malformed packet. Writing it
                // back into the tunnel would send it straight back to us, so it
                // is dropped instead.
                continue
            }

            val isBlocked = blockedDomainsRepository.isDomainBlocked(dnsQuery.queriedDomain)
            if (isBlocked) {
                val nxDomainResponse = DnsPacketParser.buildNxDomainResponse(packet, dnsQuery)
                output.write(nxDomainResponse)
            } else {
                // Relay the query to the device's real resolver over a socket
                // this service has protect()ed, then write the resolver's
                // answer back into the tunnel addressed to the original client.
                // Writing the query itself back into the tunnel (the previous
                // behaviour) does not forward it anywhere: the packet just
                // re-enters this interface, so every lookup timed out and the
                // device lost DNS entirely while the VPN was up.
                val relayed = relayDnsQuery(packet, length)
                if (relayed != null) output.write(relayed)
            }
        }
    }


    /**
     * Sends one DNS payload to the upstream resolver and rebuilds the IPv4/UDP
     * response packet for the client that asked. Returns null on timeout or a
     * malformed packet; the caller then drops it, which is what a real resolver
     * outage looks like to the app.
     */
    private fun relayDnsQuery(packet: ByteArray, length: Int): ByteArray? {
        val socket = upstreamSocket ?: return null
        val upstream = upstreamAddress ?: return null
        if (length < 28) return null
        if (((packet[0].toInt() shr 4) and 0x0F) != 4) return null

        val headerLength = (packet[0].toInt() and 0x0F) * 4
        if (headerLength < 20 || length < headerLength + 8) return null
        val protocol = packet[9].toInt() and 0xFF
        if (protocol != UDP_PROTOCOL) return null

        val payloadOffset = headerLength + 8
        val payloadLength = length - payloadOffset
        if (payloadLength <= 0) return null

        val responseBuffer = ByteArray(MAX_DNS_RESPONSE)
        val request = DatagramPacket(
            packet.copyOfRange(payloadOffset, length),
            payloadLength,
            upstream,
            DNS_PORT
        )
        val response = DatagramPacket(responseBuffer, responseBuffer.size)
        try {
            socket.send(request)
            socket.receive(response)
        } catch (e: IOException) {
            Log.w(TAG, "DNS relay failed: " + (e.message ?: "unknown"))
            return null
        }

        val dnsLength = response.length
        val totalLength = headerLength + 8 + dnsLength
        val out = ByteArray(totalLength)
        System.arraycopy(packet, 0, out, 0, headerLength)

        // Swap source/destination addresses and ports so the packet looks like
        // it came from the DNS server the client originally queried.
        System.arraycopy(packet, 16, out, 12, 4)
        System.arraycopy(packet, 12, out, 16, 4)
        System.arraycopy(packet, headerLength + 2, out, headerLength, 2)
        System.arraycopy(packet, headerLength, out, headerLength + 2, 2)

        val udpLength = 8 + dnsLength
        out[headerLength + 4] = ((udpLength shr 8) and 0xFF).toByte()
        out[headerLength + 5] = (udpLength and 0xFF).toByte()
        // A zero UDP checksum is legal for IPv4 and avoids recomputing one.
        out[headerLength + 6] = 0
        out[headerLength + 7] = 0
        System.arraycopy(response.data, 0, out, headerLength + 8, dnsLength)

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

    /**
     * §30's WebsiteLimit.category=SHORT_FORM grouping (TikTok, Reels, Shorts,
     * Facebook Reels as one target) works fine here PRECISELY BECAUSE each of
     * those is typically its OWN domain (tiktok.com vs instagram.com vs
     * facebook.com) or, for YouTube Shorts specifically, is NOT separable from
     * youtube.com at all via this mechanism — which is exactly the honest gap
     * documented in the class-level comment and in
     * apps.policies.models.WebsiteCategory's docstring on the backend. This
     * method's signature (domain: String, not domain + path) reflects that
     * gap structurally rather than accepting an argument it cannot honor.
     */
    fun updateBlockedDomains(domains: Set<String>) {
        serviceScope.launch { blockedDomainsRepository.setBlockedDomains(domains) }
    }

    override fun onDestroy() {
        super.onDestroy()
        deviceHealthReporter.setVpnServiceActive(false)
        upstreamSocket?.close()
        vpnInterface?.close()
        serviceJob.cancel()
    }

    companion object {
        private const val TAG = "DomainFilterVpn"
        private const val VPN_LOCAL_ADDRESS = "10.111.222.1"
        private const val DNS_ROUTE_ONLY = "10.111.222.1"
        private const val DNS_PORT = 53
        private const val DNS_TIMEOUT_MS = 4000
        private const val UDP_PROTOCOL = 17
        private const val MAX_DNS_RESPONSE = 4096
        private const val DEFAULT_TTL = 64
        private const val FALLBACK_DNS_SERVER = "1.1.1.1"
    }
}
