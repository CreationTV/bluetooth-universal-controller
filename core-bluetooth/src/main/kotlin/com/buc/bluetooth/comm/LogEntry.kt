package com.buc.bluetooth.comm

/** Direction and kind of a communication log line (spec §14). */
enum class LogDirection { TX, RX, INFO, ERROR }

data class LogEntry(
    val timestampMs: Long,
    val direction: LogDirection,
    /** Raw bytes when applicable, empty for INFO/ERROR lines. */
    val bytes: ByteArray = ByteArray(0),
    val message: String = "",
    val transportLabel: String = "",
) {
    val byteCount: Int get() = bytes.size

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is LogEntry) return false
        return timestampMs == other.timestampMs &&
            direction == other.direction &&
            message == other.message &&
            transportLabel == other.transportLabel &&
            bytes.contentEquals(other.bytes)
    }

    override fun hashCode(): Int {
        var result = timestampMs.hashCode()
        result = 31 * result + direction.hashCode()
        result = 31 * result + bytes.contentHashCode()
        result = 31 * result + message.hashCode()
        result = 31 * result + transportLabel.hashCode()
        return result
    }
}

/** Counters shown on the communication monitor (spec §14). */
data class CommunicationStats(
    val packetsSent: Long = 0,
    val packetsReceived: Long = 0,
    val bytesSent: Long = 0,
    val bytesReceived: Long = 0,
    val framesDecoded: Long = 0,
    val crcErrors: Long = 0,
    val sendFailures: Long = 0,
    val lastError: String? = null,
    val lastSendAtMs: Long = 0L,
    val lastReceiveAtMs: Long = 0L,
    val txRatePerSec: Double = 0.0,
    val rxRatePerSec: Double = 0.0,
    val connectedSinceMs: Long? = null,
) {
    val packetCount: Long get() = packetsSent + packetsReceived
}
