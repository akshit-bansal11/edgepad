package me.akshitbansal.edgepad.protocol

/** A stream of this phone a laptop can ask for, as TEXT 65 and 66 name it. */
enum class StreamKind(
    val token: String,
) {
    SCREEN("screen"),
    CAMERA("camera"),
}

/** Where such a stream stands, as TEXT 66 says it. */
enum class StreamState(
    val token: String,
) {
    OFF("off"),
    ASKING("asking"),
    STARTING("starting"),
    LIVE("live"),
    DENIED("denied"),
    LOCKED("locked"),
    ERROR("error"),
    ;

    fun of(kind: StreamKind): String = "${kind.token}/$token"
}

/** TEXT 65: a laptop starts or stops one of this phone's streams. [front] matters to a camera start alone. */
data class StreamAsk(
    val kind: StreamKind,
    val start: Boolean,
    val front: Boolean = false,
) {
    companion object {
        /** Null for anything this build does not know, which is then ignored. */
        fun parse(text: String): StreamAsk? =
            when (text) {
                "screen/start" -> StreamAsk(StreamKind.SCREEN, start = true)
                "screen/stop" -> StreamAsk(StreamKind.SCREEN, start = false)
                "camera/start/front" -> StreamAsk(StreamKind.CAMERA, start = true, front = true)
                "camera/start/back" -> StreamAsk(StreamKind.CAMERA, start = true)
                "camera/stop" -> StreamAsk(StreamKind.CAMERA, start = false)
                else -> null
            }
    }
}
