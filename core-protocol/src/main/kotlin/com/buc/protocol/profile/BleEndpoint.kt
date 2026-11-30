package com.buc.protocol.profile

import com.buc.protocol.model.BleWriteType

/**
 * One concrete set of GATT identifiers used to open a BLE link.
 *
 * [preset] 非 null 表示这套值来自内置 Profile（NUS / HM-10），而不是用户自己的配置；
 * 连接成功后会把它写回日志，方便用户知道实际用的是哪套特征值。
 */
data class BleEndpoint(
    val serviceUuid: String,
    val writeCharacteristicUuid: String,
    val notifyCharacteristicUuid: String,
    val writeType: BleWriteType,
    val preset: DeviceProfile? = null,
) {
    val label: String?
        get() = preset?.name
}

/**
 * 决定 BLE 连接用哪套特征值（spec §4.2 / §13）。
 *
 * 行为：
 * 1. 先用 Profile 自己的三个 UUID；三者留空时按内置 NUS 补齐 —— 这样默认 Profile 也能
 *    直接连 ESP32 / Nordic 串口模块；
 * 2. 如果 Profile 自己填了 UUID 但设备上找不到对应的 Service/特征值，再依次尝试内置的
 *    HM-10(FFE0) 与 NUS，避免用户被一串 "未找到 Service" 卡死。
 */
object BleEndpointResolver {

    /** 用 [profile] 的三个 UUID，留空处回退到 NUS。 */
    fun resolve(profile: DeviceProfile): BleEndpoint = BleEndpoint(
        serviceUuid = profile.serviceUuid.ifBlank { DeviceProfile.BLE_NUS.serviceUuid },
        writeCharacteristicUuid = profile.writeCharacteristicUuid
            .ifBlank { DeviceProfile.BLE_NUS.writeCharacteristicUuid },
        notifyCharacteristicUuid = profile.notifyCharacteristicUuid
            .ifBlank { DeviceProfile.BLE_NUS.notifyCharacteristicUuid },
        writeType = profile.writeType,
    )

    private fun fromPreset(preset: DeviceProfile): BleEndpoint = BleEndpoint(
        serviceUuid = preset.serviceUuid,
        writeCharacteristicUuid = preset.writeCharacteristicUuid,
        notifyCharacteristicUuid = preset.notifyCharacteristicUuid,
        writeType = preset.writeType,
        preset = preset,
    )

    /**
     * 按优先级返回要尝试的端点列表，第一项总是 Profile 本身的配置。
     * Profile 未填 UUID 时只需再试 HM-10；填了自定义 UUID 时两套内置值都作为兜底。
     */
    fun attemptOrder(profile: DeviceProfile): List<BleEndpoint> {
        val primary = resolve(profile)
        val presets = if (profile.serviceUuid.isBlank()) {
            listOf(DeviceProfile.BLE_HM10)
        } else {
            listOf(DeviceProfile.BLE_HM10, DeviceProfile.BLE_NUS)
                .filter { it.serviceUuid != profile.serviceUuid }
        }
        return listOf(primary) + presets.map { fromPreset(it) }
    }
}
