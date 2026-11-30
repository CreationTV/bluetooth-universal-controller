package com.buc.bluetooth.comm

/**
 * Sliding window used to derive send / receive rates for the monitor (spec §14).
 *
 * Only a bounded number of events is retained, so a slow consumer cannot grow memory:
 * the window prunes by timestamp first and by count second.
 */
internal class RateWindow(
    private val windowMs: Long = 1_000L,
    private val maxEvents: Int = 512,
) {
    private val timestamps = ArrayDeque<Long>()
    private val sizes = ArrayDeque<Int>()
    private var bytes = 0L

    data class Rate(val eventsPerSecond: Double, val bytesPerSecond: Double)

    fun record(nowMs: Long, bytes: Int): Rate {
        timestamps.addLast(nowMs)
        sizes.addLast(bytes)
        this.bytes += bytes
        prune(nowMs)
        val window = windowMs.coerceAtLeast(1L)
        return Rate(
            eventsPerSecond = timestamps.size * 1_000.0 / window,
            bytesPerSecond = this.bytes * 1_000.0 / window,
        )
    }

    fun clear() {
        timestamps.clear()
        sizes.clear()
        bytes = 0L
    }

    private fun prune(nowMs: Long) {
        while (timestamps.isNotEmpty() && nowMs - timestamps.first() > windowMs) {
            timestamps.removeFirst()
            bytes -= sizes.removeFirst()
        }
        while (timestamps.size > maxEvents) {
            timestamps.removeFirst()
            bytes -= sizes.removeFirst()
        }
    }
}
