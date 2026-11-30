package com.buc.protocol.protocol

/**
 * One decoded application frame of the default binary protocol (spec §6.5).
 *
 * Sequence and version are carried in the frame so ACK matching and diagnostics do
 * not need side channels.
 */
class ProtocolFrame(
    val version: Int,
    val sequence: Int,
    val command: Int,
    val payload: ByteArray,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ProtocolFrame) return false
        return version == other.version &&
            sequence == other.sequence &&
            command == other.command &&
            payload.contentEquals(other.payload)
    }

    override fun hashCode(): Int {
        var result = version
        result = 31 * result + sequence
        result = 31 * result + command
        result = 31 * result + payload.contentHashCode()
        return result
    }

    override fun toString(): String =
        "ProtocolFrame(v=$version, seq=$sequence, cmd=0x%02X, payload=%s)".format(
            command,
            HexCodec.format(payload),
        )
}

/** Strict single-frame decode result. */
sealed interface FrameDecodeResult {
    class Success(val frame: ProtocolFrame) : FrameDecodeResult

    class Failure(val reason: String) : FrameDecodeResult
}
