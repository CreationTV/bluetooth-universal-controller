# MCU 端参考实现

`mcu_protocol_example.ino` 是 App 默认二进制协议的 Arduino 端完整示例：流式组包、
CRC-16/MODBUS 校验、控制帧执行、心跳状态回报、急停处理。它演示 MCU 侧**最少需要
做什么**，可直接烧录验证链路。

## 1. 用哪块板 / 怎么接线

示例只依赖 `Arduino.h`，在 Uno / Nano / ESP32 / STM32（Arduino 内核）上均可编译。

| 用途 | 引脚（默认） | 说明 |
| --- | --- | --- |
| 串口 | `Serial`（115200） | 与蓝牙透传模块相连 |
| 左舵机 PWM | D9 | 实际项目换成 `Servo.write()` |
| 右舵机 PWM | D10 | 同上 |
| 电机 PWM | D5 | 速度 |
| 电机方向 | D6 | 方向 |
| 板载 LED | D13 | 按键指示 |

## 2. 蓝牙模块接线

**HC-05 / HC-06（经典 SPP，需配对）**

| 模块 | Arduino |
| --- | --- |
| VCC | 5V |
| GND | GND |
| TXD | RX（D0） |
| RXD | TX（D1，经分压） |
| STATE | 可悬空 |

App 侧：设备页扫描经典蓝牙 → 选中 `HC-05` → 连接（Profile 选「默认设备」）。

**HM-10 / AT-09（BLE）**

| 模块 | Arduino |
| --- | --- |
| VCC | 3.3V |
| GND | GND |
| TXD | RX |
| RXD | TX |

App 侧：Profile 选 **BLE HM-10**（Service `0000FFE0-…`，Write `0000FFE1-…`，
Notify `0000FFE1-…`，Write 用 WithoutResponse 更快）。

**Nordic UART Service 设备**（如 nRF52）：Profile 选 **BLE NUS**
（`6E400001-B5A3-F393-E0A9-E50E24DCCA9E` / Write `6E400002-…` / Notify `6E400003-…`）。

若你的模块 UUID 与内置 Profile 不同，在 **设置 → BLE 参数** 中填写实际 UUID 后保存。

## 3. 验证步骤

1. 烧录 sketch，串口打开 115200 看到启动。
2. App：「Mock 连接」→ 控制台发送 `AA 55 01 00 00 01 00 00 37 4B`（心跳帧，CRC 见下方计算）。
   Mock Transport 会把字节回显，控制台 RX 里能看到同一串字节 —— 证明发送路径与显示正常。
3. 换成真实模块：设备页连接后，手柄页推摇杆，MCU 上的舵机 / 电机应跟随。
4. 按「急停」：电机立即停转；MCU 回 ACK，监视页可见 RX 帧。
5. 断开心跳：拔掉模块电源，App 监视页在心跳间隔后会记录发送失败。

## 4. 自发自收的最小验证

不接 App 时，用 USB-TTL 直接把两帧发进 MCU 也能验证组包：

```
心跳:  AA 55 01 01 00 01 00 00 <CRC_L> <CRC_H>
控制:  AA 55 01 02 00 10 0A 00
       E8 03 00 00 00 00 00 00 00 00   # leftY=+1000，其余中位
       <CRC_L> <CRC_H>
```

CRC 覆盖 `01 01 00 01 00 00`（心跳）与 `01 02 00 10 0A 00 E8 03 …`（控制）。
示例代码里 `crc16Modbus()` 与 App 的 `Crc16.modbus()` 完全一致，可用
`core-protocol` 的单测向量交叉核对（`"123456789" → 0x4B37`）。

## 5. 如果要自定义协议

不必改 App 通信引擎，只需：

1. 在 App **设置 → 协议模式** 选 `ASCII` / `HEX` / `CUSTOM_BINARY`；
2. 自定义二进制时按 `ProtocolConfig` 填帧头 `customHeaderHex`、是否含 CRC；
3. MCU 端按同样规则组包即可。

ASCII 模式示例：App 控制台发送 `LED ON\n`，MCU 按行解析 `LED ON`。

## 6. 已知限制

- 示例未实现 MTU 协商后的长包发送；控制帧只有 10 字节，任意 MTU 下都是单包。
- 示例的舵机用 PWM 近似，正式项目请用 `Servo` 库或专用驱动。
- 未覆盖 BLE 长包与多特征值场景，需要时按 `docs/PROTOCOL.md` 的分包规则扩展。
