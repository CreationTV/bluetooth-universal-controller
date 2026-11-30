# ESP32-WROOM-32E 调试固件（BUC debug bridge）

给 Android 端「蓝牙通用控制终端」配套的 ESP32 固件：一块板同时开 **BLE（NUS）** 与
**经典蓝牙 SPP**，实现 App 的默认二进制协议和一套 ASCII 调试命令，用来在没有真实
设备时验证 App 的扫描、连接、控制发送、心跳、急停与监视器。

已在 **ESP32-D0WD-V3（WROOM-32E 模组，CH340 串口）** 上实测：编译、烧录、启动自检、
BLE 端到端（扫描→连接→写心跳→收到 DeviceStatus 通知）、串口文本命令均通过。

## 1. 硬件与引脚

| 用途 | 引脚 | 说明 |
| --- | --- | --- |
| 输出 A（PWM） | GPIO25 | 5 kHz / 8 bit，`OUT` 命令或控制帧左摇杆 X 驱动 |
| 输出 B（PWM） | GPIO26 | 同上，右摇杆 Y 驱动 |
| 板载 LED | GPIO2 | 状态指示；`LED 0..255` 可接管为亮度 |
| 串口 | GPIO1/GPIO3 | 115200，USB 转串口（CH340） |

不需要任何外部元件即可验证：串口控制台 + 板载 LED + 用万用表/LED 看 GPIO25/26。

## 2. 功能

- **双链路同时可用**：BLE 广播名 `BUC-ESP32`（NUS UUID，App 内置 Profile 直接可用）；
  经典蓝牙 SPP 名称同为 `BUC-ESP32`。
- **App 默认协议**：
  | 命令 | 固件行为 |
  | --- | --- |
  | `0x01` 心跳 | 回 `0x81` DeviceStatus（状态位、运行秒数、剩余堆、帧计数、CRC 错误数）+ `0x80` ACK |
  | `0x10` 控制帧 | 左摇杆 X → GPIO25、右摇杆 Y → GPIO26；A/X 键闪一下板载灯；回 ACK |
  | `0x11` 停止 | 两路输出清零并锁存，回 ACK |
  | 其他 | 回 `0x82` ErrorReport |
- **ASCII 调试命令**（BLE / SPP / USB 串口任选，`\n` 结尾，另见下表）。
- **安全超时**：控制帧停止 800 ms 后自动清零输出（可 `SAFETY off` 或改成 100–10000 ms）。
- **数据流模拟**：`STREAM on 50` 让固件按固定周期回吐正弦轨迹控制帧，用来测 App 的监视器与图表。
- **启动自检**：芯片型号、Flash 大小、SDK、堆、蓝牙 MAC、两条链路的广播状态。
- **统计**：`STAT` 一条命令看到帧数、CRC 错误、噪声字节、锁存状态。

## 3. 构建与烧录

依赖本机已装的 PlatformIO（`%USERPROFILE%\.platformio`）与 espressif32 平台，无需联网。

```bash
PIO="$USERPROFILE/.platformio/penv/Scripts/pio.exe"
cd firmware/esp32-debug-bridge

"$PIO" run                 # 编译
"$PIO" run -t upload       # 烧录（platformio.ini 里 upload_port = COM7）
"$PIO" device monitor      # 串口日志，退出 Ctrl+C
```

串口不是 COM7 时改 `platformio.ini` 的 `upload_port` / `monitor_port`，或命令行
`pio run -t upload --upload-port COM3`。

**进不了下载模式**（报 `Wrong boot mode detected`）：按住板上的 BOOT 键，点一下 RST/EN，
松开 BOOT，再执行上传。自动复位偶尔会失败，重试一次通常就好。

产物：`.pio/build/esp32dev/firmware.bin`；分区用 `huge_app.csv`（3 MB app），
当前占用 Flash 36.4%，RAM 12.2%。

## 4. 与 App 对接

1. App → **设置** → 选 Profile **BLE NUS**（`6E400001-…` / Write `6E400002-…` / Notify `6E400003-…`）→ 保存。
2. App → **设备** → 扫描 → 连接 `BUC-ESP32`（BLE）。经典蓝牙则先系统配对，再在 App 里连接同一台。
3. **控制台**：发送 `PING` 应回 `PONG <ms>`；发送 `STAT` 回一行统计。
4. **手柄**：推摇杆 → GPIO25/26 的占空比跟随；按 A → 板载灯闪；按急停 → 输出清零并锁存，
   固件拒收后续控制帧直到 `RELEASE` 或重启。
5. **监视**：看到 TX/RX 计数、`0x81` 状态帧与 `0x80` ACK 帧。

> 没有接线、只想用串口监视器时：跳过 App，直接看第 5 节。`HB` / `CTL` / `FRAME` / `BAD`
> 四个命令会把**真正的协议帧注入到接收解析器**，效果与手机发来的字节完全一致。

## 5. 用串口监视器交互（无需接线）

板子只插 USB 就行，GPIO25/26 不接东西也可以（PWM 只是没人听，不报错；板载灯 GPIO2 自带）。

```bash
pio device monitor -p COM7 -b 115200      # 或任意串口助手，115200 8N1
```

打开后直接敲命令按回车。常用的三条自测：

| 想验证 | 输入 | 预期输出 |
| --- | --- | --- |
| 收帧→回帧是否正常 | `HB` | `OK HB injected` + `AA 55 … 81 0B…`（状态）+ `AA 55 … 80 02…`（ACK） |
| 控制帧是否驱动输出 | `CTL 1000 0 0 -1000` | `OK CTL …` + ACK；`STAT` 里 `ctl` 加一 |
| 自己拼帧/验证 CRC | `FRAME AA 55 01 07 00 01 00 00 E5 CA` | 与 `HB` 相同；改成错 CRC 则无回复、`crc` 加一 |
| CRC 错误处理 | `BAD` | 无回复（`ECHO 1` 时打印 `BADCRC`），`STAT` 的 `crc` 加一 |

`stream on 50` 可以让固件自己吐控制帧，配合 `STAT` 观察计数变化。

> 注入的控制帧同样受 800 ms 安全超时约束（`[SAFE] control timeout` 属正常行为）；
> 想长时间保持某路输出，直接用 `OUT a b`，或先 `SAFETY OFF`。

## 6. 文本命令

| 命令 | 作用 |
| --- | --- |
| `HELP` | 列出命令 |
| `PING` | 回 `PONG <millis>` |
| `WHO` | 身份与支持的链路 |
| `STAT` | 运行时间、堆、链路、帧/CRC/控制/心跳/文本计数、锁存、安全超时 |
| `LED 0..255` | 把板载灯改成指定亮度（接管状态指示） |
| `OUT <a> <b>` | 直接设置两路 PWM（0–255），同时解除锁存 |
| `ECHO 0|1` | 打开后把收到的原始文本/噪声回显，便于测收发 |
| `STREAM ON [ms]` / `STREAM OFF` | 周期发送正弦控制帧（默认 50 ms，20–2000 ms） |
| `STOP` / `RELEASE` | 锁存/解除输出 |
| `SAFETY ON [ms]` / `SAFETY OFF` | 控制帧超时保护（默认 800 ms） |
| `HB` | 注入心跳帧 `0x01`，走真实解析器 |
| `CTL <lx> <ly> <rx> <ry> [btn]` | 注入控制帧 `0x10`（轴 −1000..1000，btn 位掩码） |
| `FRAME <hex>` | 把任意十六进制字节注入接收解析器（空格/逗号/冒号均可） |
| `BAD` | 注入 CRC 被破坏的帧，验证错误处理 |
| `RESET` | 软件重启 |


USB 串口与两条蓝牙链路共用同一套命令与协议，回复走收到命令的那条链路。

## 7. 自检脚本

`tools/ble_selftest.py` 用 bleak 走一遍 BLE 全链路（扫描 → 连接 → 写心跳 → 收 DeviceStatus →
写控制帧 → 写停止帧），需要先装依赖：

```bash
python -m venv /tmp/blectl
/tmp/blectl/Scripts/python -m pip install bleak -i https://mirrors.aliyun.com/pypi/simple/
/tmp/blectl/Scripts/python tools/ble_selftest.py
```

实测输出（2026-11-30）：

```
found: D4:E9:F4:E8:A9:56 BUC-ESP32
connected=True, mtu=517
write heartbeat: aa 55 01 07 00 01 00 00 e5 ca
notify: aa 55 01 01 00 81 0b 00 02 04 00 00 00 84 00 01 00 00 00 2e
notify: aa 55 01 02 00 80 02 00 07 00 a0 51
write control: aa 55 01 08 00 10 0a 00 e8 03 00 00 00 00 18 fc 03 00 06 c2
notify: aa 55 01 03 00 80 02 00 08 00 b5 61
write stop: aa 55 01 0a 00 11 01 00 01 9e 56
notify: aa 55 01 04 00 80 02 00 0a 00 c2 c1
OK: 5 notification(s) received over BLE
```

## 8. 已知限制

- BLE 通知按 **20 字节** 分片（兼容 MTU 23 的保守值），所以一帧 21 字节的 DeviceStatus
  会被拆成两次 notify —— App 的 `PacketAssembler` 本来就按流式处理，不影响正确性。
- 未实现 OTA、配对加密（BLE 无 bond，SPP 由系统配对）。
- 板载 LED 由 LEDC 通道 2 驱动，与两路输出共用 5 kHz 定时器组；改频率需同时考虑三路。
- 只实现了 App 的默认二进制协议与文本命令，没有做自定义二进制协议的 MCU 侧编辑器。
- SPP 侧未在 Windows 上做自动化验证（Android 手机端更接近真实使用场景）。

## 9. 排障

| 现象 | 处理 |
| --- | --- |
| `Wrong boot mode detected (0x13)` | 这块板 DTR 没接 IO0，只能手动：按住 BOOT → 按 RST（或拔插 USB）→ 松开 BOOT，再上传 |
| `could not open port COM7` | 关掉串口监视器 / Arduino IDE，端口被占用 |
| 打开串口后板子重启 | CH340 的 DTR 复位，属正常现象 |
| BLE 扫描不到 | 确认 `[BLE] advertising` 日志；Windows 蓝牙打开；离板子近一点 |
| App 连上但没数据 | 确认 Profile 是 BLE NUS；写特征值是否 WithResponse 不影响，固件两者都收 |
