package com.buc.protocol.protocol

import com.buc.protocol.control.ControlFrame

/**
 * The APP provided example protocol (spec §6.5).
 *
 * This is deliberately *one* protocol among many: a DeviceProfile can switch to ASCII,
 * plain HEX or a custom binary layout. Nothing here knows about the MCU model, so
 * adapting a new peripheral never requires touching the communication engine.
 */
object DefaultProtocol {

    const val VERSION: Int = FrameCodec.PROTOCOL_VERSION

    const val CMD_HEARTBEAT: Int = 0x01
    const val CMD_CONTROL_FRAME: Int = 0x10
    const val CMD_STOP: Int = 0x11
    const val CMD_ACK: Int = 0x80
    const val CMD_DEVICE_STATUS: Int = 0x81
    const val CMD_ERROR_REPORT: Int = 0x82

    /** 4 x int16 axes + 1 x uint16 buttons, little endian. */
    const val CONTROL_PAYLOAD_SIZE: Int = 10

    fun controlPayload(frame: ControlFrame): ByteArray {
        val f = frame.clamped()
        val out = ByteArray(CONTROL_PAYLOAD_SIZE)
        writeInt16(out, 0, f.leftX)
        writeInt16(out, 2, f.leftY)
        writeInt16(out, 4, f.rightX)
        writeInt16(out, 6, f.rightY)
        val buttons = f.buttons and 0xFFFF
        out[8] = (buttons and 0xFF).toByte()
        out[9] = ((buttons ushr 8) and 0xFF).toByte()
        return out
    }

    /** Returns null when the payload is not exactly [CONTROL_PAYLOAD_SIZE] bytes. */
    fun decodeControlPayload(payload: ByteArray): ControlFrame? {
        if (payload.size != CONTROL_PAYLOAD_SIZE) return null
        val buttons = (payload[8].toInt() and 0xFF) or ((payload[9].toInt() and 0xFF) shl 8)
        return ControlFrame(
            leftX = readInt16(payload, 0),
            leftY = readInt16(payload, 2),
            rightX = readInt16(payload, 4),
            rightY = readInt16(payload, 6),
            buttons = buttons,
        )
    }

    fun encodeControlFrame(frame: ControlFrame, sequence: Int): ProtocolFrame = ProtocolFrame(
        version = VERSION,
        sequence = sequence,
        command = CMD_CONTROL_FRAME,
        payload = controlPayload(frame),
    )

    fun encodeHeartbeat(sequence: Int): ProtocolFrame = ProtocolFrame(
        version = VERSION,
        sequence = sequence,
        command = CMD_HEARTBEAT,
        payload = ByteArray(0),
    )

    /** Emergency stop / stop command. Payload is a single reason byte. */
    fun encodeStop(sequence: Int, reason: Int = 0): ProtocolFrame = ProtocolFrame(
        version = VERSION,
        sequence = sequence,
        command = CMD_STOP,
        payload = byteArrayOf((reason and 0xFF).toByte()),
    )

    fun encodeAck(sequence: Int, ackedSequence: Int): ProtocolFrame = ProtocolFrame(
        version = VERSION,
        sequence = sequence,
        command = CMD_ACK,
        payload = byteArrayOf(
            (ackedSequence and 0xFF).toByte(),
            ((ackedSequence ushr 8) and 0xFF).toByte(),
        ),
    )

    fun commandName(command: Int): String = when (command) {
        CMD_HEARTBEAT -> "Heartbeat"
        CMD_CONTROL_FRAME -> "ControlFrame"
        CMD_STOP -> "Stop"
        CMD_ACK -> "ACK"
        CMD_DEVICE_STATUS -> "DeviceStatus"
        CMD_ERROR_REPORT -> "ErrorReport"
        else -> "0x%02X".format(command)
    }

    private fun writeInt16(target: ByteArray, offset: Int, value: Int) {
        val v = value.coerceIn(ControlFrame.AXIS_MIN, ControlFrame.AXIS_MAX) and 0xFFFF
        target[offset] = (v and 0xFF).toByte()
        target[offset + 1] = ((v ushr 8) and 0xFF).toByte()
    }

    private fun readInt16(source: ByteArray, offset: Int): Int {
        val raw = (source[offset].toInt() and 0xFF) or ((source[offset + 1].toInt() and 0xFF) shl 8)
        return raw.toShort().toInt()
    }
}
