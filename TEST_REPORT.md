# 测试与验收报告

版本：**1.5.0-M5** · 日期：2026-12-01 · 环境：Windows 11 / JDK 21 (Temurin 21.0.13.1) /
Gradle 9.9.3 / AGP 9.5.3 / compileSdk 37.2 / 无真机。

## 1. 结论摘要

| 项 | 结果 |
| --- | --- |
| 构建 | `:app:assembleDebug` **BUILD SUCCESSFUL** |
| 单元测试 | **115 个用例，0 失败**（core-protocol 89 + core-bluetooth 19 + app 7） |
| APK | 已产出 `app/build/outputs/apk/debug/app-debug.apk`（15,983,022 B，v1.5.0-M5） |
| Lint | `:app:lintDebug` **通过**（6 warning / 1 hint / 0 error） |
| 安装运行 | **未验证**（本机无 Android 设备 / 模拟器） |
| 真实 SPP / BLE 通信 | **部分验证**：ESP32 调试固件已在 BLE 上用 PC 中央设备跑通（见 §8）；Android App 自身与真机通信仍未验证 |
| M2 验收（不改源码新建设备配置/布局/映射） | **逻辑与 UI 已实现并通过编译/单测**，实机交互未验证 |
| M3 七项（宏/曲线/协议字段/Wi-Fi/USB/多设备/自动化） | **逻辑与 UI 已实现并通过编译/单测**，除 ESP32 BLE 外的真机链路未验证 |
| M5（USB 转 TTL U1–U6 / U7） | U1–U6 已实现并通过编译、单测与 lint；U7 真机（手机 OTG + CH340/CP2102）**待验证** |

## 2. 构建记录

```
命令: gradle.bat :app:assembleDebug :core-protocol:test :core-bluetooth:testDebugUnitTest :app:testDebugUnitTest :app:lintDebug
结果: BUILD SUCCESSFUL in 1m 26s
APK:  app/build/outputs/apk/debug/app-debug.apk  15,983,022 bytes
```

APK 元数据（`aapt2 dump badging` 实测）：

```
package: name='com.buc.controller' versionCode='6' versionName='1.5.0-M5'
compileSdkVersion='37'  minSdkVersion:'26'  targetSdkVersion:'37'
uses-permission: BLUETOOTH(maxSdk 30) / BLUETOOTH_ADMIN(maxSdk 30)
uses-permission: BLUETOOTH_SCAN(neverForLocation) / BLUETOOTH_CONNECT
uses-permission: ACCESS_FINE_LOCATION(maxSdk 30)
uses-permission: INTERNET / ACCESS_NETWORK_STATE
uses-feature: android.hardware.usb.host(required=false)
```

## 3. 单元测试明细

### core-protocol（89 例，JVM）

| 测试类 | 例数 | 覆盖内容 |
| --- | --- | --- |
| `Crc16Test` | 4 | 标准向量 `"123456789"→0x4B37`、小端字节序、offset/length、非法区间 |
| `FrameCodecTest` | 5 | 编解码往返、CRC 篡改、错误帧头、截断、空 payload 心跳 |
| `PacketAssemblerTest` | 8 | 一包多帧、跨块重组、前导垃圾、坏帧恢复、超长长度伪帧头、reset、64 帧连发 |
| `CodecTest` | 6 | HEX 分隔符/紧凑/奇数位/非法字符、ASCII 行尾、控制字符转义、UTF-8、显示净化 |
| `ControlStateTest` | 5 | 状态合并、revision 只读、轴钳制、急停锁存与解除、reset |
| `StickMathTest` | 5 | 死区、灵敏度曲线、输出钳制、minOutput、中心偏移 |
| `CommandMapperTest` | 4 | 默认控制帧、ON_PRESS 离散命令、轴映射 0..255、禁用规则 |
| `DeviceProfileSerializationTest` | 3 | 默认 Profile JSON 往返、NUS UUID、sanitize 夹紧 |
| `ProtocolFrameExampleTest` | 1 | 完整帧布局逐字节断言（`AA 55 | 01 | 02 01 | 10 | 0A 00 | 20×00`，20 字节） |
| `BleEndpointResolverTest` | 5 | 空 UUID 回退 NUS、尝试顺序、自定义优先、NUS 不重复、preset label |
| `ProtocolEncoderTest` | 7 | 二进制帧一致、ASCII 控制行、ASCII 心跳/停止、HEX 裸 payload、自定义帧头+CRC、坏帧头回退、ASCII 中位值、心跳周期 |
| `ConsoleCommandTest` | 6 | ASCII 行尾 / 无行尾编码、HEX 编码、坏 HEX 报错、`sanitized()`、默认指令集 |
| `ConfigPackTest` | 6 | JSON 往返、空文本、坏 JSON、未来版本拒绝、空配置、Profile ID 重复、sanitize |
| `MappingDeadZoneTest` | 2 | 死区内输出 0、轴输入重标定（±375 映射、±1000 端点） |
| `ProtocolFieldTest` | 7 | 有符号/无符号整数、scale+bias、float32+bool、越界跳过、sanitize、format、小端重标定 |
| `MacroRunnerTest` | 9 | ASCII 指令编码、RAW+DELAY、循环、缺指令失败、坏 HEX、控制帧回验、ASCII 协议、空宏、sanitize |
| `UsbSerialConfigTest` | 6 | 默认 115200 8N1、format 含校验/流控、sanitized 夹紧、validate 中文错误、XON/XOFF 合法、JSON 往返 |

### core-bluetooth（19 例，JVM + 虚拟时钟）

| 测试类 | 例数 | 覆盖内容 |
| --- | --- | --- |
| `DataSenderTest` | 5 | 正常发送与计数、未连接拒绝、未连接传输拒绝、空负载拒绝、控制包插队 |
| `ControlSchedulerTest` | 3 | 首次状态变化发控制帧（校验 axis 值）、仅变化模式稳定后停发、急停锁存后发送 Stop 帧 |
| `UsbSerialCatalogTest` | 4 | VID:PID → CH34x/CP21xx/FTDI/PL2303 映射、驱动类名、fallback、设备行文案 |
| `UsbSerialTransportTest` | 7 | 参数应用、open 失败关闭并 ERROR、非法参数不创建会话、写成功/失败、incoming 转发、换设备关闭旧会话、空 deviceId 拒绝 |

测试用 `MockTransport` / `GatedTransport` / `FakeSession` 替代真实链路，调度器使用 `runTest` 虚拟时钟，
因此 30 Hz 周期发送与 USB 读写都不依赖真实硬件。

### app（7 例，JVM）

| 测试类 | 例数 | 覆盖内容 |
| --- | --- | --- |
| `HelpContentTest` | 7 | 每个页面两种模式非空、新手含步骤、含 CODE 示例、关键教程词、12 门课、搜索与收藏、USB-TTL 指南与依赖校验和 |

## 4. 已知未覆盖

| 区域 | 原因 | 影响 |
| --- | --- | --- |
| Compose UI 交互 | 未引入 Robolectric / 仪器测试 | 页面行为靠编译与人工审查 |
| Room DAO | 同上 | SQL 与迁移仅代码审查 |
| SPP 连接 | 无经典蓝牙模块 | 真机握手、读循环、断连未验证 |
| BLE 连接 | 无 BLE 模块 | MTU 协商、CCCD 订阅、分片写入未验证 |
| 扫描与权限 | 无真机 | 广播接收、BLE 扫描、运行时权限流程未验证 |
| 安装与启动 | 无设备/模拟器 | APK 可安装性未实测 |

## 5. 对照任务书 §24 验收清单（22 项）

| 编号 | 项目 | 状态 | 说明 |
| --- | --- | --- | --- |
| 01 | Android APP 正常安装运行 | **未验证** | APK 已产出并校验元数据；无设备可安装 |
| 02 | SPP 真实设备双向通信 | **未验证** | ESP32 固件已开 SPP；未在 Android 端配对实测 |
| 03 | BLE 真实设备双向通信 | **部分通过** | ESP32 固件 ↔ PC（bleak）BLE 全链路通过；Android App 端未实测 |
| 04 | 设备管理 扫描/连接/断开 | 部分 | 代码完成；实机未验证 |
| 05 | 统一通信层 SPP/BLE 接口统一 | 通过 | `BluetoothTransport` 单一接口 |
| 06 | ASCII 正常收发 | 通过（JVM） | `AsciiCodec` + 控制台路径；实机未验证 |
| 07 | HEX 正常收发 | 通过（JVM） | `HexCodec` 解析/显示；实机未验证 |
| 08 | 二进制协议编码和解析正确 | 通过 | 83 例协议单测（含 `ProtocolEncoder` 四种模式、`ProtocolField` 字段解析） |
| 09 | 控制台正常使用 | 部分 | UI 编译通过；快捷指令面板逻辑有单测；实机未验证 |
| 10 | 常用指令保存和调用 | 通过（JVM/数据层） | `ConsoleCommand` + Room `console_command` + 指令库 UI；实机发送未验证 |
| 11 | 双摇杆独立控制 | 通过（逻辑） | `ControlState` 左右轴独立 + 映射单测 |
| 12 | 功能按键支持自定义 | 通过（模型+UI） | 按键事件 / 绑定命令字 / 布局编辑器 |
| 13 | 控制状态模型合并 | 通过 | `ControlState` 单测 |
| 14 | 控制发送周期正常 | 通过（JVM） | `ControlSchedulerTest` 虚拟时钟 |
| 15 | 指令映射可自定义 | 通过（数据层+UI） | `CommandMapping` JSON + `MappingEditorScreen` |
| 16 | 手柄编辑器可调布局 | 通过（UI 编译） | `LayoutEditorScreen` 拖拽/属性/布局库；实机未验证 |
| 17 | Profile 多套配置 | 通过 | 默认 / HM-10 / NUS + 自定义 + 新建/复制/删除 |
| 18 | 配置导入导出 | 通过（JVM 校验） | `ConfigPack` + `ConfigPackTest` + SAF 导入导出 |
| 19 | 异常处理 断线后停止发送 | 部分 | 断连 collector 停调度器/退 GAMEPAD/清锁存；`safetyTimeoutMs` 可配；M3 多设备断连只移除对应链路 |
| 20 | 模拟器可独立测试 | 通过 | `MockTransport` + 单测 |
| 21 | 单元测试核心通过 | 通过 | 97 / 97 |
| 22 | 工程交付 完整源码及 APK | 通过 | 源码 + APK + 5 份根文档 + 协议与 MCU 示例 |

**明确未完成项**：01、02、03 与 04/06/07/09/19 的实机部分。
01–03 与 04 的实机部分**仅因缺少真实硬件**；16、18 的 UI 交互部分同样需要真机确认。

## 6. 复现方式

```bash
export JAVA_HOME='D:\WorkSpace\Android development toolchain\jdk21'
export ANDROID_HOME='D:\WorkSpace\Android development toolchain\android-sdk'
TC='D:\WorkSpace\Android development toolchain'

# 构建
"$TC/gradle-9.9.3/bin/gradle.bat" :app:assembleDebug

# 测试（想强制重跑加 --rerun-tasks 或先 cleanTest）
"$TC/gradle-9.9.3/bin/gradle.bat" :core-protocol:test :core-bluetooth:testDebugUnitTest

# 校验 APK
"$TC/android-sdk/build-tools/36.0.0/aapt2.exe" dump badging \
  app/build/outputs/apk/debug/app-debug.apk
```

## 7. 下一次验证（有硬件时）

1. `adb install -r app-debug.apk`，确认冷启动进入「设备」页。
2. HC-05 配对后扫描、连接，用控制台发送 ASCII，MCU 回显。
3. HM-10 / NUS 设备连接，确认 MTU 协商日志与通知订阅，推摇杆观察控制帧。
4. 按急停，确认 MCU 立即停转且 App 显示急停锁存。
5. 断开模块电源，确认监视页出现发送失败、控制台不再排队。

## 8. ESP32 固件实测（2026-11-30 补做）

对象：ESP32-D0WD-V3（WROOM-32E 模组，CH340，COM7），固件位于 `firmware/esp32-debug-bridge/`。

| 项 | 结果 | 证据 |
| --- | --- | --- |
| 编译 | 通过 | `pio run` SUCCESS，Flash 36.4%（3 MB 分区）、RAM 12.2% |
| 烧录 | 通过 | `pio run -t upload` SUCCESS，写入 1,154,800 B 并校验哈希 |
| 启动自检 | 通过 | 串口输出芯片/Flash/SDK/堆/蓝牙 MAC/两条链路广播状态 |
| BLE 扫描与连接 | 通过 | bleak 扫描到 `BUC-ESP32`（D4:E9:F4:E8:A9:56），MTU 517 |
| 心跳 → DeviceStatus | 通过 | 写 `0x01` 后收到 `AA 55 … 81 0B 00 …` 与 `0x80` ACK |
| 控制帧 → PWM/ACK | 通过 | 写 `0x10`（leftX=1000, rightY=−1000）后收到 ACK |
| 停止命令 | 通过 | 写 `0x11` 后收到 ACK，输出锁存 |
| 文本命令 | 通过 | 串口 `PING→PONG`、`STAT`、`OUT 128 64`、`SAFETY`、`STOP/RELEASE`、`HELP` |
| 串口注入自测 | 通过 | `HB`→DeviceStatus+ACK；`CTL 1000 0 0 -1000 5`→ACK、`ctl` 计数 +1；`FRAME AA 55 … E5 CA`→按帧解析并回帧；`BAD`→`BADCRC`、`crc` 计数 +1、无回复 |
| 安全超时 | 通过 | 控制帧停止 800 ms 后串口打印 `[SAFE] control timeout, outputs cleared` |
| 坏 CRC 帧 | 通过 | 丢弃且不回包，CRC 错误计数增加 |

仍未验证：Android App 与 ESP32 之间的 BLE/SPP 实机收发（需要手机安装 APK 后手动验证，
步骤见 §7 与 `firmware/esp32-debug-bridge/README.md` 第 4 节）。

## 9. M2 范围与验证方式（2026-11-30）

M2 补齐了「用户不修改源码即可新建设备配置、自定义手柄布局与指令映射」所需的全部 UI 与数据链路。
由于本机仍无 Android 设备/模拟器，M2 项按「编译 + JVM 单测 + 代码审查」验收，实机交互
（触摸拖拽、SAF 文件选择、连真机发码）列为未验证。

| M2 项 | 实现位置 | 验证方式 |
| --- | --- | --- |
| 常用指令管理 + 分类 | `ConsoleCommand` / `CommandManagerScreen` / Room `console_command` | `ConsoleCommandTest` 6 例 + 编译 |
| 快捷发送与自动发送 | `ConsoleViewModel.toggleAutoSend` + 分类 chips 面板 | 代码审查（断连/退出/手动停止三处取消） |
| 多设备 Profile | `AppContainer.createProfile/duplicateProfile/deleteProfile` + 设置页 | 编译 + 代码审查 |
| 摇杆参数 | `JoystickConfig` + 设置页 Slider/Switch | `StickMathTest` 5 例 + 编译 |
| 按键自定义与事件 | `ButtonEventType` + `GamepadViewModel.onElementDown/onElementUp` | 编译 + 代码审查 |
| 布局编辑器 | `LayoutEditorScreen` + `LayoutEditorViewModel` + `gamepad_layout` 表 | 编译；拖拽未实测 |
| 指令映射编辑 | `MappingEditorScreen` + `MappingEditorViewModel` | `CommandMapperTest`/`MappingDeadZoneTest` + 编译 |
| 协议自定义 | `ProtocolEncoder`（二进制/HEX/ASCII/自定义帧头+CRC） | `ProtocolEncoderTest` 8 例 |
| 导入导出 | `ConfigPack` + `ConfigRepository` + SAF 页面 | `ConfigPackTest` 6 例；文件选择未实测 |
| 通信监视器 | `RateWindow` + `MonitorViewModel.render/buildExport` | 编译 + 代码审查 |
| 异常处理 | 断连 collector、`releaseAllButtons`、`safetyTimeoutMs` | 编译 + 代码审查 |
| 完整测试 | 75 例 | 见 §3 |

数据库 v1→v2 迁移：`MIGRATION_1_2` 创建 `console_command` 与 `gamepad_layout` 两张表，
schema 快照在 `app/schemas/com.buc.app.data.db.BucDatabase/{1,2}.json`。

## 10. M3 范围与验证方式（2026-11-30 补做）

任务书 §M3 的七项与实现位置：

| 项 | 实现位置 | 验证方式 |
| --- | --- | --- |
| 指令宏 | `core-protocol/.../macro/Macro.kt`、`MacroRunner.kt`；`app/.../core/MacroExecutor.kt`；`ui/macros/*`；Room `macro` 表 | `MacroRunnerTest` 9 例（虚拟时钟、Mock sink）；UI 编译通过 |
| 实时数据曲线 | `ui/monitor/MonitorViewModel.kt`（`chart`/`decodedFields`）、`MonitorScreen.kt`（`Sparkline`） | 编译通过；字段解析由 `ProtocolFieldTest` 覆盖 |
| 高级协议编辑器 | `ProtocolConfig.fields`、`ProtocolField`/`ProtocolFieldParser`、设置页「高级协议字段」 | `ProtocolFieldTest` 7 例 |
| Wi-Fi TCP/UDP | `WifiTcpTransport`、`WifiUdpTransport`、`ConnectionConfig.host/port`、设备页 Wi-Fi 卡 | 编译通过；无真实 TCP/UDP 设备可测 |
| USB OTG 串口 | `UsbCdcAcmTransport`、`UsbSerialProbe`、设备页 USB 卡、Manifest usb.host | 编译通过；无 OTG 设备可测 |
| 多设备连接扩展 | `ConnectionManager`（`connections`/`activeDeviceId`/`activate`/`disconnect(deviceId)`）、设备页「活动连接」 | 编译通过；单测覆盖发送队列与调度；多链路实机未测 |
| 自动化控制任务 | `AutomationConfig`、`AutomationEngine`、设置页「自动化」 | 编译通过；连接边沿逻辑靠代码审查 |

稳定性约束：M1/M2 的 75 例测试未修改断言即保持通过，M3 后合计 91 例 0 失败；M4 未改动通信与控制代码，新增帮助内容测试后合计 97 例 0 失败。

数据库 v1→v2→v3：`console_command`、`gamepad_layout`、`macro` 三张表由 `MIGRATION_1_2`、
`MIGRATION_2_3` 增量建立，旧数据保留。

## 11. M4 使用指南与新手教学（2026-11-30）

依据 `User Prompt/additional prompt.md`（V1.2）。

### 11.1 实现位置

| 任务书要求 | 实现 |
| --- | --- |
| 所有主要页面有指南入口 | `BucScreen(guide = PageGuideId.X)` 渲染圆形「?」；设备 / 控制台 / 手柄 / 布局编辑器 / 映射编辑器 / 指令 / 宏 / 监视 / 设置 9 个页面 + 协议 / 安全指南共 11 个 `HelpTopic` |
| 独立全屏可滚动指南、进阶折叠 | `PageGuideScreen`（LazyColumn，`HelpSection.advanced` 默认折叠） |
| 新手 / 专业双层与默认模式记忆 | `HelpLevel`、`HelpLevelChips`、DataStore `helpMode`；两种模式对应同一功能 |
| 12 门离线学习中心 + 进度 | `CourseCatalog`（12 门）、`HelpCenterScreen`、DataStore `helpCourseProgress` |
| 搜索与收藏 | `HelpRepository.search`、`HelpSearchScreen`、DataStore `helpFavorites` |
| 不影响通信与控制 | 帮助为纯静态内容 + 独立路由；原 91 例测试断言未改 |

### 11.2 内容校验（自动化）

`app/src/test/java/com/buc/app/help/HelpContentTest.kt`（6 例）：
每个 `PageGuideId` 两种模式非空、新手模式含 STEPS、至少一个 CODE 示例；关键教程词
（HC-05 / NUS / LED_ON / LeftY / CRC16 / 看门狗 / 硬件急停）；12 门课 id 唯一且含步骤；
`search("CRC")` 命中协议指南；空查询返回空；收藏与进度文案。

### 11.3 结果与未验证项

- 构建 `BUILD SUCCESSFUL`，测试 **97 例 0 失败**，APK 15,911,004 B。
- 未验证：本机无 Android 设备/模拟器，指南页面滚动、折叠、搜索、收藏的真机交互未验证；
  只验证了编译、内容契约与导航接线。

## 12. M5 USB 转 TTL 串口（2026-12-01）

依据 `User Prompt/USB-TTL/roadmap.md`（U1–U7）。

### 12.1 实现位置

| 任务书要求 | 实现 |
| --- | --- |
| U1 依赖与参数模型 | `com.github.mik3y:usb-serial-for-android:3.12.0`（MIT/JitPack，固定版本，`NOTICE` 记录 AAR/POM SHA-256）；`UsbSerialConfig`（波特率 50–3000000 / 数据位 5–8 / 停止位 1–2 / 校验 / 流控 / DTR / RTS）挂在 `ConnectionConfig.usbSerial` 与 `DeviceProfile.usbSerial`，随整份 Profile JSON 入库（数据库仍 v3，无迁移） |
| U2 枚举 / 端口 / 授权 | `UsbSerialCatalog`（1A86:7523/5523/7522 CH34x、10C4:EA6x CP21xx、0403:600x FTDI、067B:230x PL2303、CDC 0x02/0x0A）；`UsbSerialProbe.listDevices/observe/requestPermission/deviceByName`，权限按设备合并、插拔经 attach/detach 广播刷新 |
| U3 USB 串口 Transport | `UsbSerialSession` 边界 + `UsbSerialSessionFactoryImpl`（open → setParameters → 流控支持检查 → setFlowControl → DTR/RTS，任一步失败关闭端口与连接）；`UsbSerialTransport`（非法参数直接 ERROR、读循环 4096 B / 200 ms、Mutex 串行写、切设备关闭旧会话）；`ConnectionManager` 的 USB 分支与 `sender.cancelPending()` 保证旧请求不会发到新会话 |
| U4 设备页与控制台 | 设备页 USB 卡显示名称、VID:PID、驱动族、端口数，多端口用 chips 选择；设置页「USB 串口参数」卡；`ConnectionInfo.usbSerial` 显示该链路**实际**参数（切 Profile 与改设置都不影响已连接链路，重连才生效） |
| U5 帮助 / 接线 / 排障 | 设备页指南新增新手「USB-TTL」章节（OTG、TX↔RX、共地、电平、供电回灌）与专业章节（参数模型、库版本与校验和、排障关键词）；`README.md` 增加章节；新增 `NOTICE` |
| U6 自动检查 | 见 12.2；另跑 `:app:lintDebug`（通过：6 warning / 1 hint / 0 error） |

### 12.2 自动化验证结果

```
:app:assembleDebug            BUILD SUCCESSFUL
:core-protocol:test           BUILD SUCCESSFUL（89 例）
:core-bluetooth:testDebugUnitTest  BUILD SUCCESSFUL（19 例）
:app:testDebugUnitTest        BUILD SUCCESSFUL（7 例）
:app:lintDebug                通过：0 error / 6 warning / 1 hint
合计 115 例，0 失败
APK: app-debug.apk 15,983,022 B，versionCode 6 / versionName 1.5.0-M5
```

新增/相关测试：`UsbSerialConfigTest`（6）、`UsbSerialCatalogTest`（4）、
`UsbSerialTransportTest`（7，FakeSession/FakeFactory 覆盖 open 失败清理、参数应用、写失败、
读转发、A→B 切换、空 deviceId）、`HelpContentTest.devices_guide_covers_usb_serial_bridge`（1）。

### 12.3 U7 真机验收（待验证）

本机没有 Android 手机与 USB-TTL 模块，以下逐项**未实测**，拿到硬件后按表补齐：

| 项目 | 期望 | 结果 |
| --- | --- | --- |
| 识别与授权 | 插入 CH340 模块后 `listDevices` 出现，连接时系统弹 USB 权限，允许后 CONNECTED | 待验证 |
| 控制台双向（115200 8N1） | 发送 `Hello`，MCU 回显收到；MCU 回 `OK`，监视页出现 RX | 待验证 |
| 控制台双向（9600） | 改 9600 后重连，双向仍正常 | 待验证 |
| 连续收发 ≥ 10 s | 无内存增长异常，监视页 TX/RX 计数持续增加，无写入失败 | 待验证 |
| 握手/异常 | 拔出模块 → 状态 ERROR/断开并提示；重新插入可再次连接 | 待验证 |
| 多设备/多端口 | 同时插两个模块（或 CH340+CP2102），可分别连接并切换活动链路 | 待验证 |
| 其它链路回归 | SPP / BLE / Wi-Fi / Mock 连接与手柄+急停不受影响 | 待验证 |
| 芯片覆盖 | CH340、CP2102 实测；FTDI / PL2303 无样品，标「驱动支持，待实测」 | 待验证 |
