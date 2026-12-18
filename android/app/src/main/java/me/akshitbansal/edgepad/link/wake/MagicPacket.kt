package me.akshitbansal.edgepad.link.wake

/**
 * Wake-on-LAN's magic packet and the TEXT 51 MAC_ADDRESS it is built from. Pure, so a test checks every byte. A
 * hardware address is never logged.
 */
object MagicPacket {
    private const val MAC_DIGITS = 12
    private const val MAC_BYTES = 6
    private const val REPEATS = 16
    private const val HEX = 16

    /** What a magic packet is long: 6 bytes of 0xFF, then the address 16 times. */
    const val SIZE = MAC_BYTES + MAC_BYTES * REPEATS

    /** [text] when it is exactly 12 lowercase hex digits and not all zero, as TEXT 51 must be; else null. */
    fun mac(text: String): String? =
        text.takeIf { mac ->
            mac.length == MAC_DIGITS && mac.all { it in '0'..'9' || it in 'a'..'f' } && mac.any { it != '0' }
        }

    /** The packet that wakes the machine with [mac], which [mac] has already accepted. */
    fun bytes(mac: String): ByteArray {
        val address = ByteArray(MAC_BYTES) { mac.substring(it * 2, it * 2 + 2).toInt(HEX).toByte() }
        return ByteArray(SIZE) { if (it < MAC_BYTES) 0xFF.toByte() else address[it % MAC_BYTES] }
    }

    /** The directed broadcast address of the IPv4 network [address] / [prefix] is on. */
    fun broadcast(
        address: ByteArray,
        prefix: Int,
    ): ByteArray = ByteArray(address.size) { (address[it].toInt() or (BYTE ushr kept(prefix, it))).toByte() }

    /** Whether two IPv4 addresses are on the same network of [prefix] bits. */
    fun sameNetwork(
        a: ByteArray,
        b: ByteArray,
        prefix: Int,
    ): Boolean =
        a.size == b.size &&
            a.indices.all { i ->
                val mask = (BYTE shl (BITS - kept(prefix, i))) and BYTE
                (a[i].toInt() and mask) == (b[i].toInt() and mask)
            }

    /** How many of byte [i]'s bits the network part of a [prefix]-bit mask covers. */
    private fun kept(
        prefix: Int,
        i: Int,
    ): Int = (prefix - i * BITS).coerceIn(0, BITS)

    private const val BYTE = 0xFF
    private const val BITS = 8
}
