package com.buc.protocol.control

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Who currently owns the outgoing control channel (spec §15.1). */
enum class ControlMode {
    /** No control session; the app does not send periodic frames. */
    IDLE,

    /** Console owns the link; control frames are suppressed. */
    CONSOLE,

    /** Virtual gamepad owns the link. */
    GAMEPAD,

    /** Emergency stop latched; only stop/heartbeat frames are allowed. */
    ESTOP,
}

/** Immutable view of the controller state plus bookkeeping for change detection. */
data class ControlSnapshot(
    val frame: ControlFrame = ControlFrame.NEUTRAL,
    val mode: ControlMode = ControlMode.IDLE,
    /** Increments on every user-visible change; the scheduler compares it. */
    val revision: Long = 0L,
    val updatedAtMs: Long = 0L,
) {
    val isNeutral: Boolean get() = frame.isNeutral()
}

/**
 * Single source of truth for every control input (spec §10.1).
 *
 * All UI input paths (left stick, right stick, buttons, dpad, emergency stop) mutate this
 * object, which merges them into one [ControlFrame] so simultaneous inputs never clobber
 * each other. It is not thread safe by design: it is driven from the main thread, and the
 * resulting StateFlow is read from the sender coroutine.
 */
class ControlState(
    private val clock: () -> Long = System::currentTimeMillis,
) {

    private val _snapshot = MutableStateFlow(ControlSnapshot())
    val snapshot: StateFlow<ControlSnapshot> = _snapshot.asStateFlow()

    fun current(): ControlSnapshot = _snapshot.value

    fun setLeftStick(x: Int, y: Int) = mutate { it.copy(leftX = x, leftY = y) }

    fun setRightStick(x: Int, y: Int) = mutate { it.copy(rightX = x, rightY = y) }

    fun setButtons(mask: Int) = mutate { it.copy(buttons = mask and 0xFFFF) }

    fun setButton(index: Int, pressed: Boolean) = mutate {
        val bit = 1 shl index.coerceIn(0, 15)
        it.copy(buttons = if (pressed) it.buttons or bit else it.buttons and bit.inv())
    }

    fun setDpad(bitMask: Int) = mutate { it.copy(dpad = bitMask and 0xFF) }

    /**
     * Latches or releases the emergency stop (spec §15.3). This bypasses the ESTOP
     * write lock in [mutate] so the release action itself is never blocked; sticks and
     * buttons are cleared and the mode follows the latch.
     */
    fun setEmergencyStop(latched: Boolean) {
        val current = _snapshot.value
        if (current.frame.emergencyStop == latched && (current.mode == ControlMode.ESTOP) == latched) {
            return
        }
        _snapshot.value = current.copy(
            frame = current.frame.copy(
                emergencyStop = latched,
                buttons = 0,
                dpad = 0,
                leftX = 0,
                leftY = 0,
                rightX = 0,
                rightY = 0,
            ),
            mode = if (latched) ControlMode.ESTOP else ControlMode.IDLE,
            revision = current.revision + 1,
            updatedAtMs = clock(),
        )
    }

    fun setMode(mode: ControlMode) {
        val current = _snapshot.value
        if (current.mode == mode) return
        _snapshot.value = current.copy(mode = mode, revision = current.revision + 1, updatedAtMs = clock())
    }

    /** Returns every control to neutral, e.g. when leaving the gamepad screen. */
    fun resetToNeutral() {
        val current = _snapshot.value
        val cleared = current.copy(
            frame = ControlFrame.NEUTRAL,
            mode = if (current.mode == ControlMode.ESTOP) ControlMode.ESTOP else ControlMode.IDLE,
            revision = current.revision + 1,
            updatedAtMs = clock(),
        )
        _snapshot.value = cleared
    }

    private inline fun mutate(block: (ControlFrame) -> ControlFrame) {
        val current = _snapshot.value
        if (current.mode == ControlMode.ESTOP) return // latched: only release clears it
        val next = block(current.frame).clamped()
        if (next == current.frame) return
        _snapshot.value = current.copy(
            frame = next,
            revision = current.revision + 1,
            updatedAtMs = clock(),
        )
    }
}
