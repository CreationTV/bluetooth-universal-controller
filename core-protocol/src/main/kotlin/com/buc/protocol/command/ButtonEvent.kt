package com.buc.protocol.command

import kotlinx.serialization.Serializable

/**
 * User facing button event types (spec §9.3).
 *
 * The distinction that matters is *momentary* ([CLICK], [PRESS], [RELEASE], [LONG_PRESS])
 * vs *latching* ([TOGGLE]): a momentary button only holds the control bit while touched,
 * a toggle button flips and keeps it until the next tap, so the UI and the state model
 * both have to clear latched state on disconnect / page exit.
 */
@Serializable
enum class ButtonEventType(val label: String) {
    CLICK("点击"),
    PRESS("按下"),
    RELEASE("松开"),
    LONG_PRESS("长按"),
    TOGGLE("开关"),
}
