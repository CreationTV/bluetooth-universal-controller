package com.buc.protocol.profile

import com.buc.protocol.model.BleWriteType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * BLE 特征值解析：默认 Profile 没有 UUID 时也要能直接连上 NUS 模块，
 * 自定义 UUID 连不上时再回退到内置的两套特征值。
 */
class BleEndpointResolverTest {

    @Test
    fun blank_profile_falls_back_to_nus() {
        val endpoint = BleEndpointResolver.resolve(DeviceProfile.DEFAULT)

        assertEquals(DeviceProfile.BLE_NUS.serviceUuid, endpoint.serviceUuid)
        assertEquals(DeviceProfile.BLE_NUS.writeCharacteristicUuid, endpoint.writeCharacteristicUuid)
        assertEquals(DeviceProfile.BLE_NUS.notifyCharacteristicUuid, endpoint.notifyCharacteristicUuid)
        assertNull(endpoint.preset)
    }

    @Test
    fun blank_profile_tries_nus_then_hm10() {
        val order = BleEndpointResolver.attemptOrder(DeviceProfile.DEFAULT)

        assertEquals(2, order.size)
        assertEquals(DeviceProfile.BLE_NUS.serviceUuid, order[0].serviceUuid)
        assertEquals(DeviceProfile.BLE_HM10.serviceUuid, order[1].serviceUuid)
        assertEquals("HM-10 / FFE0", order[1].label)
    }

    @Test
    fun custom_profile_keeps_its_own_uuids_first() {
        val custom = DeviceProfile.DEFAULT.copy(
            serviceUuid = "12345678-1234-1234-1234-1234567890AB",
            writeCharacteristicUuid = "12345678-1234-1234-1234-1234567890AC",
            notifyCharacteristicUuid = "12345678-1234-1234-1234-1234567890AD",
            writeType = BleWriteType.WITH_RESPONSE,
        )

        val order = BleEndpointResolver.attemptOrder(custom)

        assertEquals(3, order.size)
        assertEquals(custom.serviceUuid, order[0].serviceUuid)
        assertEquals(custom.writeCharacteristicUuid, order[0].writeCharacteristicUuid)
        assertEquals(BleWriteType.WITH_RESPONSE, order[0].writeType)
        assertNull(order[0].preset)
        assertEquals(DeviceProfile.BLE_HM10.serviceUuid, order[1].serviceUuid)
        assertEquals(DeviceProfile.BLE_NUS.serviceUuid, order[2].serviceUuid)
    }

    @Test
    fun nus_profile_does_not_repeat_itself() {
        val order = BleEndpointResolver.attemptOrder(DeviceProfile.BLE_NUS)

        assertEquals(2, order.size)
        assertEquals(DeviceProfile.BLE_NUS.serviceUuid, order[0].serviceUuid)
        assertEquals(DeviceProfile.BLE_HM10.serviceUuid, order[1].serviceUuid)
        assertTrue(order.drop(1).all { it.serviceUuid != DeviceProfile.BLE_NUS.serviceUuid })
    }

    @Test
    fun preset_endpoints_report_their_label() {
        val hm10 = BleEndpointResolver.attemptOrder(DeviceProfile.DEFAULT)[1]

        assertEquals(DeviceProfile.BLE_HM10, hm10.preset)
        assertEquals("HM-10 / FFE0", hm10.label)
    }
}
