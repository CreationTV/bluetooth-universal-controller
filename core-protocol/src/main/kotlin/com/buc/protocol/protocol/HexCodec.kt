package com.buc.protocol.protocol

/** Result of parsing user-typed HEX. */
sealed interface HexParseResult {
    class Success(val bytes: ByteArray) : HexParseResult

    class Invalid(val message: String) : HexParseResult
}

/**
 * HEX codec for the console (spec §6.2).
 *
 * Accepts whitespace separated and compact forms ("AA 55 01" / "AA5501"), mixed case,
 * and whitespace variants (space, tab, newline, comma). Rejects odd digit counts and
 * non hex characters instead of silently dropping bytes.
 */
object HexCodec {

    private val separators = charArrayOf(' ', '\t', '\n', '\r', ',', '-', '_', ':')

    fun parse(input: String): HexParseResult {
        val stripped = StringBuilder(input.length)
        for (ch in input) {
            if (ch.isWhitespace() || ch in separators) continue
            stripped.append(ch)
        }
        if (stripped.isEmpty()) return HexParseResult.Invalid("输入为空")
        if (stripped.length % 2 != 0) {
            return HexParseResult.Invalid("HEX 字节个数为奇数（去空格后 ${stripped.length} 位）")
        }
        val out = ByteArray(stripped.length / 2)
        var i = 0
        while (i < stripped.length) {
            val hi = hexValue(stripped[i])
            val lo = hexValue(stripped[i + 1])
            if (hi < 0 || lo < 0) {
                val bad = if (hi < 0) stripped[i] else stripped[i + 1]
                return HexParseResult.Invalid("非法 HEX 字符 '$bad'（位置 ${i + 1}）")
            }
            out[i / 2] = ((hi shl 4) or lo).toByte()
            i += 2
        }
        return HexParseResult.Success(out)
    }

    /** Uppercase, space separated, e.g. "AA 55 01 02". */
    fun format(bytes: ByteArray, separator: String = " "): String =
        bytes.joinToString(separator) { "%02X".format(it.toInt() and 0xFF) }

    /** Compact uppercase form, e.g. "AA5501". */
    fun formatCompact(bytes: ByteArray): String =
        bytes.joinToString("") { "%02X".format(it.toInt() and 0xFF) }

    private fun hexValue(ch: Char): Int = when (ch) {
        in '0'..'9' -> ch - '0'
        in 'a'..'f' -> ch - 'a' + 10
        in 'A'..'F' -> ch - 'A' + 10
        else -> -1
    }
}
