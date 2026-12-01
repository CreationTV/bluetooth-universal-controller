# 任务看板

状态：`[ ]` 待做 · `[~]` 进行中 · `[x]` 完成。完成标准为「编译通过 + 相关单测通过」，
未验证项必须在 `TEST_REPORT.md` 标注。

## M1 基础可用版

| 编号 | 任务 | 状态 | 证据 |
| --- | --- | --- | --- |
| T1 | 工程骨架：三模块、Version Catalog、阿里云仓库、AGP 9 配置 | [x] | `:app:assembleDebug` BUILD SUCCESSFUL |
| T2 | core-protocol：帧编解码、CRC、流式组包、Hex/Ascii 编解码 | [x] | `Crc16Test` / `FrameCodecTest` / `PacketAssemblerTest` / `CodecTest` |
| T3 | core-protocol：控制模型、摇杆数学、指令映射、布局、Profile | [x] | `ControlStateTest` / `StickMathTest` / `CommandMapperTest` / `DeviceProfileSerializationTest` |
| T4 | core-bluetooth：Transport 接口、Mock、SPP、BLE + GATT 操作队列 | [x] | 编译通过；SPP/BLE 实机未验证 |
| T5 | core-bluetooth：DataSender / DataReceiver / ConnectionManager | [x] | `DataSenderTest`（5 例） |
| T6 | core-bluetooth：ControlScheduler（变化/周期/心跳/停止） | [x] | `ControlSchedulerTest`（3 例） |
| T7 | 扫描与权限（经典 + BLE） | [x] | 编译通过；实机未验证 |
| T8 | app 数据层：Room + DataStore + 仓库 + DI 容器 | [x] | 编译通过；DAO 未单测 |
| T9 | app UI：5 页面（设备 / 控制台 / 手柄 / 监视 / 设置）+ 导航 | [x] | 编译通过；APK 已产出 |
| T10 | 默认二进制协议 + MCU 示例 + 文档 + APK 验收报告 | [x] | `docs/PROTOCOL.md`、`docs/mcu/*`、`TEST_REPORT.md` |
| T11 | ESP32-WROOM-32E 调试固件（BLE NUS + SPP + 协议 + 命令 + 自检脚本） | [x] | `firmware/esp32-debug-bridge/`，BLE 端到端实测通过 |

## M2 完整控制终端

| 编号 | 任务 | 状态 | 证据 |
| --- | --- | --- | --- |
| M2-1 | 常用指令管理（CRUD / 收藏 / 分类 / 快速发送 / 自动发送 / 导入导出） | [x] | `console/ConsoleCommand.kt` + `ConsoleCommandTest`（6 例）、`CommandManagerScreen` |
| M2-2 | 指令分类管理 | [x] | 指令库分类筛选 + 分类字段 |
| M2-3 | 多设备 Profile（新建 / 编辑 / 复制 / 删除 / 切换） | [x] | `AppContainer.createProfile/duplicateProfile/deleteProfile` + 设置页 |
| M2-4 | 自定义摇杆参数（死区 / 灵敏度 / 反向 / 最大最小输出 / 中心偏差 / 回中 / 持续拖动） | [x] | `JoystickConfig` + 设置页摇杆区 |
| M2-5 | 自定义按键（颜色 / 尺寸 / 位置 / 文字 / 事件 Click/Press/Release/LongPress/Toggle / 指令绑定） | [x] | `ButtonEvent`、`ControlElement`、`LayoutEditorScreen` |
| M2-6 | 手柄布局编辑器（增删 / 拖动 / 尺寸 / 颜色 / 层级 / 多布局库 / 应用） | [x] | `LayoutEditorScreen` + `GamepadLayoutRepository` |
| M2-7 | 自定义指令映射规则（来源 / 范围 / 死区 / 输出类型 / 反向 / 命令字 / 触发条件） | [x] | `MappingEditorScreen` + `CommandMapping`、`MappingDeadZoneTest`（2 例） |
| M2-8 | 自定义通信协议（ASCII / HEX / 自定义二进制帧头 + CRC） | [x] | `ProtocolEncoder` + `ProtocolEncoderTest`（8 例） |
| M2-9 | 配置导入导出（Profile / 布局 / 指令，JSON + 校验） | [x] | `ConfigPack` + `ConfigPackTest`（6 例）、`FileIo` |
| M2-10 | 通信数据监视器（字节 / 频率 / 最近收发 / CRC / 解析错误 / HEX-ASCII / 导出） | [x] | `RateWindow`、`CommunicationStats`、`MonitorScreen` 导出 |
| M2-11 | 异常处理完善（断连停发 / 退出释放按键 / 急停优先 / 自动发送停止） | [x] | `AppContainer` 断连 collector、`GamepadViewModel.releaseAllButtons` |
| M2-12 | 完整测试（core-protocol 67 + core-bluetooth 8 = 75 例） | [x] | `BUILD SUCCESSFUL`，75 tests 0 failures |

补充：Room 数据库 v1→v2 增加 `console_command` / `gamepad_layout` 两张表，并提供 `MIGRATION_1_2`（保留旧数据）。

## M3 高级扩展

| 编号 | 任务 | 状态 | 证据 |
| --- | --- | --- | --- |
| M3-1 | 指令宏：多步（发指令 / HEX / 控制帧 / 延时）、循环与轮间延时、可中途停止 | [x] | `macro/Macro.kt`、`macro/MacroRunner.kt`（9 例）、`MacroExecutor`、`MacrosScreen`、Room `macro` 表 |
| M3-2 | 实时数据曲线：监视页曲线 + 帧解析卡片 | [x] | `ProtocolFieldParser`、`MonitorViewModel.chart/decodedFields`、`Sparkline` |
| M3-3 | 高级协议编辑器：字段偏移 / 类型 / 缩放 / 单位 | [x] | `ProtocolConfig.fields`、设置页「高级协议字段」、`ProtocolFieldTest`（7 例） |
| M3-4 | Wi-Fi TCP / UDP | [x] | `WifiTcpTransport`、`WifiUdpTransport`、`ConnectionConfig.host/port`、设备页 Wi-Fi 卡、`WIFI_ESP32` Profile |
| M3-5 | USB OTG 串口（CDC-ACM） | [x] | 初版 `UsbCdcAcmTransport`；M5 已替换为通用 `UsbSerialTransport`，设备页 USB 卡与 Manifest `android.hardware.usb.host` 保留 |
| M3-6 | 多设备连接扩展 | [x] | `ConnectionManager.connections/activeDeviceId/activate/disconnect(deviceId)`、设备页「活动连接」 |
| M3-7 | 自动化控制任务 | [x] | `AutomationConfig`、`AutomationEngine`（连接边沿触发指令与宏）、设置页「自动化」 |
| — | 数据库 v2→v3 | [x] | `MIGRATION_2_3` 建 `macro` 表；宏整份 JSON 存列 |


## M4 使用指南与新手教学（附加任务书 V1.2）

| 编号 | 范围 | 状态 | 证据 |
| --- | --- | --- | --- |
| M4-1 | 全页面指南入口：标题栏圆形「?」，不占主操作区 | [x] | `BucScreen(guide=...)` + `GuideButton`，11 个页面均传入 `PageGuideId` |
| M4-2 | 独立全屏指南页：可滚动、进阶折叠、返回不丢状态 | [x] | `PageGuideScreen`（LazyColumn、advanced 折叠、返回导航） |
| M4-3 | 双层帮助（新手 / 专业）与默认模式记忆 | [x] | `HelpLevel`、`HelpLevelChips`、`AppPreferences.helpMode`、§9 内容对应同一功能 |
| M4-4 | 11 个页面指南内容（蓝牙 / 控制台 / 手柄 / 布局 / 映射 / 指令 / 宏 / 监视 / 设置 / 协议 / 安全） | [x] | `HandbookConnection/Control/Support`，合计 11 个 `HelpTopic` |
| M4-5 | 新手学习中心：12 门离线课程 + 学习进度 | [x] | `CourseCatalog`（12 门）、`HelpCenterScreen`、`helpCourseProgress` |
| M4-6 | 帮助搜索与收藏 | [x] | `HelpRepository.search`、`HelpSearchScreen`、`helpFavorites` |
| M4-7 | 术语解释、APP-通信-MCU 三层、每页完整示例 | [x] | `HelpContentTest`（6 例）校验两种模式、步骤、CODE 示例与关键教程词 |
| M4-8 | 不影响通信与控制逻辑 | [x] | 仅新增帮助模块与导航；原 91 例测试保持通过，合计 97 例 |

数据库：M4 未改表结构（仍为 v3）。


## M5 USB 转 TTL 串口（USB-TTL 任务书 U1–U7）

| 编号 | 范围 | 状态 | 证据 |
| --- | --- | --- | --- |
| U1 | 依赖与串口参数模型：固定 `usb-serial-for-android:3.12.0`（MIT/JitPack），`UsbSerialConfig` 贯通 DeviceProfile / ConnectionConfig / 设置页 / Profile JSON | [x] | `libs.versions.toml`、`settings.gradle.kts`（jitpack）、`UsbSerialConfig.kt`、`UsbSerialConfigTest`（6 例）、`NOTICE`（含 AAR/POM SHA-256） |
| U2 | 枚举 / 端口 / 授权：按驱动探测 CH340/CP2102/FTDI/PL2303/CDC-ACM，显示驱动族与端口数，权限按设备合并请求，插拔自动刷新 | [x] | `UsbSerialCatalog.kt`、重写 `UsbSerialProbe.kt`（`listDevices/observe/requestPermission/deviceByName`）、`UsbSerialCatalogTest`（4 例） |
| U3 | USB 串口 Transport：参数应用、DTR/RTS、串行写、读线程、超时、失败关闭、A→B 切换 | [x] | `UsbSerialSession`/`UsbSerialSessionFactoryImpl`、`UsbSerialTransport`、`ConnectionManager.createUsbTransport`、`DataSender.cancelPending`、`UsbSerialTransportTest`（7 例） |
| U4 | 设备页与控制台：USB 卡片显示实际参数、多端口选择、设置页串口参数区、连接状态显示波特率与格式 | [x] | `DevicesViewModel/Screen`（observe + 端口 chips）、`SettingsScreen`「USB 串口参数」卡、`ConnectionInfo.usbSerial` |
| U5 | 帮助 / 接线 / 排障：设备页指南新增 USB-TTL 新手章节与专业参数章节，README 增加章节，NOTICE 记录依赖 | [x] | `HandbookConnection.kt`（devices 第 8 节 + 专业第 6 节）、`README.md`「USB 转 TTL 串口」、`NOTICE`、`HelpContentTest` USB 断言 |
| U6 | 自动检查与回归：三模块单测 + assembleDebug + lintDebug，覆盖参数/权限/插拔/写失败/会话切换 | [x] | `:app:lintDebug` 通过（6 warning / 1 hint，0 error）、115 例测试 0 失败、APK `1.5.0-M5` |
| U7 | 真机验收：手机 OTG + CH340/CP2102 模块 + MCU 回显 | [~] | **待验证**：本机无 Android 设备与 USB-TTL 模块；验收表见 `TEST_REPORT.md` §12，拿到硬件后按表逐项记录 |

数据库未变更（仍为 v3）：USB 参数随整份 Profile JSON 存储，不需要迁移。

## 阻塞项 / 待确认

- [ ] 真实 BLE 设备的 Service / Write / Notify UUID（当前用 HM-10、NUS 与自填）。
- [ ] MCU 实际帧格式是否与 `docs/PROTOCOL.md` 一致。
- [ ] 是否有真实硬件用于端到端验证（当前全部为代码审查 + Mock + JVM 单测）。
- [ ] U7：需要手机（支持 OTG）+ CH340 或 CP2102 的 USB-TTL 模块 + MCU 回显程序，逐型号记录。
