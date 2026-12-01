# 蓝牙通用控制终端（Bluetooth Universal Controller）

[![Release](https://img.shields.io/badge/release-1.5.0--M5-22D3EE)](https://github.com/CreationTV/bluetooth-universal-controller/releases)
[![License: GPL-3.0](https://img.shields.io/badge/license-GPL--3.0-blue)](LICENSE)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.4.21-7F52FF)](https://kotlinlang.org)

> 仓库：<https://github.com/CreationTV/bluetooth-universal-controller> ｜ 安装包见 [Releases](https://github.com/CreationTV/bluetooth-universal-controller/releases)

Android 端蓝牙通用控制终端：一套统一通信层同时支持 **经典蓝牙 SPP** 与 **BLE GATT**，
在其上提供串口控制台、双摇杆虚拟手柄、指令映射、协议配置与通信监视。

当前版本：**1.5.0-M5（M5 USB 转 TTL：任意 USB 串口芯片（CH340 / CP2102 / FTDI / PL2303 / CDC-ACM）都能当串口用，串口参数随 Profile 保存）**。

> 获取源码：`git clone https://github.com/CreationTV/bluetooth-universal-controller.git`（构建依赖与命令见下文「快速开始」）。
>
> 本项目严格按 `User Prompt/prompt.md`（V1.1）实现。M1 已完成真实编译、单元测试与
> APK 构建；未连接真实硬件，BLE/SPP 的实机链路属于「未验证项」，见
> [TEST_REPORT.md](TEST_REPORT.md)。


> **English summary**: An Android Bluetooth universal controller (Kotlin, Jetpack Compose,
> MVVM + Clean Architecture). One transport abstraction covers Classic SPP, BLE GATT, Mock,
> plus Wi-Fi TCP/UDP and USB serial (CH340 / CP2102 / FTDI / PL2303 / CDC-ACM), on top of which the app provides a serial console,
> a dual-stick virtual gamepad with a drag-and-drop layout editor, command mapping,
> a configurable binary protocol (`AA 55` header, CRC-16/MODBUS), a traffic monitor,
> macro automation and an in-app manual with novice / pro modes. A matching ESP32
> debugging firmware lives in `firmware/`. Licensed under GPL-3.0.

## 功能一览（M1 + M2）

| 能力 | 状态 |
| --- | --- |
| 统一 `BluetoothTransport` 抽象（SPP / BLE / Mock） | 已实现 |
| BLE 操作队列、MTU 协商、按 `MTU-3` 分片、通知订阅、特征值自动匹配（NUS → HM-10） | 已实现（实机未验证） |
| SPP RFCOMM 连接、读协程、写串行化 | 已实现（实机未验证） |
| 默认二进制协议帧（`AA 55` + CRC-16/MODBUS）编解码与流式组包 | 已实现 + 单测 |
| ASCII / HEX 串口控制台 | 已实现 |
| 常用指令库（分类 / 收藏 / 自动发送 / JSON 导入导出） | M2 已实现 |
| 双摇杆 + 按键 / 开关 / 方向键 / 急停 / 状态控件虚拟手柄（布局驱动渲染） | 已实现 |
| 手柄布局编辑器（拖拽、尺寸、颜色、事件、绑定命令字、多布局库） | M2 已实现 |
| 控制状态模型、指令映射（含死区与输出类型）、周期发送（默认 30 Hz）、心跳、急停 | 已实现 + 单测 |
| 指令映射编辑器（来源 / 范围 / 死区 / 输出类型 / 触发条件） | M2 已实现 |
| 通信监视器（收发计数、频率、最近收发时间、HEX/ASCII、导出） | M2 已实现 |
| 多 Device Profile（新建 / 复制 / 删除 / 切换）与配置导入导出 | M2 已实现 |
| 协议自定义（二进制 / HEX / ASCII / 自定义帧头 + 可选 CRC） | M2 已实现 + 单测 |
| 数据库 v1→v2 迁移（旧配置保留） | M2 已实现 |
| 指令宏、实时曲线、Wi-Fi/USB、多设备、自动化 | M3 已完成（`1.3.0-M3`） |
| 全页面内嵌使用指南（标题栏「?」）、新手 / 专业双层内容、学习中心 12 门课、帮助搜索与收藏 | M4 已完成（`1.4.0-M4`） |
| USB 转 TTL 串口（OTG）：CH340 / CP2102 / FTDI / PL2303 / CDC-ACM，参数随 Profile（波特率 / 数据位 / 停止位 / 校验 / 流控 / DTR-RTS） | M5 已完成（`1.5.0-M5`） |

## 使用指南（M4）

每个主要页面的右上角都有一个圆形「?」按钮，点击进入该页的完整图文指南；指南支持
**新手模式 / 专业模式**切换，进阶内容默认折叠。设置页的「帮助与学习」可进入
**学习中心**（12 门由浅入深、离线可读的单片机与蓝牙课程，记录学习进度）和**帮助搜索**。
指南内容全部编译进 APK，不联网、不影响蓝牙通信与手柄实时响应。


## 目录结构

```
.
├── app/                    # Compose UI、ViewModel、DataStore/Room 数据层、DI 容器
├── core-protocol/          # 纯 Kotlin：帧编解码、CRC、组包、控制模型、映射、Profile
├── core-bluetooth/         # Android 库：SPP / BLE / Mock Transport、发送接收、调度
├── firmware/               # ESP32-WROOM-32E 调试固件（双链路 + 协议实现 + BLE 自检脚本）
├── docs/                   # 协议文档与 MCU 示例
├── User Prompt/            # 需求输入（prompt.md）
├── PROJECT_PLAN.md         # 里程碑与范围
├── ARCHITECTURE.md         # 架构、模块职责、关键数据流
├── TASKS.md                # 任务看板
├── CHANGELOG.md            # 变更记录
└── TEST_REPORT.md          # 测试与验收报告
```

依赖方向严格单向：`app → core-bluetooth → core-protocol`，`core-protocol` 不依赖任何 Android API。

## 构建

本机工具链放在工作区之外，构建前需设置环境变量：

```bash
export JAVA_HOME='D:\WorkSpace\Android development toolchain\jdk21'
export ANDROID_HOME='D:\WorkSpace\Android development toolchain\android-sdk'
TC='D:\WorkSpace\Android development toolchain'
```

```bash
# 调试 APK
"$TC/gradle-9.9.3/bin/gradle.bat" :app:assembleDebug

# 单元测试
"$TC/gradle-9.9.3/bin/gradle.bat" :core-protocol:test :core-bluetooth:testDebugUnitTest

# 全部一起（含 lint 可另加 :app:lintDebug）
"$TC/gradle-9.9.3/bin/gradle.bat" :app:assembleDebug :core-protocol:test :core-bluetooth:testDebugUnitTest
```

产物：`app/build/outputs/apk/debug/app-debug.apk`。

### 版本矩阵

AGP 9.5.3（内置 Kotlin 2.4.21）· Gradle 9.9.3 · JDK 21 · compileSdk 37.2 / minSdk 26 /
targetSdk 37 · Compose BOM 2026.11.01 · Room 2.8.5（KSP 2.3.14）· DataStore 1.3.0 ·
Kotlin Serialization 1.13.0。

仓库必须走内网可达的镜像（Maven Central 在本机不可达）：`maven.aliyun.com/repository/{google,public,gradle-plugin}`。
构建细节与已知坑点见工具链目录下的 `AGP9-BUILD-RECIPE.md`。

## 使用流程

1. **设备**页扫描（经典 + BLE）或直接「Mock 连接」。
2. 选中 Profile（默认 / HM-10 / NUS）后连接设备。
3. **控制台**发送 ASCII 或 HEX 命令；**手柄**页进入后开始周期发送控制帧，按「急停」立即下发停止命令。
4. **监视**页看收发计数、CRC 错误与连接历史；**设置**页改 BLE UUID、协议模式与发送周期。

## ESP32 调试固件

`firmware/esp32-debug-bridge/` 是配套的 ESP32-WROOM-32E 固件，一块板同时开 **BLE（NUS）**
与 **经典 SPP**，实现本文档的默认二进制协议 + 一套 ASCII 调试命令，用来在没有真实设备时
把 App 的扫描、连接、控制发送、心跳、急停与监视器全部跑通：

- BLE 广播名 `BUC-ESP32`，NUS UUID 与 App 内置「BLE NUS」Profile 完全一致；
- 控制帧驱动 GPIO25/26 两路 PWM，停止命令清零并锁存，800 ms 无控制帧自动清零；
- 支持 `PING` / `STAT` / `OUT` / `STREAM` / `SAFETY` / `STOP` / `RELEASE` 等文本命令；
- 已实测：编译烧录、启动自检、BLE 端到端（扫描→连接→心跳→DeviceStatus→ACK）、串口命令。

构建烧录与自检脚本见 [firmware/esp32-debug-bridge/README.md](firmware/esp32-debug-bridge/README.md)。

## USB 转 TTL 串口（M5）

手机没有蓝牙也能连：用 OTG 线把 USB 转 TTL 模块接到手机，模块的 TX/RX/GND 接到 MCU，
在「设备」页的 **USB 串口（OTG）** 卡片里选择设备并连接即可，控制台/手柄/监视器/协议
全部复用同一条链路。

- 支持的芯片：CH340/CH341、CP2102/CP2104、FTDI FT232、PL2303，以及原生 CDC-ACM；
- 串口参数（波特率 50–3000000、数据位 5–8、停止位 1/2、校验、流控、DTR/RTS）在
  「设置 → USB 串口参数」里随 Profile 保存，默认 115200 8N1；
- 参数不合法时连接前就会给出中文原因；已连接链路的参数固定，改设置后需断开重连；
- 接线：模块 TX → MCU RX、模块 RX → MCU TX、GND ↔ GND；3.3V MCU 请切到 3.3V 电平，
  不要同时用 USB 与外部电源给同一块板供电。

依赖 `com.github.mik3y:usb-serial-for-android:3.12.0`（MIT，JitPack 固定版本），
许可证与校验和见 [NOTICE](NOTICE)。

## 文档

- 协议帧格式与命令字：[docs/PROTOCOL.md](docs/PROTOCOL.md)
- MCU 端参考实现（Arduino）：[docs/mcu/README.md](docs/mcu/README.md)
- 架构说明：[ARCHITECTURE.md](ARCHITECTURE.md)
- 测试与验收：[TEST_REPORT.md](TEST_REPORT.md)

## 许可证

本项目使用 **GNU General Public License v3.0** 发布，完整条款见 [LICENSE](LICENSE)。
你可以自由使用、修改与分发本项目，但分发修改版时必须同样以 GPL-3.0 开源，
并且不提供任何担保。

## 安装包

每个里程碑的调试 APK 附在 GitHub Releases 中（仓库不提交二进制）：
`buc-1.4.0-M4-debug.apk` 等，下载后直接安装即可（Android 8.0+）。

