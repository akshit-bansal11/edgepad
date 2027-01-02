package me.akshitbansal.edgepad.link.net

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction

/** One device entry from the server's `ok` message. */
internal data class ServerDevice(
    val dev: String,
    val role: String,
    val online: Boolean,
)

/** A validated server-to-client signalling message (`docs/PROTOCOL.md`, "Remote access (direct)"). */
internal sealed interface ServerMessage {
    data class Hello(
        val nonce: String,
    ) : ServerMessage

    data class Ok(
        val devices: List<ServerDevice>,
    ) : ServerMessage

    data class Msg(
        val from: String,
        val sid: String,
        val body: String,
    ) : ServerMessage

    data class Removed(
        val dev: String,
    ) : ServerMessage

    data class Err(
        val code: String,
    ) : ServerMessage

    data object Pong : ServerMessage
}

/** A validated laptop-to-phone sealed signalling message. */
internal sealed interface LaptopSignal {
    data class Ready(
        val np: String,
        val nl: String,
    ) : LaptopSignal

    data class Answer(
        val np: String,
        val nl: String,
        val sdp: String,
    ) : LaptopSignal

    data class No(
        val np: String,
        val why: String,
    ) : LaptopSignal
}

/**
 * Strict, minimal JSON encoder and decoder for the phone's signalling messages. Avoids `org.json`, which is absent in
 * JVM unit tests, and rejects duplicate keys, extra fields, wrong types, deep nesting, and trailing text.
 */
internal object RemoteJson {
    private const val MAX_DEPTH = 3
    private const val MAX_DEVICES = 7
    private const val MAX_STRING = SignalSocket.MAX_MESSAGE_BYTES
    private val serverNonceShape = Regex("[A-Za-z0-9_-]{43}")
    private val bodyShape = Regex("[A-Za-z0-9_-]{1,8192}")
    private val roles = setOf("laptop", "phone")
    private val errorCodes = setOf("denied", "offline", "full", "rate", "update", "bad")
    private val refuseReasons = setOf("busy", "off")

    fun encodeAuth(
        dev: String,
        sig: String,
    ): String = """{"t":"auth","v":1,"dev":"$dev","sig":"$sig"}"""

    fun encodeMsg(
        to: String,
        sid: String,
        body: String,
    ): String = """{"t":"msg","to":"$to","sid":"$sid","body":"$body"}"""

    fun encodeRemove(dev: String): String = """{"t":"remove","dev":"$dev"}"""

    fun encodeHello(np: String): ByteArray = """{"k":"hello","np":"$np"}""".toByteArray(Charsets.UTF_8)

    fun encodeOffer(
        np: String,
        nl: String,
        sdp: String,
    ): ByteArray = """{"k":"offer","np":"$np","nl":"$nl","sdp":"${escape(sdp)}"}""".toByteArray(Charsets.UTF_8)

    fun parseServer(raw: String): ServerMessage? {
        val map = parseObject(raw) ?: return null
        return when (map["t"] as? String) {
            "hello" -> parseServerHello(map)
            "ok" -> parseServerOk(map)
            "msg" -> parseServerMsg(map)
            "removed" -> parseServerRemoved(map)
            "err" -> parseServerErr(map)
            "pong" -> if (map.size == 1) ServerMessage.Pong else null
            else -> null
        }
    }

    fun parseLaptopSignal(bytes: ByteArray): LaptopSignal? {
        val text = decodeUtf8(bytes) ?: return null
        val map = parseObject(text) ?: return null
        return when (map["k"] as? String) {
            "ready" -> parseReady(map)
            "answer" -> parseAnswer(map)
            "no" -> parseNo(map)
            else -> null
        }
    }

    private fun parseServerHello(map: Map<String, Any?>): ServerMessage.Hello? {
        if (map.size != 3 || map["v"] != 1L) return null
        val nonce = map["nonce"] as? String ?: return null
        return if (serverNonceShape.matches(nonce)) ServerMessage.Hello(nonce) else null
    }

    private fun parseServerOk(map: Map<String, Any?>): ServerMessage.Ok? {
        if (map.size != 2) return null
        val list = map["devices"] as? List<*> ?: return null
        if (list.size > MAX_DEVICES) return null
        val devices = ArrayList<ServerDevice>(list.size)
        for (entry in list) {
            val device = parseDevice(entry) ?: return null
            devices.add(device)
        }
        return ServerMessage.Ok(devices)
    }

    private fun parseDevice(entry: Any?): ServerDevice? {
        val obj = entry as? Map<*, *> ?: return null
        if (obj.size != 5) return null
        val dev = obj["dev"] as? String ?: return null
        val role = obj["role"] as? String ?: return null
        val added = obj["added"]
        val seen = obj["seen"]
        val online = obj["online"] as? Boolean ?: return null
        if (!RemoteCrypto.isId(dev) || role !in roles || added !is Long || seen !is Long) return null
        return ServerDevice(dev, role, online)
    }

    private fun parseServerMsg(map: Map<String, Any?>): ServerMessage.Msg? {
        if (map.size != 4) return null
        val from = map["from"] as? String ?: return null
        val sid = map["sid"] as? String ?: return null
        val body = map["body"] as? String ?: return null
        if (!RemoteCrypto.isId(from) || !RemoteCrypto.isId(sid) || !bodyShape.matches(body)) return null
        return ServerMessage.Msg(from, sid, body)
    }

    private fun parseServerRemoved(map: Map<String, Any?>): ServerMessage.Removed? {
        if (map.size != 2) return null
        val dev = map["dev"] as? String ?: return null
        return if (RemoteCrypto.isId(dev)) ServerMessage.Removed(dev) else null
    }

    private fun parseServerErr(map: Map<String, Any?>): ServerMessage.Err? {
        if (map.size != 2) return null
        val code = map["code"] as? String ?: return null
        return if (code in errorCodes) ServerMessage.Err(code) else null
    }

    private fun parseReady(map: Map<String, Any?>): LaptopSignal.Ready? {
        if (map.size != 3) return null
        val np = map["np"] as? String ?: return null
        val nl = map["nl"] as? String ?: return null
        if (!RemoteCrypto.isId(np) || !RemoteCrypto.isId(nl)) return null
        return LaptopSignal.Ready(np, nl)
    }

    private fun parseAnswer(map: Map<String, Any?>): LaptopSignal.Answer? {
        if (map.size != 4) return null
        val np = map["np"] as? String ?: return null
        val nl = map["nl"] as? String ?: return null
        val sdp = map["sdp"] as? String ?: return null
        if (!RemoteCrypto.isId(np) || !RemoteCrypto.isId(nl)) return null
        val sdpBytes = sdp.toByteArray(Charsets.UTF_8).size
        if (sdpBytes !in 1..Rtc.MAX_SDP) return null
        return LaptopSignal.Answer(np, nl, sdp)
    }

    private fun parseNo(map: Map<String, Any?>): LaptopSignal.No? {
        if (map.size != 3) return null
        val np = map["np"] as? String ?: return null
        val why = map["why"] as? String ?: return null
        if (!RemoteCrypto.isId(np) || why !in refuseReasons) return null
        return LaptopSignal.No(np, why)
    }

    private fun parseObject(text: String): Map<String, Any?>? {
        val reader = Reader(text)
        reader.skipSpace()
        val obj = reader.readObject(0) ?: return null
        reader.skipSpace()
        return if (reader.atEnd) obj else null
    }

    private fun decodeUtf8(bytes: ByteArray): String? =
        try {
            Charsets.UTF_8
                .newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes))
                .toString()
        } catch (e: CharacterCodingException) {
            null
        }

    private fun escape(text: String): String {
        val out = StringBuilder(text.length + 16)
        for (ch in text) {
            when (ch) {
                '"' -> {
                    out.append("\\\"")
                }

                '\\' -> {
                    out.append("\\\\")
                }

                '\b' -> {
                    out.append("\\b")
                }

                '\u000C' -> {
                    out.append("\\f")
                }

                '\n' -> {
                    out.append("\\n")
                }

                '\r' -> {
                    out.append("\\r")
                }

                '\t' -> {
                    out.append("\\t")
                }

                else -> {
                    if (ch.code < 0x20) {
                        out.append("\\u").append(ch.code.toString(16).padStart(4, '0'))
                    } else {
                        out.append(ch)
                    }
                }
            }
        }
        return out.toString()
    }

    private class Reader(
        private val text: String,
    ) {
        private var pos = 0

        val atEnd: Boolean get() = pos >= text.length

        fun skipSpace() {
            while (!atEnd && (text[pos] == ' ' || text[pos] == '\t' || text[pos] == '\n' || text[pos] == '\r')) {
                pos++
            }
        }

        fun readValue(depth: Int): Any? {
            if (depth > MAX_DEPTH) return null
            skipSpace()
            if (atEnd) return null
            return when (text[pos]) {
                '{' -> readObject(depth)
                '[' -> readArray(depth)
                '"' -> readString()
                't' -> readLiteral("true", true)
                'f' -> readLiteral("false", false)
                in '0'..'9', '-' -> readLong()
                else -> null
            }
        }

        fun readObject(depth: Int): Map<String, Any?>? {
            if (depth > MAX_DEPTH || !consume('{')) return null
            skipSpace()
            val out = LinkedHashMap<String, Any?>()
            if (consume('}')) return out
            while (true) {
                skipSpace()
                val key = readString() ?: return null
                // Duplicate keys could let two parsers disagree on which value wins.
                if (out.containsKey(key)) return null
                skipSpace()
                if (!consume(':')) return null
                val value = readValue(depth + 1) ?: return null
                out[key] = value
                skipSpace()
                if (consume('}')) return out
                if (!consume(',')) return null
            }
        }

        private fun readArray(depth: Int): List<Any?>? {
            pos++
            skipSpace()
            val out = ArrayList<Any?>()
            if (!atEnd && text[pos] == ']') {
                pos++
                return out
            }
            while (true) {
                val value = readValue(depth + 1) ?: return null
                out.add(value)
                skipSpace()
                if (consume(']')) return out
                if (!consume(',')) return null
            }
        }

        private fun readString(): String? {
            if (!consume('"')) return null
            val out = StringBuilder()
            while (!atEnd) {
                val ch = text[pos++]
                if (ch == '"') return out.toString()
                if (ch.code < 0x20 || out.length >= MAX_STRING) return null
                if (ch != '\\') {
                    out.append(ch)
                    continue
                }
                if (atEnd) return null
                val next = text[pos++]
                when (next) {
                    '"', '\\', '/' -> out.append(next)
                    'b' -> out.append('\b')
                    'f' -> out.append('\u000C')
                    'n' -> out.append('\n')
                    'r' -> out.append('\r')
                    't' -> out.append('\t')
                    'u' -> out.append(readUnicode() ?: return null)
                    else -> return null
                }
            }
            return null
        }

        private fun readUnicode(): Char? {
            if (pos + 4 > text.length) return null
            val hex = text.substring(pos, pos + 4)
            pos += 4
            return hex.toIntOrNull(16)?.toChar()
        }

        private fun readLiteral(
            word: String,
            value: Boolean,
        ): Boolean? {
            if (!text.startsWith(word, pos)) return null
            pos += word.length
            return value
        }

        private fun readLong(): Long? {
            val start = pos
            if (consume('-')) {
                if (atEnd) return null
            }
            if (!atEnd && text[pos] == '0') {
                pos++
            } else if (!atEnd && text[pos] in '1'..'9') {
                while (!atEnd && text[pos] in '0'..'9') pos++
            } else {
                return null
            }
            return text.substring(start, pos).toLongOrNull()
        }

        private fun consume(expected: Char): Boolean {
            if (atEnd || text[pos] != expected) return false
            pos++
            return true
        }
    }
}
