package me.akshitbansal.edgepad.link

import android.bluetooth.BluetoothDevice
import me.akshitbansal.edgepad.link.net.RelayDial
import me.akshitbansal.edgepad.link.net.Sas
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress

/** The byte pipe a [LaptopLink] runs its frames over, once a [LinkTransport] has opened it. */
class Streams(
    val input: InputStream,
    val output: OutputStream,
)

/**
 * How a [LaptopLink] reaches its laptop: Bluetooth RFCOMM, or TCP over Wi-Fi or USB tethering with the EDGL1
 * handshake in front. [open] blocks on the link's thread until the frames can flow. An [IOException] from it that
 * is not a [LinkFailure] means the laptop was never reached. [close] may run on any thread at any time, before or
 * during [open], and ends it; it is also how a pairing in progress is cancelled.
 */
interface LinkTransport {
    /**
     * [showCode] is called on this thread when a pairing needs the owner to type a code on the laptop, and
     * [confirmed] once the laptop has answered, blocking until the owner says on the phone whether the laptop
     * accepted the code. Nothing is kept unless it returns true.
     */
    fun open(
        showCode: (Sas) -> Unit,
        confirmed: () -> Boolean,
    ): Streams

    /**
     * How long the writer may hold a run of motion to batch it before writing, in milliseconds. 0 writes at once,
     * which is what a link that drains fast wants; see [PacedBatch].
     */
    val writePaceMs: Int get() = 0

    /** The address of the laptop this transport is connected to, or null (Bluetooth, or not connected yet). */
    val peer: InetAddress? get() = null

    /** What the live link really runs over, when this phone can tell; null leaves the saved label. */
    val via: Transport? get() = null

    /** The device id to send as TEXT 43 once the laptop has taken this phone; null on a link that sends none. */
    val deviceId: String? get() = null

    /**
     * The link id to send as TEXT 58, so auto-lock knows this phone when it changes to another kind of link; null on a
     * network link, whose address already is that id. Read on the link thread: the first one ever is written to disk.
     */
    fun linkId(): String? = null

    /**
     * TEXT 62 from the laptop: its relay address, empty for none. Only a network transport, which has proved which
     * paired laptop it talks to, keeps it.
     */
    fun relayAddress(address: String) {}

    /**
     * TEXT 69 from the laptop: remote join ("1\naccountId\nlaptopDev"), or empty for off. Only a proved local network
     * transport handles it; empty deletes the saved record and device key off the main thread.
     */
    fun remoteJoin(text: String): Pair<String, String>? = null

    /** Dials more sockets the way this one came, when it came through the relay or direct remote path; null else. */
    val relayDial: RelayDial? get() = null

    /** True only when this link connected through direct remote access (not local or legacy relay). */
    val isRemote: Boolean get() = false

    fun close()
}

/** A transport that reached the laptop and was turned away, with the reason the user is shown. */
class LinkFailure(
    val closure: LaptopLink.Closure,
) : IOException(closure.cause.name)

/** What starts a [Target.Network]'s key; the rest is the laptop id in lower-case hex. */
internal const val NET_KEY = "net:"

/** What a connect is aimed at. [key] is what the activity compares laptops by, and [Laptop.id]. */
sealed interface Target {
    val key: String

    class Bluetooth(
        val device: BluetoothDevice,
    ) : Target {
        override val key: String get() = device.address
    }

    /**
     * [pairAgain] pairs even when a key for [laptopId] is stored, for the user's "Pair again": a stored key is only
     * ever replaced by a pairing its owner confirmed, never dropped because the network said so.
     */
    class Network(
        val laptopId: ByteArray,
        val name: String,
        val hosts: List<InetAddress>,
        val port: Int,
        val pairAgain: Boolean = false,
        /** The one-time secret of a scanned pairing QR code: this attempt pairs by it. One attempt only, never retried. */
        val qrSecret: ByteArray? = null,
    ) : Target {
        override val key: String = NET_KEY + laptopId.joinToString("") { "%02x".format(it) }

        /** This laptop again, for the user's "Pair again": the next attempt pairs with a new code. */
        fun again(): Network = Network(laptopId, name, hosts, port, pairAgain = true)
    }
}
