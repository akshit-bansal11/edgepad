package me.akshitbansal.edgepad.link.blob

import me.akshitbansal.edgepad.protocol.Frame

/**
 * A [BlobReceiver] that also keeps the label of the BLOB_BEGIN in flight and hands it over with the finished blob, which
 * is what every sink of the laptop's blobs needs: the label is the blob's own name (an id, a token), and it arrives only
 * in the BEGIN. One blob is in flight at a time, so one label is enough.
 *
 * @param cap As [BlobReceiver]'s.
 * @param completed Handed the kind, the label and the checked bytes; false drops them.
 */
class LabelledBlobReceiver(
    cap: (Int) -> Long?,
    private val completed: (kind: Int, label: String, data: ByteArray) -> Boolean,
) {
    private var label = ""
    private val receiver = BlobReceiver(cap) { kind, data, _ -> completed(kind, label, data) }

    /** One blob frame from this link's laptop. */
    fun take(frame: Frame) {
        if (frame is Frame.BlobBegin) label = frame.label
        receiver.take(frame)
    }
}
