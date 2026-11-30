package com.buc.app.data.repository

import com.buc.bluetooth.comm.LogEntry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Bounded in-memory history of communication log lines (spec §14).
 *
 * The transport emits a hot SharedFlow; the console and monitor screens need the recent
 * past, so this store keeps the newest [capacity] entries and drops the oldest. It is
 * intentionally not persisted: the log is a debugging aid, not app data.
 */
class LogStore(
    private val scope: CoroutineScope,
    private val capacity: Int = 400,
) {

    private val _entries = MutableStateFlow<List<LogEntry>>(emptyList())
    val entries: StateFlow<List<LogEntry>> = _entries.asStateFlow()

    fun record(entry: LogEntry) {
        val current = _entries.value
        val next = if (current.size >= capacity) {
            ArrayList<LogEntry>(capacity).apply {
                add(entry)
                addAll(current.subList(0, capacity - 1))
            }
        } else {
            ArrayList<LogEntry>(current.size + 1).apply {
                add(entry)
                addAll(current)
            }
        }
        _entries.value = next
    }

    fun clear() {
        _entries.value = emptyList()
    }

    /** Convenience for tests and view models that need only the newest lines. */
    fun recent(limit: Int): List<LogEntry> = _entries.value.take(limit)
}
