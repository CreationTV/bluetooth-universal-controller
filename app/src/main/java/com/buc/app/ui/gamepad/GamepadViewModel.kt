package com.buc.app.ui.gamepad

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.buc.app.di.AppContainer
import com.buc.bluetooth.comm.SendPriority
import com.buc.protocol.command.ButtonBits
import com.buc.protocol.control.ControlMode
import com.buc.protocol.control.ControlSnapshot
import com.buc.protocol.control.JoystickConfig
import com.buc.protocol.control.StickMath
import com.buc.protocol.layout.ControlElement
import com.buc.protocol.layout.ControlElementType
import com.buc.protocol.layout.GamepadLayout
import com.buc.protocol.model.ConnectionState
import com.buc.protocol.model.SendResult
import com.buc.protocol.protocol.FrameCodec
import com.buc.protocol.protocol.ProtocolEncoder
import com.buc.protocol.protocol.ProtocolFrame
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Virtual gamepad logic (spec §9 / §10): UI events become [ControlSnapshot] mutations,
 * the scheduler turns the snapshot into protocol frames.
 *
 * Screen coordinates are normalised -1..1 with **y pointing down** (Compose convention);
 * the protocol uses **y positive up**, so the vertical axis is negated here.
 */
class GamepadViewModel(private val container: AppContainer) : ViewModel() {

    private val controlState = container.controlState
    private val scheduler = container.scheduler
    private val manager = container.connectionManager

    val connectionState: StateFlow<ConnectionState> = manager.state
    val snapshot: StateFlow<ControlSnapshot> = controlState.snapshot
    val layout: StateFlow<GamepadLayout> = container.activeProfile
        .map { it.layout }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GamepadLayout.DEFAULT)
    val joystickConfig: StateFlow<JoystickConfig> = container.activeProfile
        .map { it.joystick }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), JoystickConfig.DEFAULT)
    val schedulerRunning: StateFlow<Boolean> = scheduler.running

    private val _toast = MutableStateFlow<String?>(null)
    val toast: StateFlow<String?> = _toast.asStateFlow()

    private var dpadMask = 0

    /** Latched toggle buttons (spec §9.3 Toggle); cleared on exit / disconnect. */
    private val _toggleButtons = MutableStateFlow<Set<Int>>(emptySet())
    val toggleButtons: StateFlow<Set<Int>> = _toggleButtons.asStateFlow()

    init {
        // Spec §15: no key may stay pressed when the link drops.
        viewModelScope.launch {
            connectionState.collect { state ->
                if (state != ConnectionState.CONNECTED) releaseAllButtons()
            }
        }
    }

    /** Called when the screen becomes visible. */
    fun onEnter() {
        controlState.setMode(ControlMode.GAMEPAD)
        scheduler.start()
    }

    /** Called when leaving the screen: stop sending and return to neutral. */
    fun onExit() {
        scheduler.stop()
        controlState.setMode(ControlMode.IDLE)
        releaseAllButtons()
        controlState.resetToNeutral()
        if (manager.state.value == ConnectionState.CONNECTED) {
            viewModelScope.launch { scheduler.sendStop() }
        }
    }

    // --- element-level input (spec §9.3 / §12 custom controls) -------------------

    /** Press on a gamepad element; [element] carries its own event semantics. */
    fun onElementDown(element: ControlElement) {
        when (element.type) {
            ControlElementType.EMERGENCY_STOP -> {
                emergencyStop()
                return
            }

            ControlElementType.STATUS -> return
            else -> Unit
        }
        when (element.event) {
            com.buc.protocol.command.ButtonEventType.TOGGLE -> {
                val latched = _toggleButtons.value.toMutableSet()
                if (!latched.add(element.buttonIndex)) latched.remove(element.buttonIndex)
                _toggleButtons.value = latched
                controlState.setButton(element.buttonIndex, element.buttonIndex in latched)
            }

            else -> controlState.setButton(element.buttonIndex, true)
        }
        sendBoundCommand(element.command)
    }

    /** Release of a gamepad element. Toggle buttons keep their latched state. */
    fun onElementUp(element: ControlElement) {
        if (element.type == ControlElementType.EMERGENCY_STOP || element.type == ControlElementType.STATUS) return
        if (element.event == com.buc.protocol.command.ButtonEventType.TOGGLE) return
        controlState.setButton(element.buttonIndex, false)
        if (element.event == com.buc.protocol.command.ButtonEventType.RELEASE) {
            sendBoundCommand(element.command)
        }
    }

    /** Sends the discrete command bound to a custom button (spec §9.3 指令绑定). */
    private var boundSequence = 0
    private fun sendBoundCommand(command: Int?) {
        val cmd = command ?: return
        if (manager.state.value != ConnectionState.CONNECTED) return
        boundSequence = (boundSequence + 1) and 0xFFFF
        val frame = ProtocolFrame(
            version = FrameCodec.PROTOCOL_VERSION,
            sequence = boundSequence,
            command = cmd,
            payload = ByteArray(0),
        )
        val bytes = ProtocolEncoder.encodeFrame(frame, container.activeProfile.value.protocol)
        viewModelScope.launch { manager.send(bytes, SendPriority.NORMAL) }
    }

    /** Clears every latched / pressed button (spec §15 退出清理). */
    fun releaseAllButtons() {
        _toggleButtons.value = emptySet()
        controlState.setButtons(0)
        dpadMask = 0
        controlState.setDpad(0)
    }

    fun onLeftStick(xScreen: Float, yScreen: Float) {
        val config = joystickConfig.value
        val axisX = StickMath.computeAxis(
            StickMath.normalizeWithOffset(xScreen, config.centerOffsetX),
            config.invertX,
            config,
        )
        val axisY = StickMath.computeAxis(
            StickMath.normalizeWithOffset(-yScreen, config.centerOffsetY),
            config.invertY,
            config,
        )
        controlState.setLeftStick(axisX, axisY)
    }

    fun onRightStick(xScreen: Float, yScreen: Float) {
        val config = joystickConfig.value
        val axisX = StickMath.computeAxis(
            StickMath.normalizeWithOffset(xScreen, config.centerOffsetX),
            config.invertX,
            config,
        )
        val axisY = StickMath.computeAxis(
            StickMath.normalizeWithOffset(-yScreen, config.centerOffsetY),
            config.invertY,
            config,
        )
        controlState.setRightStick(axisX, axisY)
    }

    fun onButton(index: Int, pressed: Boolean) {
        controlState.setButton(index, pressed)
    }

    fun onDpad(bit: Int, pressed: Boolean) {
        dpadMask = if (pressed) dpadMask or bit else dpadMask and bit.inv()
        controlState.setDpad(dpadMask)
    }

    fun emergencyStop() {
        controlState.setEmergencyStop(true)
        viewModelScope.launch {
            val result = scheduler.sendStop(reason = 1)
            if (result is SendResult.Failure) _toast.value = "急停发送失败：${result.reason}"
        }
    }

    fun releaseEmergencyStop() {
        controlState.setEmergencyStop(false)
        dpadMask = 0
    }

    fun consumeToast() {
        _toast.value = null
    }

    /** Convenience for the UI: dpad bit value of one direction. */
    fun dpadBit(direction: String): Int = when (direction) {
        "up" -> ButtonBits.DPAD_UP
        "down" -> ButtonBits.DPAD_DOWN
        "left" -> ButtonBits.DPAD_LEFT
        "right" -> ButtonBits.DPAD_RIGHT
        else -> 0
    }
}
