package me.akshitbansal.edgepad.link.net

/**
 * What a relay is told of a pairing: an id to meet under and a token to prove the two belong together, both from the
 * pairing key by HKDF-SHA256, which gives nothing back about the key. Checked against protocol/relay-vectors.txt
 * here and on the laptop. Neither is ever logged.
 */
internal object RelayKeys {
    private const val ID_BYTES = 16
    private const val TOKEN_BYTES = 32

    fun id(pairingKey: ByteArray): String = derive(pairingKey, "edgepad relay id v1", ID_BYTES)

    fun token(pairingKey: ByteArray): String = derive(pairingKey, "edgepad relay token v1", TOKEN_BYTES)

    private fun derive(
        pairingKey: ByteArray,
        info: String,
        length: Int,
    ): String {
        val prk = LinkCrypto.extract(ByteArray(0), pairingKey)
        return LinkKeys.hex(LinkCrypto.expand(prk, info.toByteArray(Charsets.US_ASCII), length))
    }
}
