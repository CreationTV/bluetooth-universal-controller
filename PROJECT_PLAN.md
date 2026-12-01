# 项目计划

依据：`User Prompt/prompt.md`（V1.1）。阶段划分采用任务书 §21 的 **M1 / M2 / M3** 里程碑，
每个里程碑都必须「真实编译 + 单元测试 + 验收报告」后才能标记完成（§22.3）。

## 1. 目标

做一个 Android 蓝牙通用控制终端：同一套通信层同时支持经典 SPP 与 BLE GATT，在它之上提供
串口控制台、虚拟手柄、指令映射、协议配置、通信监视与 Profile 管理，并能通过 MCU 协议示例
直接对接真实设备。

## 2. 里程碑

### M1 基础可用版（已完成）

| 交付物 | 验收方式 |
| --- | --- |
| 三模块工程（`app` / `core-bluetooth` / `core-protocol`） | `:app:assembleDebug` 成功 |
| 统一 Transport：SPP、BLE、Mock | 代码审查 + 单测（Mock/发送队列/调度） |
| 默认二进制协议编解码、CRC、流式组包 | 41 个协议单测 |
| 串口控制台（ASCII / HEX） | 编译 + 代码路径审查 |
| 虚拟手柄（双摇杆、按键、方向键、急停） | 编译 + 状态机单测 |
| 控制状态模型 + 指令映射 + 周期发送 / 心跳 | 8 个蓝牙模块单测 |
| Room + DataStore 持久化 | 编译 + 代码审查 |
| APK | 真实产出并校验 |

### M2 完整控制终端（已完成，v1.2.0-M2）

| # | 范围 | 结果 | 证据 |
| --- | --- | --- | --- |
| 1 | 常用指令管理 + 分类 + 收藏 + 自动发送 | 完成 | `ConsoleCommand` / `CommandManagerScreen` / `ConsoleCommandTest` 6 例 |
| 2 | 控制台快捷指令面板 | 完成 | `ConsoleScreen` 分类 chips + `∞` 自动发送，断连/退出即停 |
| 3 | 多 Profile（新建 / 复制 / 删除 / 切换） | 完成 | `AppContainer.createProfile` 等 + 设置页 |
| 4 | 自定义摇杆参数 | 完成 | `JoystickConfig` + 设置页 Slider/Switch |
| 5 | 自定义按键（事件 / 绑定命令字） | 完成 | `ButtonEventType` + `onElementDown/onElementUp` |
| 6 | 手柄布局编辑器 + 多布局库 | 完成 | `LayoutEditorScreen` / `gamepad_layout` 表 |
| 7 | 指令映射编辑器（死区 / 输出类型 / 触发） | 完成 | `MappingEditorScreen` / `MappingDeadZoneTest` 2 例 |
| 8 | 协议自定义（二进制 / HEX / ASCII / 自定义帧头 + CRC） | 完成 | `ProtocolEncoder` / `ProtocolEncoderTest` 8 例 |
| 9 | 配置导入导出（Profile + 布局 + 指令 JSON） | 完成 | `ConfigPack` / `ConfigPackTest` 6 例 + SAF |
| 10 | 通信监视器（频率 / 最近收发 / HEX-ASCII / 导出） | 完成 | `RateWindow` + `MonitorScreen` |
| 11 | 异常处理（断连停控制、松手回中、退出清理、安全超时） | 完成 | 断连 collector + `releaseAllButtons` + `safetyTimeoutMs` |
| 12 | 完整测试 | 完成 | 75 例 0 失败 |

数据库升级到 v2（`console_command`、`gamepad_layout`，带 `MIGRATION_1_2`）。

### M3 高级扩展（已完成，1.3.0-M3）

依据任务书「M3：高级扩展版本」的七项，且不得影响 M1/M2 稳定性：

| 项 | 交付物 | 验收方式 |
| --- | --- | --- |
| 指令宏 | `Macro`/`MacroRunner`、`MacroExecutor`、宏页面、Room `macro` 表 | `MacroRunnerTest` 9 例 + 编译通过 |
| 实时数据曲线 | 监视页 `Sparkline` + `chart`/`decodedFields` | 编译通过（字段解析有单测） |
| 高级协议编辑器 | `ProtocolConfig.fields` + 设置页字段编辑 | `ProtocolFieldTest` 7 例 |
| Wi-Fi TCP/UDP | `WifiTcpTransport`/`WifiUdpTransport` + 设备页 Wi-Fi 卡 | 编译通过；无真实网络设备 |
| USB OTG 串口 | `UsbCdcAcmTransport`/`UsbSerialProbe` + 设备页 USB 卡 | 编译通过；无 OTG 设备 |
| 多设备连接扩展 | `ConnectionManager` 多链路 + 活动连接列表 | 编译通过；单测覆盖队列/调度 |
| 自动化控制任务 | `AutomationConfig`/`AutomationEngine` + 设置页自动化区 | 编译通过；边沿逻辑代码审查 |

数据库 v1→v2→v3 增量迁移保留旧数据；M1/M2 的 75 例测试未改断言仍全绿，合计 91 例。


### M4 使用指南与新手教学（已完成，1.4.0-M4）

依据 `User Prompt/additional prompt.md`（V1.2）的全页面内嵌指南 + 新手学习中心：

| 任务书要求 | 交付物 | 验收方式 |
| --- | --- | --- |
| 全页面帮助入口 | `BucScreen(guide=...)` + 圆形「?」，11 个 `PageGuideId` | 编译通过 + 11 个指南内容契约测试 |
| 独立全屏指南、进阶折叠 | `PageGuideScreen`（LazyColumn、advanced 折叠） | 编译通过 |
| 新手 / 专业双层 + 记忆 | `HelpLevel`、`HelpLevelChips`、DataStore `helpMode` | 内容契约测试（两种模式非空） |
| 11 个页面指南内容 | `HandbookConnection` / `HandbookControl` / `HandbookSupport` | `HelpContentTest` 关键教程词校验 |
| 12 门离线学习中心 + 进度 | `CourseCatalog` + `HelpCenterScreen` + `helpCourseProgress` | `HelpContentTest`（12 门、唯一 id、含步骤） |
| 帮助搜索与收藏 | `HelpRepository.search` + `HelpSearchScreen` + `helpFavorites` | `HelpContentTest` 搜索断言 |
| 不影响通信与控制 | 纯静态内容 + 独立路由 | 原 91 例测试断言未改，合计 97 例 |

数据库未变更（仍为 v3）。本轮未新增权限，帮助内容全部编译进 APK，离线可读。

### M5 USB 转 TTL 串口（已完成代码，U7 待真机，1.5.0-M5）

依据 `User Prompt/USB-TTL/roadmap.md`：用 OTG + USB-TTL 模块让手机与 MCU 有线通信，
复用控制台 / 手柄 / 监视 / 协议 / 宏 / 自动化，不改现有 SPP/BLE/Wi-Fi 行为。

| 任务书要求 | 交付物 | 验收方式 |
| --- | --- | --- |
| U1 依赖与参数模型 | `usb-serial-for-android:3.12.0`（MIT，固定版本）、`UsbSerialConfig`、`DeviceProfile.usbSerial`、`NOTICE` | 依赖解析 + `UsbSerialConfigTest`（6 例）+ JSON 往返 |
| U2 枚举 / 端口 / 授权 | `UsbSerialCatalog`、重写 `UsbSerialProbe`（listDevices/observe/requestPermission） | `UsbSerialCatalogTest`（4 例） |
| U3 USB 串口 Transport | `UsbSerialSession` 边界、`UsbSerialSessionFactoryImpl`、`UsbSerialTransport`、`ConnectionManager` USB 分支、`sender.cancelPending()` | `UsbSerialTransportTest`（7 例） |
| U4 设备页与控制台 | 设备页 USB 卡（驱动族 / 端口 chips）、设置页「USB 串口参数」、`ConnectionInfo.usbSerial` 显示实际参数 | 编译 + 代码审查；实机未验证 |
| U5 帮助 / 接线 / 排障 | `HandbookConnection` USB-TTL 新手 + 专业章节、README 章节、NOTICE | `HelpContentTest` USB 断言 |
| U6 自动检查 | 三模块测试 + `:app:assembleDebug` + `:app:lintDebug` | 115 例 0 失败、lint 0 error |
| U7 真机验收 | — | **待验证**：缺手机 OTG 与 USB-TTL 模块，见 `TEST_REPORT.md` §12.3 |

数据库未变更（仍 v3）；新增依赖已固定版本并记录校验和，JitPack 不可用时可按 `NOTICE` 换 vendored 源码。

## 3. 阶段节奏

每个里程碑执行 9 步（§22.3）：

1. 更新 `TASKS.md` 的范围与验收标准；
2. 写代码（只改本里程碑范围内的文件）；
3. 编译：`gradle :app:assembleDebug`；
4. 跑测试：`gradle :core-protocol:test :core-bluetooth:testDebugUnitTest`；
5. 出 APK 并校验产物；
6. 写 `TEST_REPORT.md` 的本里程碑章节；
7. 更新 `CHANGELOG.md`、`ARCHITECTURE.md`（如结构变化）；
8. 对照任务书 §24 验收清单逐项打勾；
9. 向用户提交阶段报告（含未验证项与风险）。

## 4. 风险与对策

| 风险 | 影响 | 对策 |
| --- | --- | --- |
| 无真实 BLE / SPP 硬件 | 链路仅能代码审查与 Mock 验证 | 用 Mock Transport 覆盖逻辑；报告中标注未验证项；MCU 示例给出现场核对步骤 |
| 设备 UUID 未知 | 无法连接第三方 BLE 模块 | 内置 HM-10 / NUS 两套 Profile，UUID 可在设置中改 |
| Maven Central 不可达 | 依赖拉不下来 | 全部走阿里云镜像，仓库顺序写在 `settings.gradle.kts` |
| AGP 9 内置 Kotlin 与旧写法冲突 | 构建失败 | 见工具链目录 `AGP9-BUILD-RECIPE.md`（已踩坑并记录） |
| 无 Robolectric / 仪器测试环境 | Room、Compose 逻辑未测 | 核心逻辑放在纯 Kotlin 模块，用 JVM 单测覆盖；UI 层保持薄 |

## 5. 待用户确认的输入（不影响 M1 交付）

1. 真实设备的 BLE Service / Write / Notify UUID。
2. MCU 实际帧格式（若与示例协议不同）。
3. 是否有可用的真实硬件做端到端验证。
