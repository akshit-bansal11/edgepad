package me.akshitbansal.edgepad.link.xfer

/**
 * TEXT 60 DIRECT_OFFER: the Wi-Fi Direct group the laptop hosts for a big transfer, as
 * `ssid\npassphrase\nip\nfrequency`, the last line the group's MHz or empty when the laptop does not know it. The
 * passphrase is a secret: it is never logged or stored, which is why this is no data class and has no toString.
 */
class DirectOffer(
    val ssid: String,
    val passphrase: String,
    val ip: String,
    // In MHz, or 0 when unknown.
    val frequency: Int,
    // The laptop's Wi-Fi Direct device name, sent only for the paired way; never logged.
    val peer: String = "",
) {
    companion object {
        private val SSID = Regex("DIRECT-[A-Za-z0-9]{2}-ep[A-Za-z0-9]{0,20}")
        private val PASSPHRASE = Regex("[A-Za-z0-9]{8,63}")
        private val DOTTED_QUAD = Regex("((0|[1-9][0-9]{0,2})\\.){3}(0|[1-9][0-9]{0,2})")

        private val MHZ = Regex("[1-9][0-9]{3}")

        /** The offer in [text], or null when any part of it is not exactly what a laptop sends. */
        fun parse(text: String): DirectOffer? {
            val parts = text.split('\n')
            val peer = parts.getOrNull(4).orEmpty()
            if (parts.size != 4 && (parts.size != 5 || peer.isEmpty())) return null
            val (ssid, passphrase, ip, mhz) = parts
            val valid = SSID.matches(ssid) && PASSPHRASE.matches(passphrase) && isPrivateIpv4(ip)
            val frequency = if (mhz.isEmpty()) 0 else wifiFrequency(mhz)
            return if (valid && frequency != null) DirectOffer(ssid, passphrase, ip, frequency, peer) else null
        }

        // A 2.4 or 5 GHz channel's centre, else null.
        private fun wifiFrequency(text: String): Int? {
            val mhz = if (MHZ.matches(text)) text.toInt() else return null
            return mhz.takeIf { it in 2412..2484 || it in 5160..5885 }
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
