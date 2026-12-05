package me.akshitbansal.edgepad.link.net

import java.net.InetAddress
import java.net.UnknownHostException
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
    companion object {
        const val PREFIX = "edgepad://pair?"
        const val SECRET_LENGTH = 16
        const val MAX_HOSTS = 8
        private const val MAX_PORT = 65535
        private const val MAX_OCTET = 255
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
            return parts.map { literal(it) ?: return null }
        }

        /** A dotted-quad IPv4 or an IPv6 literal with no zone; never a name, so nothing is looked up. */
        private fun literal(text: String): InetAddress? {
            val ok =
                if (':' in text) {
                    text.length <= MAX_V6_CHARS && text.all { it in V6_CHARS }
                } else {
                    val octets = text.split('.')
                    octets.size == 4 &&
                        octets.all { o -> o.length in 1..3 && o.all { it in '0'..'9' } && o.toInt() <= MAX_OCTET }
                }
            if (!ok) return null
            return try {
                InetAddress.getByName(text)
            } catch (e: UnknownHostException) {
                null
            }
        }
    }
}
