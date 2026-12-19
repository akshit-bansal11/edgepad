package me.akshitbansal.edgepad.link

import me.akshitbansal.edgepad.link.wake.MagicPacket
import java.net.InetAddress
import java.net.UnknownHostException

/**
 * A laptop this phone remembers across launches. [id] is the [Target.key] it was reached by: never the id a Bluetooth
 * laptop claims in TEXT DEVICE, which nothing proves. So a laptop used over Bluetooth and the network is two lines and
 * two rows. [kind] is the transport last used. [autoConnect] says it connects when the app opens: a connect turns it
 * on, Disconnect off. [mac] is the hardware address TEXT 51 MAC_ADDRESS last gave over Wi-Fi, 12 lowercase hex digits,
 * empty when the laptop shares none; Forget takes it with the line.
 */
data class SavedLaptop(
    val id: String,
    val kind: Transport,
    val name: String,
    val btAddress: String = "",
    val hosts: List<String> = emptyList(),
    val port: Int = 0,
    val autoConnect: Boolean = true,
    val mac: String = "",
) {
    val keys: Set<String> get() = setOf(id, btAddress) - ""

    fun isIn(keys: Set<String>): Boolean = id in keys || btAddress in keys

    /** Where to reach it over the network, or null when it has no laptop id or no address to try. */
    fun networkTarget(): Target.Network? {
        val laptopId = id.takeIf { it.startsWith(NET_KEY) }?.let { parseHex(it.removePrefix(NET_KEY)) } ?: return null
        val addresses =
            hosts.mapNotNull { host ->
                try {
                    // Only literals get here, so this never touches DNS: see [isLiteral].
                    InetAddress.getByName(host)
                } catch (e: UnknownHostException) {
                    // "fe80::1%rndis0" once that interface is gone: the laptop's other addresses still count.
                    null
                }
            }
        return if (addresses.isEmpty()) null else Target.Network(laptopId, name, addresses, port)
    }
}

/**
 * One line a laptop: `id, kind, name, Bluetooth address, hosts, port, auto-connect` separated by tabs, then `mac`
 * only when there is one, so a line without it still reads in an older build; hosts are comma-separated.
 */
internal fun encodeSaved(list: List<SavedLaptop>): String =
    list.joinToString("\n") { laptop ->
        val fields =
            listOf(
                laptop.id,
                laptop.kind.name,
                laptop.name.replace(LINE_BREAKERS, " "),
                laptop.btAddress,
                laptop.hosts.joinToString(","),
                laptop.port.toString(),
                if (laptop.autoConnect) "1" else "0",
            )
        (if (laptop.mac.isEmpty()) fields else fields + laptop.mac).joinToString("\t")
    }

/** A line that does not read is skipped: losing one laptop beats losing them all, or failing to open. */
internal fun decodeSaved(text: String): List<SavedLaptop> = text.lineSequence().mapNotNull(::decodeLine).toList()

private fun decodeLine(line: String): SavedLaptop? {
    val fields = line.split('\t')
    if (fields.size !in SAVED_FIELDS..SAVED_FIELDS + 1 || fields[0].isEmpty()) return null
    val kind = Transport.entries.firstOrNull { it.name == fields[1] } ?: return null
    val port = fields[5].toIntOrNull()?.takeIf { it in 0..MAX_PORT } ?: return null
    val hosts = fields[4].split(',').filter(::isLiteral)
    val mac = fields.getOrNull(SAVED_FIELDS)?.let(MagicPacket::mac).orEmpty()
    return SavedLaptop(fields[0], kind, fields[2], fields[3], hosts, port, fields[6] == "1", mac)
}

/**
 * An address [InetAddress.getByName] parses without a lookup, which on the main thread would throw: a strict IPv4 or
 * IPv6 literal and nothing else. "a:b" or "host:80" has a colon but is neither, and fell through to DNS (#129).
 */
private fun isLiteral(host: String): Boolean = if (':' in host) isIpv6(host) else isIpv4(host)

/**
 * Four dot-separated numbers from 0 to 255, ASCII digits only and no leading zero (a resolver may read "010" as
 * octal, and Unicode digits are not numeric to it). "256.1.1.1" or "1..2" in a hand-edited line made
 * [InetAddress.getByName] fall back to a lookup, which throws on the main thread (#129).
 */
private fun isIpv4(host: String): Boolean {
    val parts = host.split('.')
    return parts.size == IPV4_PARTS &&
        parts.all { part ->
            part.length in 1..3 &&
                part.all { it in '0'..'9' } &&
                (part.length == 1 || part[0] != '0') &&
                part.toInt() <= MAX_OCTET
        }
}

/**
 * Hex groups of up to four digits split by ':', at most one "::" for a run of zero groups, eight groups in all (fewer
 * with "::"), and an optional "%scope" of ASCII letters and digits, as [InetAddress.getHostAddress] writes a link-local
 * address. A dotted IPv4 tail is not accepted: nothing here saves one.
 */
private fun isIpv6(host: String): Boolean {
    val at = host.indexOf('%')
    if (at >= 0) {
        val scope = host.substring(at + 1)
        if (scope.isEmpty() || !scope.all { it in '0'..'9' || it in 'a'..'z' || it in 'A'..'Z' }) return false
    }
    val address = if (at >= 0) host.substring(0, at) else host
    val gap = address.indexOf("::")
    if (gap >= 0 && address.indexOf("::", gap + 1) >= 0) return false
    val head = if (gap >= 0) address.substring(0, gap) else address
    val tail = if (gap >= 0) address.substring(gap + 2) else ""
    val groups = listOf(head, tail).filter { it.isNotEmpty() }.flatMap { it.split(':') }
    val hex = { g: String -> g.length in 1..4 && g.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' } }
    return groups.all(hex) && if (gap >= 0) groups.size < IPV6_GROUPS else groups.size == IPV6_GROUPS
}

private const val IPV4_PARTS = 4
private const val IPV6_GROUPS = 8
private const val MAX_OCTET = 255

/**
 * Moves the single `laptop=AA:BB:..` of a build that had one laptop into [saved]. The caller writes the result and
 * clears the old key in one edit, so neither can happen without the other.
 */
internal fun migrateSaved(
    saved: String,
    legacy: String,
): String {
    val list = decodeSaved(saved)
    return if (list.any { it.btAddress == legacy }) {
        saved
    } else {
        encodeSaved(list + SavedLaptop(legacy, Transport.BLUETOOTH, legacy, btAddress = legacy))
    }
}

/**
 * [entry] added, or folded into every line that is the same laptop: what it does not know, they do, and a new name is
 * how a rename lands. [first] puts it at the front, the order laptops connect in, so the active one is selected again.
 * Addresses add up, the newest first: one reached over USB tethering is still found on Wi-Fi once the cable is out.
 */
internal fun rememberLaptop(
    list: List<SavedLaptop>,
    entry: SavedLaptop,
    first: Boolean,
): List<SavedLaptop> {
    val same = list.filter { it.isIn(entry.keys) }
    val at = list.indexOfFirst { it.isIn(entry.keys) }
    val merged =
        same.fold(entry) { into, old ->
            into.copy(
                id = if (into.id.startsWith(NET_KEY)) into.id else old.id,
                btAddress = into.btAddress.ifEmpty { old.btAddress },
                hosts = (into.hosts + old.hosts).distinct().take(MAX_HOSTS),
                port = if (into.port != 0) into.port else old.port,
                mac = into.mac.ifEmpty { old.mac },
            )
        }
    val rest = list - same.toSet()
    return when {
        first -> listOf(merged) + rest
        at < 0 -> rest + merged
        else -> rest.take(at) + merged + rest.drop(at)
    }
}

/** The active laptop first, so it is the one selected at the next launch. */
internal fun promoted(
    list: List<SavedLaptop>,
    keys: Set<String>,
): List<SavedLaptop> = list.sortedByDescending { it.isIn(keys) }

/** [list] without the laptops [keys] name, as Forget leaves it. */
internal fun forgotten(
    list: List<SavedLaptop>,
    keys: Set<String>,
): List<SavedLaptop> = list.filterNot { it.isIn(keys) }

/** One laptop connects by itself over one transport: the row's other entries, not [chosenKey], stop doing so. */
internal fun onlyAutoConnecting(
    list: List<SavedLaptop>,
    rowKeys: Set<String>,
    chosenKey: String,
): List<SavedLaptop> = list.map { if (it.isIn(rowKeys) && chosenKey !in it.keys) it.copy(autoConnect = false) else it }

/** What one row of Devices says about its laptop. */
enum class RowStatus { NONE, REMEMBERED, CONNECTING, AWAITING, ASKING, RECONNECTING, CONNECTED, FAILED }

/**
 * One laptop in Devices, however many ways it was seen: remembered, in [LaptopConnections], bonded, found on Wi-Fi or
 * over USB. [keys] names all of them. [network] holds one entry per transport. Bluetooth and the network are separate
 * rows, as only a pinned id joins two sightings and Bluetooth has none; [mergedRows] joins them for the list, and
 * [others] then holds the second record, so that [laptops] is every link this one row stands for.
 */
class LaptopRow(
    val keys: Set<String>,
    val name: String,
    val laptop: Laptop?,
    val saved: SavedLaptop?,
    val bluetooth: String?,
    val network: List<Found>,
    val others: List<Laptop> = emptyList(),
) {
    /** Every record in [LaptopConnections] this row stands for. */
    val laptops: List<Laptop> = listOfNotNull(laptop) + others

    /** Every transport this laptop can be connected over now, in [Transport] order. */
    val reach: List<Transport> =
        buildSet {
            if (bluetooth != null) add(Transport.BLUETOOTH)
            network.forEach { add(it.transport) }
            saved?.takeIf { it.hosts.isNotEmpty() }?.let { add(it.kind) }
            laptops.forEach { add(it.kind) }
        }.sorted()

    /** The transport a tap uses: what it is on or was last on, while that is still there. */
    val via: Transport? = (laptop?.kind ?: saved?.kind)?.takeIf { it in reach } ?: reach.firstOrNull()

    /** The sub-line when nothing more telling is to be said. */
    val detail: String =
        network
            .firstOrNull()
            ?.hosts
            ?.firstOrNull()
            ?.hostAddress
            ?: saved?.hosts?.firstOrNull()
            ?: bluetooth
            ?: ""

    val status: RowStatus
        get() {
            val laptop = laptop
            val resting = if (saved?.autoConnect == true) RowStatus.REMEMBERED else RowStatus.NONE
            val trying = laptop?.link != null || laptop?.retryTimer != null
            return when {
                laptop == null -> resting
                laptop.connected -> RowStatus.CONNECTED
                laptop.asking != null -> RowStatus.ASKING
                trying && laptop.reconnecting -> RowStatus.RECONNECTING
                trying && laptop.awaiting -> RowStatus.AWAITING
                trying -> RowStatus.CONNECTING
                laptop.failed || laptop.reconnecting -> RowStatus.FAILED
                else -> resting
            }
        }
}

private class Draft {
    val keys = HashSet<String>()
    var laptop: Laptop? = null
    var saved: SavedLaptop? = null
    var bluetooth: String? = null
    var bondedName: String? = null
    val network = ArrayList<Found>()

    private val name: String
        get() =
            laptop?.state?.laptopName
                ?: laptop?.name
                ?: saved?.name?.takeUnless { it == saved?.btAddress }
                ?: bondedName
                ?: network.firstOrNull()?.name
                ?: saved?.name
                ?: ""

    fun row() = LaptopRow(keys, name, laptop, saved, bluetooth, network)
}

/**
 * Folds every way a laptop was seen into one row, by [Target.key]. [bonded] is address to name. Sorted by name.
 */
internal fun laptopRows(
    saved: List<SavedLaptop>,
    live: List<Laptop>,
    bonded: List<Pair<String, String>>,
    found: List<Found>,
): List<LaptopRow> {
    val drafts = ArrayList<Draft>()

    fun draft(keys: Set<String>): Draft {
        val row = drafts.firstOrNull { row -> keys.any(row.keys::contains) } ?: Draft().also(drafts::add)
        row.keys.addAll(keys)
        return row
    }

    saved.forEach { draft(it.keys).saved = it }
    live.forEach { draft(setOf(it.id)).laptop = it }
    for ((address, name) in bonded) {
        draft(setOf(address)).apply {
            bluetooth = address
            bondedName = name
        }
    }
    found.forEach { draft(setOf(NET_KEY + it.idHex)).network.add(it) }
    return drafts.map(Draft::row).sortedBy { it.name.lowercase() }
}

private val LINE_BREAKERS = Regex("[\t\r\n]")
private const val SAVED_FIELDS = 7
private const val MAX_PORT = 65_535

/** The addresses kept for one laptop. Each dead one can cost a retry three seconds, so not many. */
internal const val MAX_HOSTS = 6

/**
 * [rows] with one laptop's Bluetooth row and network row made one, for the list only: they are joined when one is
 * reached over Bluetooth alone, the other over the network alone, the names match and, where both laptops have said,
 * so does the OS. The keys stay separate underneath (see [LaptopRow]), so Forget and Disconnect reach both. The row
 * of [selected], else the one furthest along, speaks for the pair.
 */
internal fun mergedRows(
    rows: List<LaptopRow>,
    selected: Laptop?,
): List<LaptopRow> {
    val out = ArrayList<LaptopRow>()
    for (row in rows) {
        val at = out.indexOfFirst { sameMachine(it, row) }
        if (at < 0) out.add(row) else out[at] = joined(out[at], row, selected)
    }
    return out
}

private fun sameMachine(
    a: LaptopRow,
    b: LaptopRow,
): Boolean {
    val bluetoothAndNetwork =
        (a.reach == listOf(Transport.BLUETOOTH) && Transport.BLUETOOTH !in b.reach && b.reach.isNotEmpty()) ||
            (b.reach == listOf(Transport.BLUETOOTH) && Transport.BLUETOOTH !in a.reach && a.reach.isNotEmpty())
    if (!bluetoothAndNetwork || !a.name.trim().equals(b.name.trim(), ignoreCase = true)) return false
    val x = a.laptops.firstNotNullOfOrNull { it.state.os }
    val y = b.laptops.firstNotNullOfOrNull { it.state.os }
    return x == null || y == null || x == y
}

private fun joined(
    a: LaptopRow,
    b: LaptopRow,
    selected: Laptop?,
): LaptopRow {
    val every = a.laptops + b.laptops
    val first = every.firstOrNull { it === selected } ?: every.maxByOrNull(::progress)
    val saved = listOfNotNull(a.saved, b.saved)
    val kept = saved.firstOrNull { it.hosts.isNotEmpty() } ?: saved.firstOrNull()
    return LaptopRow(
        a.keys + b.keys,
        a.name,
        first,
        kept,
        a.bluetooth ?: b.bluetooth,
        a.network + b.network,
        every.filter { it !== first },
    )
}

/** How far along a laptop's record is, so the row of two shows the one that is doing something. */
private fun progress(laptop: Laptop): Int =
    when {
        laptop.connected -> 3
        laptop.asking != null -> 2
        laptop.link != null || laptop.retryTimer != null -> 1
        else -> 0
    }
