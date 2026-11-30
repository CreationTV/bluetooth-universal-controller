package com.buc.protocol.protocol

/**
 * Streaming frame assembler for the protocol layer (spec §6.4).
 *
 * The transport layer only hands over raw byte chunks; this class owns buffering,
 * resynchronisation, length validation and CRC validation. It never assumes that one
 * read equals one frame.
 *
 * Error handling:
 * - bytes before the first header are counted as [droppedBytes] and discarded;
 * - a header whose declared length exceeds [maxPayloadSize] is treated as a false
 *   header: one byte is skipped and the search continues;
 * - a bad CRC counts as [crcErrors], one byte is skipped and parsing resynchronises,
 *   so a corrupted frame cannot swallow the next valid one.
 */
class PacketAssembler(
    private val maxPayloadSize: Int = FrameCodec.MAX_PAYLOAD_SIZE,
) {

    private var buffer = ByteArray(INITIAL_CAPACITY)
    private var size = 0

    var droppedBytes: Int = 0
        private set

    var crcErrors: Int = 0
        private set

    var lengthErrors: Int = 0
        private set

    var framesDecoded: Int = 0
        private set

    val pendingSize: Int get() = size

    fun reset() {
        size = 0
    }

    fun resetStatistics() {
        droppedBytes = 0
        crcErrors = 0
        lengthErrors = 0
        framesDecoded = 0
    }

    fun feed(data: ByteArray): List<ProtocolFrame> {
        if (data.isEmpty()) return emptyList()
        append(data)
        val frames = ArrayList<ProtocolFrame>(2)
        var guard = 0
        while (size >= FrameCodec.OVERHEAD && guard < MAX_FRAMES_PER_FEED) {
            guard++
            val headerIndex = findHeader()
            if (headerIndex < 0) {
                // Keep the last byte: it may be a 0xAA whose 0x55 has not arrived yet.
                val keep = if (size > 0 && (buffer[size - 1].toInt() and 0xFF) == FrameCodec.HEADER_0) 1 else 0
                droppedBytes += size - keep
                shiftLeft(size - keep)
                break
            }
            if (headerIndex > 0) {
                droppedBytes += headerIndex
                shiftLeft(headerIndex)
            }
            if (size < FrameCodec.OVERHEAD) break

            val payloadLength = (buffer[6].toInt() and 0xFF) or ((buffer[7].toInt() and 0xFF) shl 8)
            if (payloadLength > maxPayloadSize) {
                lengthErrors++
                droppedBytes++
                shiftLeft(1)
                continue
            }
            val frameLength = FrameCodec.OVERHEAD + payloadLength
            if (size < frameLength) break

            val candidate = buffer.copyOfRange(0, frameLength)
            when (val decoded = FrameCodec.decode(candidate)) {
                is FrameDecodeResult.Success -> {
                    frames.add(decoded.frame)
                    framesDecoded++
                    shiftLeft(frameLength)
                }

                is FrameDecodeResult.Failure -> {
                    crcErrors++
                    droppedBytes++
                    shiftLeft(1)
                }
            }
        }
        return frames
    }

    /** Copy of the not yet parsed bytes; useful for debugging a stuck stream. */
    fun pendingBytes(): ByteArray = buffer.copyOfRange(0, size)

    private fun findHeader(): Int {
        var i = 0
        while (i + 1 < size) {
            if ((buffer[i].toInt() and 0xFF) == FrameCodec.HEADER_0 &&
                (buffer[i + 1].toInt() and 0xFF) == FrameCodec.HEADER_1
            ) {
                return i
            }
            i++
        }
        return -1
    }

    private fun append(data: ByteArray) {
        ensureCapacity(size + data.size)
        data.copyInto(buffer, destinationOffset = size)
        size += data.size
    }

    private fun ensureCapacity(required: Int) {
        if (buffer.size >= required) return
        var newSize = buffer.size
        while (newSize < required) newSize *= 2
        buffer = buffer.copyOf(newSize)
    }

    private fun shiftLeft(count: Int) {
        if (count <= 0) return
        if (count >= size) {
            size = 0
            return
        }
        buffer.copyInto(buffer, destinationOffset = 0, startIndex = count, endIndex = size)
        size -= count
    }

    private companion object {
        const val INITIAL_CAPACITY = 1024
        const val MAX_FRAMES_PER_FEED = 512
    }
}
