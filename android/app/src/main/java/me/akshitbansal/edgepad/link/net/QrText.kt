package me.akshitbansal.edgepad.link.net

import java.net.InetAddress
import java.util.Base64

/**
 * What a laptop's pairing QR code says, a port of the laptop's `QrText`:
 * `edgepad://pair?v=1&i=<id>&s=<secret>&p=<port>&h=<hosts>&n=<name>`. [laptopId] and [secret] are 16 bytes each
 * (base64url, no padding), [port] the link port, [hosts] one to eight IP literals and [name] the laptop's name
 * (UTF-8 in base64url, optional). Pinned by protocol/qr-vectors.txt. Nothing here touches the network: a host is
 * taken only as a literal, never looked up.
 */
class QrText(
    val laptopId: ByteArray,
    val secret: ByteArray,
    val port: Int,
    val hosts: List<InetAddress>,
    val name: String,
) {
    /**
     * The hosts this code may be dialled at, or null when it is refused. A laptop this phone has never paired with
     * ([paired] false, nothing [known]) is dialled at every host the code names. For one already paired, only the
     * hosts already [known] for it are dialled, so a forged code that adds its own address ahead of the real one
     * cannot answer in the laptop's name and replace its key; a code naming none of them, or a laptop paired with no
     * known address, is refused.
     */
    fun dialable(
        known: List<InetAddress>,
        paired: Boolean,
    ): List<InetAddress>? {
        if (!paired && known.isEmpty()) return hosts
        return hosts.filter { it in known }.ifEmpty { null }
    }

    companion object {
        const val PREFIX = "edgepad://pair?"
        const val SECRET_LENGTH = 16
        const val MAX_HOSTS = 8
        private const val MAX_PORT = 65535
        private const val MAX_OCTET = 255
        private const val BYTE = 0xFF
        private const val V4_BYTES = 4
        private const val V6_GROUPS = 8
        private const val HEX = 16
        private const val MAX_V6_CHARS = 39
        private const val BASE64URL = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"
        private const val V6_CHARS = "0123456789abcdefABCDEF:"

        /**
         * The fields of [text], or null when it is not a pairing code this version reads: another prefix or version,
         * a repeated key, or any field out of shape. Keys it does not know are ignored.
         */
        fun read(text: String): QrText? {
            if (!text.startsWith(PREFIX)) return null
            val fields = HashMap<String, String>()
            for (part in text.substring(PREFIX.length).split('&')) {
                val equals = part.indexOf('=')
                if (equals <= 0) return null
                if (fields.put(part.substring(0, equals), part.substring(equals + 1)) != null) return null
            }
            if (fields["v"] != "1") return null
            val id = bytes(fields["i"])?.takeIf { it.size == LinkWire.ID_LENGTH } ?: return null
            val secret = bytes(fields["s"])?.takeIf { it.size == SECRET_LENGTH } ?: return null
            val port = portOf(fields["p"]) ?: return null
            val hosts = hostsOf(fields["h"]) ?: return null
            val name =
                fields["n"]?.let { n ->
                    val utf8 = bytes(n)?.takeIf { it.size <= LinkWire.MAX_NAME_BYTES } ?: return null
                    String(utf8, Charsets.UTF_8)
                } ?: ""
            return QrText(id, secret, port, hosts, name)
        }

        private fun bytes(field: String?): ByteArray? {
            if (field == null || field.any { it !in BASE64URL }) return null
            return try {
                Base64.getUrlDecoder().decode(field)
            } catch (e: IllegalArgumentException) {
                null
            }
        }

        private fun portOf(field: String?): Int? {
            if (field == null || field.length !in 1..5 || field.any { it !in '0'..'9' }) return null
            return field.toInt().takeIf { it in 1..MAX_PORT }
        }

        private fun hostsOf(field: String?): List<InetAddress>? {
            if (field.isNullOrEmpty()) return null
            val parts = field.split(',')
            if (parts.size > MAX_HOSTS) return null
            // Only hosts on the local network are kept, so a crafted code cannot point pairing at a faraway machine.
            val local = parts.map { literal(it) ?: return null }.filter { isLocal(it.address) }
            return local.ifEmpty { null }
        }

        /** Private 10/8, 172.16/12, 192.168/16, link-local 169.254/16, CGNAT 100.64/10; IPv6 fe80::/10, fc00::/7. */
        private fun isLocal(a: ByteArray): Boolean {
            val b0 = a[0].toInt() and BYTE
            val b1 = a[1].toInt() and BYTE
            return if (a.size == V4_BYTES) {
                b0 == 10 ||
                    (b0 == 172 && b1 in 16..31) ||
                    (b0 == 192 && b1 == 168) ||
                    (b0 == 169 && b1 == 254) ||
                    (b0 == 100 && b1 in 64..127)
            } else {
                (b0 and 0xFE) == 0xFC || (b0 == 0xFE && (b1 and 0xC0) == 0x80)
            }
        }

        /** A strict IPv4 or IPv6 literal parsed by hand: no zone, no name, no lookup, no octal reading. */
        private fun literal(text: String): InetAddress? {
            val bytes = (if (':' in text) v6(text) else v4(text)) ?: return null
            return InetAddress.getByAddress(bytes)
        }

        private fun v4(text: String): ByteArray? {
            val octets = text.split('.')
            if (octets.size != V4_BYTES) return null
            val out = ByteArray(V4_BYTES)
            for ((i, o) in octets.withIndex()) {
                if (o.length !in 1..3 || o.any { it !in '0'..'9' } || (o.length > 1 && o[0] == '0')) return null
                val n = o.toInt()
                if (n > MAX_OCTET) return null
                out[i] = n.toByte()
            }
            return out
        }

        private fun v6(text: String): ByteArray? {
            if (text.length > MAX_V6_CHARS || text.any { it !in V6_CHARS }) return null
            val halves = text.split("::", limit = 2)
            val head = groups(halves[0]) ?: return null
            val tail = if (halves.size == 2) groups(halves[1]) ?: return null else emptyList()
            val missing = V6_GROUPS - head.size - tail.size
            val fits = if (halves.size == 2) missing >= 1 else missing == 0
            if (!fits) return null
            val out = ByteArray(V6_GROUPS * 2)
            for ((i, g) in (head + List(missing) { 0 } + tail).withIndex()) {
                out[i * 2] = (g shr 8).toByte()
                out[i * 2 + 1] = g.toByte()
            }
            return out
        }

        private fun groups(text: String): List<Int>? {
            if (text.isEmpty()) return emptyList()
            return text.split(':').map { g -> if (g.length in 1..4) g.toInt(HEX) else return null }
        }
    }
}
