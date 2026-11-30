package com.buc.protocol.protocol

/**
 * Little-endian numeric readers over a raw payload (M3 advanced protocol editor).
 *
 * Every accessor returns `null` when the requested range is outside [data]; callers use
 * that to skip fields of a frame that is shorter than the configured layout.
 */
object PayloadNumbers {

    fun int8(data: ByteArray, offset: Int): Int? {
        if (offset < 0 || offset >= data.size) return null
        return data[offset].toInt()
    }

    fun uint8(data: ByteArray, offset: Int): Int? = int8(data, offset)?.and(0xFF)

    fun int16Le(data: ByteArray, offset: Int): Int? {
        val raw = uint16Le(data, offset) ?: return null
        return if (raw >= 0x8000) raw - 0x10000 else raw
    }

    fun uint16Le(data: ByteArray, offset: Int): Int? {
        if (offset < 0 || offset + 2 > data.size) return null
        return (data[offset].toInt() and 0xFF) or ((data[offset + 1].toInt() and 0xFF) shl 8)
    }

    fun int32Le(data: ByteArray, offset: Int): Long? {
        val raw = uint32Le(data, offset) ?: return null
        return if (raw >= 0x8000_0000L) raw - 0x1_0000_0000L else raw
    }

    fun uint32Le(data: ByteArray, offset: Int): Long? {
        if (offset < 0 || offset + 4 > data.size) return null
        var value = 0L
        for (i in 3 downTo 0) {
            value = (value shl 8) or (data[offset + i].toLong() and 0xFF)
        }
        return value
    }

    fun float32Le(data: ByteArray, offset: Int): Float? {
        val bits = uint32Le(data, offset) ?: return null
        return Float.fromBits(bits.toInt())
    }
}
