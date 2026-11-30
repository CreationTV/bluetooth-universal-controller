"""BLE 端到端自检：扫描 BUC-ESP32 → 连 NUS → 写心跳帧 → 期待 DeviceStatus 通知。"""

import asyncio
import sys

from bleak import BleakClient, BleakScanner

NUS_RX = "6E400002-B5A3-F393-E0A9-E50E24DCCA9E"
NUS_TX = "6E400003-B5A3-F393-E0A9-E50E24DCCA9E"


def crc16(data: bytes) -> int:
    crc = 0xFFFF
    for byte in data:
        crc ^= byte
        for _ in range(8):
            crc = (crc >> 1) ^ 0xA001 if crc & 1 else crc >> 1
    return crc & 0xFFFF


def frame(command: int, payload: bytes = b"", sequence: int = 1) -> bytes:
    body = bytes(
        [
            0x01,
            sequence & 0xFF,
            (sequence >> 8) & 0xFF,
            command,
            len(payload) & 0xFF,
            (len(payload) >> 8) & 0xFF,
        ]
    ) + payload
    crc = crc16(body)
    return bytes([0xAA, 0x55]) + body + bytes([crc & 0xFF, (crc >> 8) & 0xFF])


async def main() -> int:
    print("scanning for BUC-ESP32 ...")
    device = await BleakScanner.find_device_by_name("BUC-ESP32", timeout=15.0)
    if device is None:
        print("FAIL: device not found")
        return 1
    print(f"found: {device.address} {device.name}")

    notifications = []
    connected = asyncio.Event()

    def on_notify(_, data: bytearray) -> None:
        notifications.append(bytes(data))
        print(f"notify: {bytes(data).hex(' ')}")

    async with BleakClient(device) as client:
        print(f"connected={client.is_connected}, mtu={getattr(client, 'mtu_size', '?')}")
        await client.start_notify(NUS_TX, on_notify)

        heartbeat = frame(0x01, b"", 7)
        print(f"write heartbeat: {heartbeat.hex(' ')}")
        await client.write_gatt_char(NUS_RX, heartbeat, response=False)
        await asyncio.sleep(1.0)

        control = frame(
            0x10,
            (1000).to_bytes(2, "little", signed=True)
            + (0).to_bytes(2, "little", signed=True)
            + (0).to_bytes(2, "little", signed=True)
            + (-1000).to_bytes(2, "little", signed=True)
            + (0x0003).to_bytes(2, "little"),
            8,
        )
        print(f"write control: {control.hex(' ')}")
        await client.write_gatt_char(NUS_RX, control, response=False)
        await asyncio.sleep(0.6)

        stop = frame(0x11, b"\x01", 10)
        print(f"write stop: {stop.hex(' ')}")
        await client.write_gatt_char(NUS_RX, stop, response=False)
        await asyncio.sleep(0.6)

        await client.stop_notify(NUS_TX)

    if not notifications:
        print("FAIL: no notifications received")
        return 1
    print(f"OK: {len(notifications)} notification(s) received over BLE")
    return 0


if __name__ == "__main__":
    sys.exit(asyncio.run(main()))
