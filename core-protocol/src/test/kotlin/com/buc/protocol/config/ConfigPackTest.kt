package com.buc.protocol.config

import com.buc.protocol.console.ConsoleCommand
import com.buc.protocol.layout.GamepadLayout
import com.buc.protocol.profile.DeviceProfile
import com.buc.protocol.profile.ProtocolConfig
import com.buc.protocol.profile.ProtocolMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfigPackTest {

    private fun samplePack(): ConfigPack = ConfigPack(
        exportedAtMs = 1_700_000_000_000L,
        profiles = listOf(
            DeviceProfile.DEFAULT,
            DeviceProfile.BLE_NUS.copy(
                id = "nus-robot",
                name = "机器人底盘",
                protocol = ProtocolConfig(mode = ProtocolMode.ASCII, safetyTimeoutMs = 350),
            ),
        ),
        layouts = listOf(GamepadLayout.DEFAULT, GamepadLayout.MINIMAL.copy(id = "layout-big")),
        commands = ConsoleCommand.defaults(),
    )

    @Test
    fun round_trip_preserves_profiles_layouts_and_commands() {
        val pack = samplePack()
        val json = ConfigPackCodec.encode(pack)
        val decoded = ConfigPackCodec.decode(json)
        assertTrue(decoded is ConfigDecodeResult.Success)
        val restored = (decoded as ConfigDecodeResult.Success).pack
        assertEquals(pack.profiles.size, restored.profiles.size)
        assertEquals("机器人底盘", restored.profiles[1].name)
        assertEquals(350, restored.profiles[1].protocol.safetyTimeoutMs)
        assertEquals(pack.layouts.size, restored.layouts.size)
        assertEquals(pack.commands.size, restored.commands.size)
        assertEquals("cmd-ping", restored.commands.first().id)
    }

    @Test
    fun blank_and_broken_json_are_rejected_with_message() {
        assertTrue(ConfigPackCodec.decode("") is ConfigDecodeResult.Failure)
        val broken = ConfigPackCodec.decode("{ not json }")
        assertTrue(broken is ConfigDecodeResult.Failure)
        assertTrue((broken as ConfigDecodeResult.Failure).message.contains("JSON"))
    }

    @Test
    fun newer_version_is_rejected() {
        val json = ConfigPackCodec.encode(samplePack())
            .replace("\"version\": ${ConfigPack.CURRENT_VERSION}", "\"version\": 99")
        val result = ConfigPackCodec.decode(json)
        assertTrue(result is ConfigDecodeResult.Failure)
        assertTrue((result as ConfigDecodeResult.Failure).message.contains("99"))
    }

    @Test
    fun empty_pack_is_rejected() {
        val json = ConfigPackCodec.encode(ConfigPack())
        val result = ConfigPackCodec.decode(json)
        assertTrue(result is ConfigDecodeResult.Failure)
        assertTrue((result as ConfigDecodeResult.Failure).message.contains("没有任何"))
    }

    @Test
    fun duplicate_profile_ids_are_rejected() {
        val pack = samplePack().copy(profiles = listOf(DeviceProfile.DEFAULT, DeviceProfile.DEFAULT))
        val result = ConfigPackCodec.decode(ConfigPackCodec.encode(pack))
        assertTrue(result is ConfigDecodeResult.Failure)
        assertTrue((result as ConfigDecodeResult.Failure).message.contains("重复"))
    }

    @Test
    fun sanitizes_imported_values() {
        val pack = ConfigPack(
            profiles = listOf(
                DeviceProfile.DEFAULT.copy(
                    id = "x",
                    name = "  ",
                    protocol = ProtocolConfig(periodicIntervalMs = 5, safetyTimeoutMs = 9_000),
                ),
            ),
        )
        val decoded = ConfigPackCodec.decode(ConfigPackCodec.encode(pack))
        val restored = (decoded as ConfigDecodeResult.Success).pack.profiles.single()
        assertEquals("未命名设备", restored.name)
        assertEquals(20, restored.protocol.periodicIntervalMs)
        assertEquals(5_000, restored.protocol.safetyTimeoutMs)
    }
}
