# 架构说明

## 1. 分层

```
┌──────────────────────────────────────────────────────────────┐
│ app（Compose UI + ViewModel + Room/DataStore + AppContainer） │
│  devices / console / gamepad / monitor / settings            │
└───────────────────────────┬──────────────────────────────────┘
                            │ 只依赖下面两层的公开 API
┌───────────────────────────▼──────────────────────────────────┐
│ core-bluetooth（Android 库，无 UI）                          │
│  transport: SPP / BLE / Mock   comm: DataSender/Receiver     │
│  gatt 操作队列                 control: ControlScheduler      │
│  device: 扫描与权限           ConnectionManager 统一门面      │
└───────────────────────────┬──────────────────────────────────┘
                            │
┌───────────────────────────▼──────────────────────────────────┐
│ core-protocol（纯 Kotlin / JVM）                              │
│  frame+CRC / PacketAssembler / 控制模型 / 映射 / 布局 / Profile│
└──────────────────────────────────────────────────────────────┘
```

依赖方向单向：`app → core-bluetooth → core-protocol`。`core-protocol` 不含任何 Android 类型，
因此协议与摇杆数学可以在 JVM 上直接单测（当前 49 个测试全部如此）。

## 2. 模块职责

### core-protocol

| 包 | 内容 |
| --- | --- |
| `model` | `TransportType`、`ConnectionState`、`ConnectionConfig`（含 `usbPort` / `usbSerial` / Wi-Fi host+port）、`BleGattConfig`、`SendResult`、`DiscoveredDevice`、`UsbSerialConfig`（波特率 / 数据位 / 停止位 / 校验 / 流控 / DTR / RTS，`validate` 中文错误）、`UsbParity` / `UsbFlowControl` / `UsbBaudRates` |
| `protocol` | `Crc16`、`FrameCodec`、`ProtocolFrame`、`PacketAssembler`、`ProtocolField`/`ProtocolFieldParser`（字段偏移解析）、`PayloadNumbers`、`ProtocolEncoder`（按 `ProtocolMode` 编码：二进制 / HEX / ASCII / 自定义帧头+CRC）、`DefaultProtocol`、`HexCodec`、`AsciiCodec` |
| `control` | `ControlFrame`、`ControlState`、`StickMath`、`JoystickConfig` |
| `command` | `ButtonBits`、`ButtonEventType`、`CommandMapping`、`CommandMapper`、`MappingRule` |
| `layout` | `GamepadLayout`、`ControlElement`（归一化坐标，含 `TOGGLE_BUTTON` / `EMERGENCY_STOP` / `STATUS`） |
| `console` | `ConsoleCommand`（常用指令、分类、自动发送间隔、ASCII/HEX 编码） |
| `config` | `ConfigPack` / `ConfigPackCodec`（Profile + 布局 + 指令 + 宏的统一导入导出与校验，v2） |
| `macro` | `Macro` / `MacroStep` / `MacroRunner`：多步序列（指令 / HEX / 控制帧 / 延时、循环），可注入 sink 便于单测 |
| `automation` | `AutomationConfig`：连接后自动发送的指令与要启动的宏 |
| `profile` | `DeviceProfile`、`ProtocolConfig`、`ProtocolMode`、`BleEndpoint` / `BleEndpointResolver`（自愈 UUID 匹配），内置 HM-10 / NUS |

### core-bluetooth

| 包 | 内容 |
| --- | --- |
| `transport` | `BluetoothTransport` 接口、`AbstractTransport`、`SppTransport`、`BleTransport`、`WifiTcpTransport`、`WifiUdpTransport`、`UsbSerialTransport`（M5，库驱动）、`MockTransport` |
| `gatt` | `GattOperationQueue`：CompletableDeferred 串行化 GATT 异步操作 |
| `comm` | `DataSender`（双优先级队列）、`DataReceiver`（组包）、`RateWindow`（收发频率）、`LogEntry`、`CommunicationStats`、`ConnectionManager`（M3 起多链路：`connections`/`activeDeviceId`/`activate`） |
| `control` | `ControlScheduler`：变化发送 / 周期发送 / 心跳 / 停止命令（统一走 `ProtocolEncoder`） |
| `device` | `BluetoothScanner`（经典广播 + BLE 扫描）、`BluetoothPermissions`、`UsbSerialProbe`（USB 串口枚举/权限/插拔）、`UsbSerialCatalog`（VID:PID → 驱动族） |
| `usb` | `UsbSerialSession` / `UsbSerialSessionFactory`（可测试边界）、`UsbSerialSessionFactoryImpl`（包装 usb-serial-for-android） |

### app

| 包 | 内容 |
| --- | --- |
| `di/AppContainer` | 手工依赖容器：数据库、仓库、连接管理器、调度器、日志存储、配置导入导出 |
| `data/db` | Room 实体 / DAO / `BucDatabase`（v3：`device_profile`、`console_history`、`connection_history`、`console_command`、`gamepad_layout`、`macro`） |
| `data/prefs` | DataStore 偏好（选中的 Profile、上次设备、帮助模式 / 收藏 / 课程进度） |
| `data/repository` | `ProfileRepository`、`ConsoleRepository`、`ConnectionHistoryRepository`、`ConsoleCommandRepository`、`GamepadLayoutRepository`、`MacroRepository`、`ConfigRepository`、`LogStore` |
| `core/*`（M3） | `MacroExecutor`（宏运行状态/日志/停止）、`AutomationEngine`（连接边沿触发） |
| `ui/*` | 设备 / 控制台 / 手柄 / 宏 / 监视 / 设置六个主页面，加指令库、布局编辑器、映射编辑器三个编辑页；`ui/common/FileIo` 走 SAF 读写；`common/BucScreen` 对所有主页面统一渲染标题栏与圆形「?」指南入口 |
| `help/*`（M4） | 纯静态帮助内容 + UI：`HelpModels`（PageGuideId / HelpLevel / 内容块）、`HelpRepository`（离线内容与搜索）、`HandbookConnection` / `HandbookControl` / `HandbookSupport`（11 个页面指南）、`CourseCatalog`（12 门课）、`HelpUi`（`LocalHelpNavigator`、内容块渲染）、`HelpScreens`（指南 / 学习中心 / 搜索 / 课程 + `HelpViewModel`） |


### 帮助与学习（M4）

- 帮助内容是编译期常量（`help/*`），不经过网络与蓝牙，因此离线可读且不影响通信线程。
- 进入方式：`BucScreen(guide = PageGuideId.X)` 在标题栏 actions 尾部渲染 `GuideButton`；
  点击后通过 `LocalHelpNavigator`（由 `BucApp` 提供）导航到 `help-guide/{pageId}`。
- 双层内容：`HelpTopic.novice` 与 `.professional` 是同一功能的两种表述；`HelpLevel` 的
  选择写入 DataStore，重启后保持。切换只改渲染，不触碰连接、Profile 或调度器。
- 学习中心与搜索：`HelpRepository.search` 在内存里扫描 11 个指南 + 12 门课；
  收藏与课程进度写入 DataStore（`helpFavorites` / `helpCourseProgress`）。
## 3. 关键数据流

### 控制发送

```
摇杆/按键事件
  → GamepadViewModel（屏幕坐标 → 归一化，y 取反；元素事件 CLICK/PRESS/RELEASE/LONG_PRESS/TOGGLE）
  → ControlState（StateFlow<ControlSnapshot>，revision 自增）
  → ControlScheduler.loop（每 periodicIntervalMs 检查 revision / 心跳）
  → CommandMapper.frames(snapshot, seq)（默认映射：一帧控制帧；轴规则可带死区）
  → ProtocolEncoder.encodeFrame / encodeHeartbeat / encodeStop（按 Profile 的 ProtocolMode）
  → DataSender.send(CONTROL)
  → Transport.send（BLE 按 MTU-3 分片；SPP 直接写 socket）
```

绑定命令字的按键直接构造 `ProtocolFrame`，同样经 `ProtocolEncoder` 与 `DataSender(CONTROL)` 发出；
急停同时调用 `ControlState.setEmergencyStop(true)` 与 `ControlScheduler.sendStop()`。

### 接收解析

```
Transport.incomingData
  → DataReceiver（按 Profile 的 ProtocolMode 选择路径）
  → PacketAssembler.feed → List<ProtocolFrame>
  → frames / rawChunks 两条 Flow → 日志（LogStore）与监视页
```

### BLE 连接

```
Scanner 发现 → ConnectionManager.connect(config)
  → BleTransport.connect
      connectGatt
      → onServicesDiscovered
      → queue: requestMtu(247)（超时回退 23）
      → queue: 写 CCCD 开通知
      → CONNECTED
  → DataSender.start / DataReceiver.start / observe(state, errors)
```

BLE 异步操作全部经过 `GattOperationQueue`，一次只有一个未完成的 GATT 请求，
避免 Android 上常见的「并发 GATT 操作被静默丢弃」问题。

## 4. 并发模型

- 所有协程挂在 `AppContainer.applicationScope`（`SupervisorJob + Dispatchers.Default`）。
- `DataSender` 内部一个泵协程消费两个队列，`CONFLATED` Channel 只做唤醒；控制帧永远先于普通帧。
- `ControlScheduler` 一个循环协程，用系统时钟判断心跳，用 revision 判断是否需要发送。
- 每个 Transport 自己的 `scope` 负责读循环与连接任务，`disconnect` 会取消它们。
- Room 与 DataStore 的 IO 在各仓库内部切换 dispatcher，UI 层只收集 Flow。

## 5. 持久化

Room（`buc.db`，version 2，`MIGRATION_1_2` 建后两张表）：

- `device_profile`：整份 `DeviceProfile` 序列化为 JSON 存 `profileJson` 列，带 `schemaVersion`，
  新增字段时用 `ignoreUnknownKeys` 与默认值兼容。
- `console_history`：控制台发送记录（文本、模式、是否发送、设备、时间）。
- `connection_history`：连接结果与失败原因。
- `console_command`（v2）：常用指令库（名称、内容、ASCII/HEX、行尾、自动发送间隔、分类、收藏、备注）。
- `gamepad_layout`（v2）：布局库存整份 `GamepadLayout` JSON。

DataStore（`buc_prefs`）：选中的 Profile ID、上次设备、控制台模式与行尾开关、自动重连开关。

**设计取舍**：Profile 存 JSON 而不是拆成十张表，因为 Profile 是「整体被读写」的配置文档，
拆表会让新增字段频繁迁移；代价是无法按字段索引查询，而本场景不需要。

## 6. 扩展点

- 新 Transport：实现 `BluetoothTransport`，在 `ConnectionManager` 的工厂里加一个分支。
- 新协议：实现 `ProtocolEncoder` 的分支并扩展 `ProtocolMode` 枚举（目前已有二进制 / HEX / ASCII / 自定义帧头）。
- 新指令映射：只需改 `CommandMapping`（JSON 已持久化），`CommandMapper` 已支持 6 种来源与 5 种负载类型。
- 新配置项：加到 `DeviceProfile`（JSON 列，`ignoreUnknownKeys` 向后兼容，注意同步 `sanitized()`）。
- 新页面：在 `Routes` 加路由、`AppViewModelFactory` 加分派、`BucApp` 的 NavHost 注册。

## 7. 已知技术债

1. `ConnectionManager` 目前用 `TransportType` 工厂硬编码分支，可换成注册表。
2. 无 Robolectric / 仪器测试：Room DAO、拖拽与 SAF 文件选择等 UI 交互仅靠编译与人工审查。
3. `BucCard` 等通用组件尚无预览函数（`@Preview`），UI 回归靠编译与人工核对。
4. BLE 写入的「已提交 / 写完成 / 对端已处理」三态只做到前两者（WITHOUT_RESPONSE 超时视为已提交）。
5. 布局编辑器的拖拽坐标未在真机上校准；映射编辑器的命令字输入为自由文本（0–255），未做位域校验。
6. 自动发送与心跳共用同一发送通道，高频指令（间隔 < 20 ms 被夹到 20 ms）在 BLE 上可能受 MTU 分片影响。
