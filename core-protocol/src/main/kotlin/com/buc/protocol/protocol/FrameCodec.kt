package com.buc.protocol.protocol

/**
 * Encoder/decoder for the default binary protocol frame (spec §6.5):
 *
 * ```
 * AA 55 | Version(1) | Sequence(2, LE) | Command(1) | Length(2, LE) | Payload(N) | CRC16(2, LE)
 * ```
 *
 * CRC-16/MODBUS covers Version..Payload (offset 2, length 6 + N) and is transmitted low
 * byte first. There is no frame trailer: boundaries come from the header and the
 * length field, which are then protected by the CRC.
 */
object FrameCodec {

    const val HEADER_0: Int = 0xAA
    const val HEADER_1: Int = 0x55

    /** bytes 0..7 before payload plus 2 CRC bytes */
    const val OVERHEAD: Int = 10

    /** Hard upper bound so a corrupted length field cannot allocate unbounded memory. */
    const val MAX_PAYLOAD_SIZE: Int = 4096

    const val PROTOCOL_VERSION: Int = 1

    fun encode(frame: ProtocolFrame): ByteArray {
        require(frame.payload.size <= MAX_PAYLOAD_SIZE) {
            "payload too large: ${frame.payload.size} > $MAX_PAYLOAD_SIZE"
        }
        require(frame.version in 0..0xFF) { "version out of range: ${frame.version}" }
        require(frame.sequence in 0..0xFFFF) { "sequence out of range: ${frame.sequence}" }
        require(frame.command in 0..0xFF) { "command out of range: ${frame.command}" }

        val payloadSize = frame.payload.size
        val total = OVERHEAD + payloadSize
        val out = ByteArray(total)

        out[0] = HEADER_0.toByte()
        out[1] = HEADER_1.toByte()
        out[2] = frame.version.toByte()
        out[3] = (frame.sequence and 0xFF).toByte()
        out[4] = ((frame.sequence ushr 8) and 0xFF).toByte()
        out[5] = frame.command.toByte()
        out[6] = (payloadSize and 0xFF).toByte()
        out[7] = ((payloadSize ushr 8) and 0xFF).toByte()
        frame.payload.copyInto(out, destinationOffset = 8)

        val crc = Crc16.modbus(out, offset = 2, length = 6 + payloadSize)
        out[total - 2] = (crc and 0xFF).toByte()
        out[total - 1] = ((crc ushr 8) and 0xFF).toByte()
        return out
    }

    /** Decodes exactly one frame of [bytes]; extra or missing bytes are an error. */
    fun decode(bytes: ByteArray): FrameDecodeResult {
        if (bytes.size < OVERHEAD) {
            return FrameDecodeResult.Failure("数据长度 ${bytes.size} 小于最小帧长 $OVERHEAD")
        }
        if ((bytes[0].toInt() and 0xFF) != HEADER_0 || (bytes[1].toInt() and 0xFF) != HEADER_1) {
            return FrameDecodeResult.Failure("帧头不是 AA 55")
        }
        val length = (bytes[6].toInt() and 0xFF) or ((bytes[7].toInt() and 0xFF) shl 8)
        if (length > MAX_PAYLOAD_SIZE) {
            return FrameDecodeResult.Failure("Payload 长度 $length 超过上限 $MAX_PAYLOAD_SIZE")
        }
        val expected = OVERHEAD + length
        if (bytes.size != expected) {
            return FrameDecodeResult.Failure("帧长度不符：声明 ${expected}，实际 ${bytes.size}")
        }
        val expectedCrc = (bytes[expected - 2].toInt() and 0xFF) or
            ((bytes[expected - 1].toInt() and 0xFF) shl 8)
        val actualCrc = Crc16.modbus(bytes, offset = 2, length = 6 + length)
        if (expectedCrc != actualCrc) {
            return FrameDecodeResult.Failure(
                "CRC 校验失败：帧内 0x%04X，计算 0x%04X".format(expectedCrc, actualCrc),
            )
        }
        val version = bytes[2].toInt() and 0xFF
        val sequence = (bytes[3].toInt() and 0xFF) or ((bytes[4].toInt() and 0xFF) shl 8)
        val command = bytes[5].toInt() and 0xFF
        val payload = bytes.copyOfRange(8, 8 + length)
        return FrameDecodeResult.Success(
            ProtocolFrame(
                version = version,
                sequence = sequence,
                command = command,
                payload = payload,
            ),
        )
    }
}
