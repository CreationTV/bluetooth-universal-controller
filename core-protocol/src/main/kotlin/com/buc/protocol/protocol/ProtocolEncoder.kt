package com.buc.protocol.protocol

import com.buc.protocol.control.ControlFrame
import com.buc.protocol.profile.ProtocolConfig
import com.buc.protocol.profile.ProtocolMode

/**
 * Turns logical frames into wire bytes according to the profile's [ProtocolMode] (spec §6).
 *
 * The encoder is the single place that knows how a profile speaks, so the control path and
 * the console path cannot drift apart:
 *
 * - [ProtocolMode.BINARY_DEFAULT] – the built-in `AA 55` frame with CRC-16;
 * - [ProtocolMode.ASCII] – a human readable comma separated line;
 * - [ProtocolMode.HEX] – the raw payload bytes, no framing (the console already sends raw
 *   bytes in this mode, so the control path does the same);
 * - [ProtocolMode.CUSTOM_BINARY] – configurable header + `ver,seq,cmd,len,payload[,crc]`.
 */
object ProtocolEncoder {

    fun encodeFrame(frame: ProtocolFrame, config: ProtocolConfig): ByteArray {
        val cfg = config.sanitized()
        return when (cfg.mode) {
            ProtocolMode.BINARY_DEFAULT -> FrameCodec.encode(frame)
            ProtocolMode.HEX -> frame.payload
            ProtocolMode.ASCII -> {
                val body = if (frame.command == DefaultProtocol.CMD_CONTROL_FRAME) {
                    "C,${controlValues(frame.payload).joinToString(",")}"
                } else {
                    "0x${hex2(frame.command)},${HexCodec.formatCompact(frame.payload)}"
                }
                AsciiCodec.encode(body, cfg.asciiLineEnding)
            }
            ProtocolMode.CUSTOM_BINARY -> customFrame(
                headerHex = cfg.customHeaderHex,
                includeCrc = cfg.customIncludeCrc,
                frame = frame,
            )
        }
    }

    /** Control frame for [frame]; used by the scheduler for every tick. */
    fun encodeControl(frame: ControlFrame, sequence: Int, config: ProtocolConfig): ByteArray =
        encodeFrame(DefaultProtocol.encodeControlFrame(frame, sequence), config)

    /** Heartbeat (spec §15.3); ASCII/HEX modes send a short keep-alive instead of a frame. */
    fun encodeHeartbeat(sequence: Int, config: ProtocolConfig): ByteArray =
        encodeFrame(DefaultProtocol.encodeHeartbeat(sequence), config)

    /** Stop command (spec §15.4); always CONTROL priority at the caller. */
    fun encodeStop(sequence: Int, reason: Int, config: ProtocolConfig): ByteArray =
        encodeFrame(DefaultProtocol.encodeStop(sequence, reason), config)

    private fun controlValues(payload: ByteArray): List<String> {
        if (payload.size < 10) return payload.map { it.toUByte().toString() }
        val values = ArrayList<String>(5)
        for (axis in 0 until 4) {
            val raw = (payload[axis * 2].toInt() and 0xFF) or ((payload[axis * 2 + 1].toInt() and 0xFF) shl 8)
            values.add((raw.toShort()).toString())
        }
        values.add(((payload[8].toInt() and 0xFF) or ((payload[9].toInt() and 0xFF) shl 8)).toString())
        return values
    }

    private fun customFrame(headerHex: String, includeCrc: Boolean, frame: ProtocolFrame): ByteArray {
        val header = when (val parsed = HexCodec.parse(headerHex)) {
            is HexParseResult.Success -> parsed.bytes
            is HexParseResult.Invalid -> byteArrayOf(0xAA.toByte(), 0x55)
        }
        val payload = frame.payload
        val total = header.size + 1 + 2 + 1 + 2 + payload.size + if (includeCrc) 2 else 0
        val out = ByteArray(total)
        var index = 0
        header.copyInto(out, index); index += header.size
        out[index++] = frame.version.toByte()
        out[index++] = (frame.sequence and 0xFF).toByte()
        out[index++] = ((frame.sequence shr 8) and 0xFF).toByte()
        out[index++] = frame.command.toByte()
        out[index++] = (payload.size and 0xFF).toByte()
        out[index++] = ((payload.size shr 8) and 0xFF).toByte()
        payload.copyInto(out, index); index += payload.size
        if (includeCrc) {
            val crc = Crc16.modbus(out, header.size, index - header.size)
            val bytes = Crc16.toBytes(crc)
            out[index++] = bytes[0]
            out[index] = bytes[1]
        }
        return out
    }

    private fun hex2(value: Int): String = value.toString(16).uppercase().padStart(2, '0')
}
