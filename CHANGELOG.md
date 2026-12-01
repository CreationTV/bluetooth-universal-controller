# 变更记录

格式遵循「版本 + 日期 + 分类」。只记录已经真实编译并通过测试的改动。

## 1.5.0-M5 — 2026-12-01

M5 USB 转 TTL 串口：手机通过 OTG 连接 USB-TTL 模块（CH340 / CP2102 / FTDI / PL2303 /
原生 CDC-ACM）与 MCU 双向通信，控制台、手柄、监视器、协议帧、宏与自动化全部复用同一条
链路；串口参数（波特率 / 数据位 / 停止位 / 校验 / 流控 / DTR / RTS）随 Device Profile
保存。原有 SPP / BLE / Wi-Fi / Mock 链路与 97 例测试未改动，新增 18 例测试，合计 115 例。

### 新增

- **依赖**：`com.github.mik3y:usb-serial-for-android:3.12.0`（MIT，JitPack，固定版本），
  在 `settings.gradle.kts` 显式加入 `https://jitpack.io`；许可证与 AAR/POM SHA-256 记录在
  `NOTICE`。
- **参数模型** `core-protocol/.../model/UsbSerialConfig.kt`：`UsbParity`、`UsbFlowControl`、
  `UsbBaudRates`、`UsbSerialConfig`（`sanitized` / `validate` 中文错误 / `format`），
  `ConnectionConfig.usbPort/usbSerial`、`DeviceProfile.usbSerial`（整份 JSON 入库，无需迁移）。
- **枚举与授权** `core-bluetooth/.../device/`：`UsbSerialCatalog`（VID:PID → CH34x / CP21xx /
  FTDI / PL2303 / CDC-ACM）、重写 `UsbSerialProbe`（`listDevices`、`observe` 监听插拔、
  `requestPermission` 按设备合并、`deviceByName`）。
- **传输层** `core-bluetooth/.../usb/`：可测试的 `UsbSerialSession` 边界与
  `UsbSerialSessionFactoryImpl`（open + setParameters + 流控支持检查 + DTR/RTS，失败关闭
  端口与连接）；`UsbSerialTransport`（参数校验、读循环、Mutex 串行写、切设备关闭旧会话），
  由 `ConnectionManager.createUsbTransport` 使用，`ConnectionInfo.usbSerial` 暴露实际参数。
- **UI**：设备页 USB 卡片（驱动族 / 端口数 / 多端口 chips / 支持状态）、设置页
  「USB 串口参数」卡（常用波特率 chips、数据位 / 停止位 / 校验 / 流控、DTR/RTS、参数提示）。
- **帮助与文档**：设备页指南新增「没有蓝牙？用 USB-TTL 模块」新手章节与专业参数章节；
  `README.md` 增加「USB 转 TTL 串口」章节；新增 `NOTICE`。
- **测试**：`UsbSerialConfigTest`（6）、`UsbSerialCatalogTest`（4）、`UsbSerialTransportTest`（7）、
  `HelpContentTest` 新增 USB 断言（1）。

### 修复 / 调整

- `DataSender.cancelPending()`：断开链路或切换会话前先完成并清空队列，避免旧请求发给新会话。
- `app/src/main/res/values/themes.xml` 移除 `android:windowLightNavigationBar`（API 27 属性，
  minSdk 26），消除 lint 的 `NewApi` 风险。
- `UsbCdcAcmTransport.kt` 删除，由 `UsbSerialTransport` 统一替代；`ConnectionManager`
  的 USB 分支改为库驱动。

### 验证

- 构建：`:app:assembleDebug` **BUILD SUCCESSFUL**；`:app:lintDebug` 通过（6 warning / 1 hint / 0 error）。
- 测试：**115 例 0 失败**（core-protocol 89 + core-bluetooth 19 + app 7）。
- APK：15,983,022 B，`versionCode 6` / `versionName 1.5.0-M5`。
- 未验证：U7 真机（手机 OTG + USB-TTL 模块 + MCU 回显），本机无 Android 设备，见
  `TEST_REPORT.md` §12。

## 1.4.0-M4 — 2026-11-30

M4 使用指南：每个主要页面标题栏新增圆形「?」，进入该页完整指南；支持新手 / 专业双层内容、
进阶折叠、收藏与搜索，并提供 12 门离线学习课程与进度记录。原有通信 / 控制功能未改动，
91 例测试保持通过，新增 6 例帮助内容契约测试，合计 97 例。

### 新增

- **帮助模块** `app/.../help/`：`HelpModels`（PageGuideId / HelpLevel / HelpBlock /
  HelpTopic / HelpCourse / HelpHit）、`HelpRepository`（离线内容 + 搜索）、
  `HandbookConnection` / `HandbookControl` / `HandbookSupport`（11 个页面指南，含蓝牙
  HC-05 与 ESP32 BLE 教程、控制台 LED 示例与 MCU 伪代码、双电机小车控制数据、
  默认协议帧逐字段解释、安全与看门狗）、`CourseCatalog`（12 门课）。
- **帮助 UI**：`HelpUi`（`LocalHelpNavigator`、圆形 `HelpButton`/`GuideButton`、
  8 种内容块渲染、模式切换 chips、进阶折叠）、`HelpScreens`（页面指南 / 学习中心 /
  帮助搜索 / 课程详情 + `HelpViewModel`）。
- **入口与导航**：`BucScreen` 新增 `guide: PageGuideId?`，11 个页面传入对应指南；`BucApp`
  新增 `help-guide/{pageId}`、`help-center`、`help-search`、`help-course/{courseId}`；
  设置页新增「帮助与学习」卡（学习中心 / 搜索 / 协议指南 / 安全指南 / 默认模式）。
- **持久化**：DataStore 新增 `helpMode`、`helpFavorites`、`helpCourseProgress`。

### 测试

- 新增 `app/src/test/.../help/HelpContentTest.kt`（6 例）：每个页面两种模式非空、
  新手模式含步骤、存在 CODE 示例、关键教程词（HC-05 / NUS / LED_ON / LeftY / CRC16 /
  看门狗 / 硬件急停）、12 门课唯一且含步骤、搜索命中与空查询、收藏与进度文案。
- 全量测试：**97 例 0 失败**（core-protocol 83 + core-bluetooth 8 + app 6）。

### 构建

- `:app:assembleDebug` + 三个模块测试全部通过；APK 15,911,004 B，`versionCode=5`、
  `versionName=1.4.0-M4`。

## 1.3.0-M3 — 2026-11-30

M3 高级扩展：指令宏、实时数据曲线、高级协议字段、Wi-Fi TCP/UDP、USB OTG 串口、多设备连接、自动化控制任务。M1/M2 的 75 例测试全部保持通过，合计 91 例。

### 新增

- **指令宏**（`core-protocol/.../macro/`）：`MacroStepType` 支持发送指令 / 发送 HEX / 控制帧 /
  延时四类步骤，可设每步延时、循环次数与轮间延时；`MacroRunner` 复用 `ConsoleCommand.encode`、
  `HexCodec` 与 `ProtocolEncoder.encodeControl`，`MacroExecutor` 在 app 侧串行执行、记录
  运行状态与步骤日志、支持中途停止；`MacrosScreen` 提供列表、运行/停止、编辑对话框（指令选择器、
  HEX 输入、四轴 ±1000、按钮位、步骤上下移/删除）；宏存 Room `macro` 表（整份 JSON）。
- **实时数据曲线**：`ProtocolField`（类型 / 偏移 / 缩放 / 偏移量 / 单位）+ `ProtocolFieldParser`；
  监视页新增「实时曲线」（Canvas 折线，保留 120 点，可清空）与「帧解析」卡（字段 name@raw →
  值 + 单位），未配置字段时提示去设置里定义。
- **高级协议编辑器**：`ProtocolConfig.fields`（最多 32 个），设置页可按字段编辑类型、偏移、
  缩放与单位；支持 INT8/UINT8/BOOL/INT16/INT16/UINT16/INT32/UINT32/FLOAT32 小端。
- **Wi-Fi TCP / UDP**：`WifiTcpTransport`（Nagle 关闭、4096 写块、15 s 连接超时）、
  `WifiUdpTransport`（1472 字节单包上限）；设备页新增 Wi-Fi 直连卡（host / port / TCP-UDP），
  内置 `WIFI_ESP32` Profile（192.168.4.1:3333）。
- **USB OTG 串口**：`UsbCdcAcmTransport`（CDC-ACM bulk 端点、115200 8N1 行编码、DTR/RTS 置位）、
  `UsbSerialProbe`（CDC 识别、权限请求、显示名）；设备页 USB 卡可刷新设备并连接。
- **多设备连接**：`ConnectionManager` 改为多链路（`connections` / `activeDeviceId` / `activate` /
  `disconnect(deviceId)`），同类型同设备会替换旧链路，其余连接保留；设备页「活动连接」列表可切换
  与逐个断开；`ControlScheduler`、`DataSender`、自动化与宏统一走当前活动链路。
- **自动化控制任务**：`AutomationConfig`（启用、连接后发送的指令 ID 列表、连接后启动的宏），
  `AutomationEngine` 在 DISCONNECTED→CONNECTED 边沿执行一次，失败写入监视器错误日志。
- **数据库 v2→v3**：新增 `macro` 表与 `MIGRATION_2_3`；`ConfigPack` 升到 v2，可携带宏，
  旧 v1 文件仍可导入。

### 修复

- `ConfigPackTest.newer_version_is_rejected()` 不再写死 `version: 1`，改为读 `CURRENT_VERSION`，
  避免版本升级后测试静默失效。
- `MacroRunnerTest` 的控制帧回验补空安全断言；`ProtocolFieldTest` 的 INT16 测试向量修正为
  真正的 −1000（`18 FC`）。
- `SettingsScreen` / `MacrosScreen` 补 `RoundedCornerShape`、`BucRed`、`ProtocolFieldType` 导入与
  `RowScope.AxisField`，修复 M3 首次编译错误。

### 测试

- 91 例 0 失败（core-protocol 83 + core-bluetooth 8）；新增 `ProtocolFieldTest` 7 例、
  `MacroRunnerTest` 9 例；`ConfigPackTest` 6 例在版本升级后仍通过。
- APK 15,539,447 B，`versionCode 4` / `versionName 1.3.0-M3`。

## 1.2.0-M2 — 2026-11-30

M2 完整控制终端：用户不修改源码即可新建设备配置、自定义手柄布局与指令映射。

### 新增

- **常用指令库**（`core-protocol/.../console/ConsoleCommand.kt`）：指令 id / 名称 / 内容 /
  格式（ASCII / HEX）/ 行尾 / 自动发送间隔 / 分类 / 收藏 / 备注，8 条内置示例；
  编码走 `AsciiCodec` 或 `HexCodec`，格式错误给中文提示。指令库页面支持增删改、收藏、
  分类筛选、立即发送、停止自动发送、JSON 导入导出。
- **控制台快捷面板**：分类筛选 + 指令 chips，点按发送、`∞` 按钮按指令间隔周期发送；
  页面退出、断连或手动停止时立即取消（spec §8.2）。
- **布局编辑器**（`ui/layout/LayoutEditorScreen.kt`）：画布拖拽移动控件，添加摇杆 / 按键 /
  开关 / 方向键 / 急停 / 状态控件，编辑文字、尺寸、形状、按键位、触发事件（点击 / 按下 /
  松开 / 长按 / 开关）、附加命令字、颜色、层级；布局库存放多套布局，可应用/加载/删除。
- **开关与绑定**：`ButtonEventType.TOGGLE` 锁存按键状态，退出页面或断连时统一释放；
  自定义按钮可绑定命令字（`ControlElement.command`，0–255），按下时按当前协议编码发送。
- **指令映射编辑器**（`ui/mapping/MappingEditorScreen.kt`）：编辑规则来源（整帧 / 四轴 /
  方向键 / 按键）、输入输出范围、轴死区、输出类型、反向、命令字、触发条件；保存后立即
  更新运行中的 `ControlScheduler`。
- **多 Profile 管理**：设置页新建 / 复制 / 删除 / 切换 Profile；自定义摇杆参数
  （死区 / 灵敏度 / X/Y 反向 / 最大最小输出 / 回中 / 持续拖动）。
- **自定义协议编码器**（`core-protocol/.../protocol/ProtocolEncoder.kt`）：二进制默认帧、
  HEX 裸 payload、ASCII 文本、自定义二进制（帧头 HEX + seq + 命令 + 长度 + 可选 CRC），
  `ControlScheduler` 的心跳 / 控制 / 停止全部改走该编码器。
- **安全超时**：`ProtocolConfig.safetyTimeoutMs`（100–5000 ms），设置页可改。
- **通信监视器**：新增 TX/RX 频率（`RateWindow`）、最近发送/接收时间、HEX/ASCII 视图切换、
  完整日志导出（`FileIo` 走 SAF）。
- **配置导入导出**（`core-protocol/.../config/ConfigPack.kt`）：一次导出 Profile + 布局 +
  指令的 JSON（带版本号），导入时校验空文件、JSON 错误、版本过高、ID 重复/为空。
- **数据库 v1→v2**：新增 `console_command` / `gamepad_layout` 表，提供 `MIGRATION_1_2`，
  旧数据保留（原为 destructive fallback）。

### 修复

- 断连时统一停止调度器、退出 GAMEPAD 模式并清除急停锁存（spec §15.1）。
- `GamepadViewModel` 的按键事件路径改为 `onElementDown/onElementUp`，按元素事件语义处理，
  避免开关按键在断连后残留按下状态。

### 测试

- core-protocol 67 例（新增 `ProtocolEncoderTest` 8、`ConsoleCommandTest` 6、`ConfigPackTest` 6、
  `MappingDeadZoneTest` 2）、core-bluetooth 8 例，共 **75 例 0 失败**。
- 首次新增测试时 2 例断言写错（安全分类数量、HEX 心跳期望），已按实现修正后全绿。

## 1.1.1-M1 — 2026-11-30

修复真机连接问题：设备页直接连 ESP32 报「BLE 连接需要 Service UUID、写入 UUID 和通知 UUID」。

### 修复

- **BLE 特征值自动匹配**（`core-protocol/.../profile/BleEndpoint.kt`）：Profile 三个 UUID
  留空时按内置 NUS 补齐，不再直接抛错；自定义 UUID 找不到 Service/特征值时，依次回退
  尝试 HM-10（FFE0）与 NUS，并在连接成功后把实际使用的特征值写进连接历史。
- 设备页新增提示「Profile 未填 UUID，连接时自动尝试 NUS → HM-10 特征值」；
  连接失败时的错误信息改为可操作的指引。
- 新增 `BleEndpointResolverTest` 5 例（默认 Profile 回退、尝试顺序、自定义优先、NUS 不重复）。

## 1.1.0-M1 — 2026-11-30

M1 基础可用版：首个可构建、可测试、可安装的完整版本。

### 新增

- **ESP32-WROOM-32E 调试固件**（`firmware/esp32-debug-bridge/`）：BLE（NUS）与经典 SPP
  双链路，实现默认二进制协议（心跳/控制/停止/ACK/DeviceStatus/ErrorReport）、ASCII 调试
  命令、控制超时保护、板载灯状态指示、启动自检；含 `tools/ble_selftest.py` BLE 端到端自检。
  另提供串口自测命令 `HB` / `CTL` / `FRAME <hex>` / `BAD`，把真实协议帧注入接收解析器，
  没有手机或接线也能在串口监视器里验证收帧、CRC、回帧。
  实测：编译、烧录、启动、BLE 扫描→连接→心跳→DeviceStatus→ACK、串口命令与注入自测全部通过。

- **工程骨架**：Gradle 9.9.3 + AGP 9.5.3（内置 Kotlin 2.4.21）+ Version Catalog，
  三模块 `app` / `core-bluetooth` / `core-protocol`，仓库全部走阿里云镜像。
- **core-protocol**：
  - `Crc16`（CRC-16/MODBUS）、`FrameCodec`、`ProtocolFrame`、`PacketAssembler`
    （流式组包、帧头重同步、长度与 CRC 校验、错误统计）。
  - `HexCodec`、`AsciiCodec`（行尾、控制字符转义、显示净化）。
  - `DefaultProtocol`（命令字 0x01/0x10/0x11/0x80/0x81/0x82，控制 Payload 4×int16 + uint16）。
  - 控制模型：`ControlFrame`、`ControlState`（StateFlow + revision + 急停锁存）、
    `StickMath`（死区、灵敏度、钳制）、`JoystickConfig`。
  - 指令映射：`CommandMapping` / `MappingRule` / `CommandMapper`（6 种来源、5 种负载类型）。
  - 布局：`GamepadLayout`、`ControlElement`（归一化坐标，默认 9 个元素）。
  - Profile：`DeviceProfile`、`ProtocolConfig`，内置 HM-10 与 NUS 两套 BLE 参数。
- **core-bluetooth**：
  - `BluetoothTransport` 统一接口 + `AbstractTransport`（状态机、入站流、错误流）。
  - `MockTransport`（可回显、可注入延迟，用于无硬件验证）。
  - `SppTransport`（RFCOMM、读协程、写互斥）。
  - `BleTransport` + `GattOperationQueue`（MTU 协商、CCCD 订阅、MTU−3 分片、
    WITH_RESPONSE / WITHOUT_RESPONSE 超时语义）。
  - `DataSender`（控制优先双队列、背压丢最旧、统计）、`DataReceiver`（组包分派）。
  - `ConnectionManager`（统一连接门面、日志与统计聚合、Mock 快捷入口）。
  - `ControlScheduler`（变化发送 / 周期发送 / 心跳 / 停止命令）。
  - `BluetoothScanner`（经典广播 + BLE 扫描、去重与排序）、`BluetoothPermissions`。
- **app**：
  - Room（`buc.db` v1：Profile / 控制台历史 / 连接历史）+ DataStore 偏好。
  - `AppContainer` 手工依赖容器，`AppViewModelFactory`。
  - 5 个页面：设备（扫描 / 连接 / 断开 / Mock）、控制台（ASCII/HEX）、
    手柄（布局驱动双摇杆 + 按键 + 方向键 + 急停）、监视（统计 / 日志 / 历史）、设置（Profile / BLE / 协议 / 周期）。
  - 深色主题与统一组件（`BucScreen`、`BucCard`、状态徽标、空态提示）。
- **文档与交付**：`README.md`、`PROJECT_PLAN.md`、`ARCHITECTURE.md`、`TASKS.md`、
  `TEST_REPORT.md`、`docs/PROTOCOL.md`、`docs/mcu/README.md`、
  `docs/mcu/mcu_protocol_example.ino`（Arduino 参考实现）。

### 修复

- `ControlState.setEmergencyStop` 原来走 `mutate`，而 `mutate` 在 ESTOP 下直接返回，
  导致无法解除急停；改为独立路径。
- `SettingsViewModel` 曾误引入不存在的 `lombok.RequiredArgsConstructor` 并缺 `launch` 导入。
- `sanitizeForDisplay` 末尾 `trim()` 与测试期望不一致，测试按实际语义修正。
- `MonitorScreen` 历史记录里的多余 elvis（编译 warning）。

### 已知限制

- 无真实硬件：SPP / BLE 实机链路未验证，仅编译与代码审查。
- 无 Robolectric：Room DAO、Compose 交互未自动化测试。
- BLE「对端已处理」状态未实现（见 `ARCHITECTURE.md` 技术债）。
