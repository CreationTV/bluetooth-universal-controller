# 默认二进制协议（示例协议）

本协议是 App **内置的示例协议**，不是唯一可用的协议：Device Profile 可切换到 ASCII、
纯 HEX 或自定义二进制格式。MCU 端可以按本协议实现，也可以自行定义后在 App 端配置。

## 1. 帧格式

| 偏移 | 长度 | 字段 | 说明 |
| --- | --- | --- | --- |
| 0 | 1 | SOF0 | 固定 `0xAA` |
| 1 | 1 | SOF1 | 固定 `0x55` |
| 2 | 1 | Version | 协议版本，当前 `0x01` |
| 3 | 2 | Sequence | 序号，**小端**，发送方自增，回绕到 0 |
| 5 | 1 | Command | 命令字 |
| 6 | 2 | Length | Payload 字节数，**小端**，0–4096 |
| 8 | N | Payload | 命令负载 |
| 8+N | 2 | CRC16 | **小端**，覆盖 `Version … Payload`（即偏移 2 起、长度 6+N） |

- CRC：**CRC-16/MODBUS**，多项式 `0xA001`（反射式 0x8005），初值 `0xFFFF`，无最终异或。
- 单帧总长 = `10 + N`。
- 字节序：除特别说明外，多字节整数一律小端。

参考向量：ASCII `"123456789"` 的 CRC-16/MODBUS 为 `0x4B37`，线上字节为 `37 4B`。

## 2. 命令字

| 命令 | 值 | 方向 | Payload |
| --- | --- | --- | --- |
| Heartbeat | `0x01` | App → MCU | 空（0 字节） |
| ControlFrame | `0x10` | App → MCU | 10 字节，见下 |
| Stop | `0x11` | App → MCU | 1 字节 reason |
| ACK | `0x80` | MCU → App | 2 字节，被确认的 Sequence（小端） |
| DeviceStatus | `0x81` | MCU → App | 自定义（建议：状态位 1 字节 + 电压 2 字节） |
| ErrorReport | `0x82` | MCU → App | 1 字节错误码 + UTF-8 文本 |

### ControlFrame Payload（10 字节）

| 偏移 | 类型 | 字段 | 范围 |
| --- | --- | --- | --- |
| 0 | int16 LE | leftX | −1000 … 1000 |
| 2 | int16 LE | leftY | −1000 … 1000（正方向为“上”） |
| 4 | int16 LE | rightX | −1000 … 1000 |
| 6 | int16 LE | rightY | −1000 … 1000 |
| 8 | uint16 LE | buttons | 位掩码 |

按钮位定义（App 默认布局）：

| 位 | 含义 |
| --- | --- |
| 0 | A |
| 1 | B |
| 2 | X |
| 3 | Y |
| 4 | L1 |
| 5 | R1 |
| 6–7 | 预留 |
| 8 | 方向键上 |
| 9 | 方向键下 |
| 10 | 方向键左 |
| 11 | 方向键右 |
| 12–15 | 自定义 |

> 方向键也同时出现在 `ControlState.dpad` 中，映射规则可通过指令映射改写为独立命令字。

### 示例帧

左摇杆全上（`leftY = +1000`）、其余中位、无按键：

```
AA 55 01 02 01 10 0A 00 E8 03 00 00 00 00 00 00 00 00 CRC_L CRC_H
```

（`E8 03` 即 1000 的小端；实际 CRC 由 MCU 与 App 双方按算法计算。）

## 3. 时序与安全

- **周期发送**：默认 `periodicIntervalMs = 33`（约 30 Hz），可在 20–1000 ms 间调整。
- **仅变化发送**：默认开启；关闭后每个周期都发送完整控制帧。
- **心跳**：默认 5 s 一次（`0x01`，空负载），可在设置中调整为 0–60000 ms，0 表示关闭。
- **急停**：手柄页「急停」会锁存本地状态并立即发送 `0x11`（reason=1）。MCU 收到 Stop 必须
  立即停止所有执行器，**不依赖**后续控制帧。
- **断连**：实现可配置在断连时发送停止命令（`stopOnDisconnect`），M1 由手柄页退出与急停覆盖。

## 4. 流式组包（MCU 与 App 相同）

1. 逐字节找 `AA 55`；不匹配则丢弃该字节并继续（逐字节重同步）。
2. 读足 6 字节头部后取 `Length`；超过 4096 视为伪帧头，丢弃首字节重新同步。
3. 读足 `Length` 字节 Payload 与 2 字节 CRC。
4. 校验 CRC；失败则丢弃首字节重新同步，并记录一次 CRC 错误。
5. 成功后回调一帧，继续解析缓冲区里剩余的字节。

App 端实现：`core-protocol/src/main/kotlin/com/buc/protocol/protocol/PacketAssembler.kt`。

## 5. 扩展自定义协议

在 Device Profile 中把 `ProtocolMode` 改为 `CUSTOM_BINARY` 后，帧头与 CRC 开关由
`ProtocolConfig` 描述（`customHeaderHex`、`customIncludeCrc`）。M2 将提供完整的自定义帧
编辑器；M1 已实现默认二进制、ASCII、HEX 三种收发路径。
