package com.buc.bluetooth.control

import com.buc.bluetooth.comm.DataSender
import com.buc.bluetooth.comm.SendPriority
import com.buc.protocol.command.CommandMapper
import com.buc.protocol.command.CommandMapping
import com.buc.protocol.control.ControlMode
import com.buc.protocol.control.ControlState
import com.buc.protocol.profile.ProtocolConfig
import com.buc.protocol.protocol.DefaultProtocol
import com.buc.protocol.protocol.ProtocolEncoder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Drives periodic control frames (spec §10.3).
 *
 * Two independent timers run on one loop:
 * - the **control tick** (default 33 ms / ~30 Hz): in change-only mode it only sends when
 *   the snapshot revision moved; otherwise it sends every tick as a keep-alive;
 * - the **heartbeat** (default 5 s): proves the link is alive even while the user is idle.
 *
 * The scheduler never touches the transport directly; every frame goes through
 * [DataSender] at CONTROL priority so console traffic cannot delay it.
 */
class ControlScheduler(
    private val scope: CoroutineScope,
    private val state: ControlState,
    private val sender: DataSender,
    private val configProvider: () -> ProtocolConfig,
    initialMapping: CommandMapping = CommandMapping.DEFAULT,
) {

    @Volatile
    private var mapper = CommandMapper(initialMapping)

    private val _running = MutableStateFlow(false)
    val running: StateFlow<Boolean> = _running.asStateFlow()

    private val _framesSent = MutableStateFlow(0L)
    val framesSent: StateFlow<Long> = _framesSent.asStateFlow()

    private var job: Job? = null
    private var lastSentRevision = -1L
    private var sequence = 0
    private var lastHeartbeatAtMs = 0L
    private var lastTickAtMs = 0L

    fun updateMapping(mapping: CommandMapping) {
        mapper = CommandMapper(mapping)
    }

    fun start() {
        if (job?.isActive == true) return
        lastSentRevision = -1L
        lastHeartbeatAtMs = System.currentTimeMillis()
        lastTickAtMs = 0L
        _running.value = true
        job = scope.launch { loop() }
    }

    fun stop() {
        job?.cancel()
        job = null
        _running.value = false
    }

    /** Sends the protocol stop command immediately (screen exit, emergency stop). */
    suspend fun sendStop(reason: Int = 0): com.buc.protocol.model.SendResult {
        val config = configProvider().sanitized()
        return sender.send(ProtocolEncoder.encodeStop(nextSequence(), reason, config), SendPriority.CONTROL)
    }

    private suspend fun loop() {
        while (scope.isActive) {
            val config = configProvider().sanitized()
            val now = System.currentTimeMillis()
            val snapshot = state.current()

            if (snapshot.mode == ControlMode.GAMEPAD) {
                val changed = snapshot.revision != lastSentRevision
                val sendTick = !config.changeOnlySending || changed
                if (sendTick) {
                    lastSentRevision = snapshot.revision
                    lastTickAtMs = now
                    for (frame in mapper.frames(snapshot, nextSequence())) {
                        sender.send(ProtocolEncoder.encodeFrame(frame, config), SendPriority.CONTROL)
                        _framesSent.value += 1
                    }
                }
            }

            if (config.heartbeatIntervalMs > 0 && now - lastHeartbeatAtMs >= config.heartbeatIntervalMs) {
                lastHeartbeatAtMs = now
                val heartbeat = DefaultProtocol.encodeHeartbeat(nextSequence())
                sender.send(ProtocolEncoder.encodeFrame(heartbeat, config), SendPriority.CONTROL)
                _framesSent.value += 1
            }

            delay(config.periodicIntervalMs.toLong())
        }
    }

    private fun nextSequence(): Int {
        sequence = (sequence + 1) and 0xFFFF
        return sequence
    }
}
