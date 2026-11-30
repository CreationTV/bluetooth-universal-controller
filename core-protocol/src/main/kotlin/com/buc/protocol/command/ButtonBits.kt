package com.buc.protocol.command

/** Bit layout used by the default protocol's button mask and direction pad. */
object ButtonBits {

    // Direction pad bits (own byte, see ControlFrame.dpad).
    const val DPAD_UP: Int = 1 shl 0
    const val DPAD_DOWN: Int = 1 shl 1
    const val DPAD_LEFT: Int = 1 shl 2
    const val DPAD_RIGHT: Int = 1 shl 3

    /** The default protocol reserves a uint16 for buttons: 16 independent buttons. */
    const val MAX_BUTTONS: Int = 16

    /** Bit for custom button [index] (0..15). */
    fun bit(index: Int): Int = 1 shl index.coerceIn(0, MAX_BUTTONS - 1)

    fun isSet(mask: Int, index: Int): Boolean = mask and bit(index) != 0

    fun set(mask: Int, index: Int, pressed: Boolean): Int =
        if (pressed) mask or bit(index) else mask and bit(index).inv()

    fun toggled(mask: Int, index: Int): Int = mask xor bit(index)

    fun pressedIndexes(mask: Int): List<Int> =
        (0 until MAX_BUTTONS).filter { isSet(mask, it) }
}
