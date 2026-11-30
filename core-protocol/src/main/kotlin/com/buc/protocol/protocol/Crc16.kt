package com.buc.protocol.protocol

/**
 * CRC-16/MODBUS as required by the default protocol (spec §6.5):
 * polynomial 0x8005 reflected (0xA001), initial value 0xFFFF, refin/refout true,
 * xorout 0x0000.
 */
object Crc16 {

    fun modbus(data: ByteArray, offset: Int = 0, length: Int = data.size - offset): Int {
        require(offset >= 0 && length >= 0 && offset + length <= data.size) {
            "invalid CRC range: offset=$offset length=$length size=${data.size}"
        }
        var crc = 0xFFFF
        for (i in offset until offset + length) {
            crc = crc xor (data[i].toInt() and 0xFF)
            repeat(8) {
                crc = if (crc and 0x0001 != 0) {
                    (crc ushr 1) xor 0xA001
                } else {
                    crc ushr 1
                }
            }
        }
        return crc and 0xFFFF
    }

    /** CRC bytes are transmitted low byte first (spec §6.5). */
    fun toBytes(crc: Int): ByteArray = byteArrayOf(
        (crc and 0xFF).toByte(),
        ((crc ushr 8) and 0xFF).toByte(),
    )
}
