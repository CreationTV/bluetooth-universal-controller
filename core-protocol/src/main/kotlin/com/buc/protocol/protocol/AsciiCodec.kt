package com.buc.protocol.protocol

import java.nio.charset.StandardCharsets

@kotlinx.serialization.Serializable
enum class LineEnding(val label: String, val suffix: String) {
    NONE("无", ""),
    LF("LF (\\n)", "\n"),
    CR("CR (\\r)", "\r"),
    CRLF("CRLF (\\r\\n)", "\r\n"),
}

/**
 * ASCII / UTF-8 text codec (spec §6.1).
 *
 * The console sends UTF-8 so that Chinese text in a MCU log still renders, while the
 * wire format stays byte-compatible with plain ASCII for all control commands.
 */
object AsciiCodec {

    fun encode(text: String, ending: LineEnding = LineEnding.NONE): ByteArray =
        (text + ending.suffix).toByteArray(StandardCharsets.UTF_8)

    fun decode(bytes: ByteArray): String = String(bytes, StandardCharsets.UTF_8)

    /**
     * Human readable text for the console's ASCII view: printable ASCII and CJK are
     * kept, control characters are rendered as escapes so a stray 0x00 cannot break
     * the Compose text layout.
     */
    fun toDisplayString(bytes: ByteArray): String {
        val decoded = decode(bytes)
        val out = StringBuilder(decoded.length + 8)
        for (ch in decoded) {
            when {
                ch == '\n' -> out.append("\\n")
                ch == '\r' -> out.append("\\r")
                ch == '\t' -> out.append("\\t")
                ch.code in 0x20..0x7E -> out.append(ch)
                ch.code >= 0x80 -> out.append(ch)
                else -> out.append("\\x%02X".format(ch.code))
            }
        }
        return out.toString()
    }

    /**
     * Printable-only preview used for scanned device names and other short strings
     * that may contain non printable bytes from a sloppy peripheral.
     */
    fun sanitizeForDisplay(text: String): String = text.map { ch ->
        if (ch.code < 0x20 || ch.code == 0x7F) ' ' else ch
    }.joinToString("").trim()
}
