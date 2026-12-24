package me.akshitbansal.edgepad.link.xfer

/**
 * TEXT 60 DIRECT_OFFER: the Wi-Fi Direct group the laptop hosts for a big transfer, as `ssid\npassphrase\nip`. The
 * passphrase is a secret: it is never logged or stored, which is why this is no data class and has no toString.
 */
class DirectOffer(
    val ssid: String,
    val passphrase: String,
    val ip: String,
) {
    companion object {
        private val SSID = Regex("DIRECT-[A-Za-z0-9]{2}-ep[A-Za-z0-9]{0,20}")
        private val PASSPHRASE = Regex("[A-Za-z0-9]{8,63}")
        private val DOTTED_QUAD = Regex("((0|[1-9][0-9]{0,2})\\.){3}(0|[1-9][0-9]{0,2})")

        /** The offer in [text], or null when any part of it is not exactly what a laptop sends. */
        fun parse(text: String): DirectOffer? {
            val parts = text.split('\n')
            if (parts.size != 3) return null
            val (ssid, passphrase, ip) = parts
            val valid = SSID.matches(ssid) && PASSPHRASE.matches(passphrase) && isPrivateIpv4(ip)
            return if (valid) DirectOffer(ssid, passphrase, ip) else null
        }

        private fun isPrivateIpv4(text: String): Boolean {
            if (!DOTTED_QUAD.matches(text)) return false
            val bytes = text.split('.').map { it.toInt() }
            if (bytes.any { it > 255 }) return false
            val first = bytes[0]
            val second = bytes[1]
            return first == 10 || (first == 192 && second == 168) || (first == 172 && second in 16..31)
        }
    }
}
