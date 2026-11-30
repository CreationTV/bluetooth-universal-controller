package com.buc.app.help

/** Guides for monitor, settings, protocol design and safety. */
internal object HandbookSupport {

    val monitor = HelpTopic(
        page = PageGuideId.MONITOR,
        summary = "看清每一字节的收发、速率、错误和解析结果，是排查「为什么没反应」的第一站。",
        novice = listOf(
            sec(
                "1. 本页面是做什么的",
                para(
                    "监视器像一台「数据行车记录仪」：记录 APP 发出去的（TX）和收到的（RX）每一条数据，以及发送/接收的字节数和频率。",
                    "当设备没反应时，先来这里确认「数据到底发出去了没有」。",
                ),
                tip("像快递物流：先看包裹有没有揽收（TX），再看对方有没有签收并回信（RX）。"),
            ),
            sec(
                "2. 使用前需要准备什么",
                bullets(
                    "已连接设备（否则没有数据可看）。",
                    "知道大概会看到什么：文本、十六进制，或带帧头的二进制包。",
                ),
            ),
            sec(
                "3. 页面上的词和按钮是什么意思",
                glossary(
                    "常用词",
                    "TX / RX" to "TX 是 APP 发出去的数据，RX 是从设备收到的数据。",
                    "包数 / 字节数" to "发送与接收了多少条、多少个字节。",
                    "频率" to "最近一秒内的收发速率，用来判断是否在持续发送。",
                    "连接时长" to "本次连接持续了多久。",
                    "失败数" to "发送失败次数。",
                    "CRC 错误" to "收到的二进制帧校验不通过，通常是噪声、错位或协议不一致。",
                    "HEX / ASCII 视图" to "同一份数据用十六进制或文本显示；切换只影响显示。",
                    "实时曲线" to "把帧里第一个字段的数值画成折线，看变化趋势。",
                    "帧解析" to "按设置里定义的字段，从二进制帧里取出数值并显示单位。",
                    "导出" to "把当前日志存成文本文件，方便发给别人分析。",
                ),
            ),
            sec(
                "4. 第一次排查怎么做",
                steps(
                    null,
                    "连接设备，进入监视页。",
                    "到控制台发一条 PING，回到监视页。",
                    "确认 TX 出现且字节数与预期一致。",
                    "如果设备应回包，检查 RX 是否出现。",
                    "如果 RX 是乱码，切换 HEX 视图判断是协议不匹配还是编码问题。",
                ),
            ),
            sec(
                "5. 完整示例：发出去但没动作",
                para("现象：控制台发 LED 1，监视页有 TX：4C 45 44 20 31 0A，但灯不亮。"),
                steps(
                    null,
                    "确认 TX 的字节是 ASCII 的「LED 1 换行」——说明 APP 发送正常。",
                    "把手机接到设备的串口监视器，看 MCU 是否收到同样的字节。",
                    "若 MCU 收到但无动作，问题在固件解析逻辑。",
                    "若 MCU 没收到，检查蓝牙模块与 MCU 之间的 TX/RX 接线和波特率。",
                ),
                warning(
                    "发送成功 ≠ 对方执行成功。APP 只能证明数据交给了蓝牙/网络栈。",
                ),
            ),
            sec(
                "6. 常见问题与排查",
                glossary(
                    "现象 → 先查什么",
                    "没有 TX" to "是否已连接；是否点了发送；发送是否被队列拒绝（失败数）。",
                    "TX 有，RX 没有" to "固件是否回包；模块 RX 线是否接到 MCU TX。",
                    "RX 乱码" to "波特率、ASCII/HEX 视图、是否把二进制当文本显示。",
                    "CRC 错误持续增加" to "帧头/长度/CRC 定义不一致，或字节流被拆错位。",
                    "曲线不动" to "设置里是否定义了协议字段；帧是否真的被解析（看解码帧数）。",
                ),
            ),
            secAdvanced(
                "7. 进阶知识", para(
                    "监视器同时提供原始字节日志与解析结果：前者用于确认链路，后者用于确认业务字段。日志有上限（400 条）以免占用过多内存。",
                ),
            ),
        ),
        professional = listOf(
            sec(
                "1. 统计字段",
                bullets(
                    "CommunicationStats：packetsSent/Received、bytesSent/Received、framesDecoded、crcErrors、sendFailures、lastError、connectedSinceMs、lastSendAtMs/lastReceiveAtMs、txRatePerSec/rxRatePerSec。",
                    "DataReceiver 统计 bytesReceived/chunksReceived/framesDecoded/crcErrors/droppedBytes/lastFrameAtMs。",
                    "RateWindow 1 s 窗口、最多 512 事件，resetStats() 清空。",
                ),
            ),
            sec(
                "2. 渲染与视图",
                bullets(
                    "TX 用 HexCodec.formatCompact；RX 按当前视图 HEX/ASCII；INFO/ERROR 原样显示。",
                    "帧解析卡片按 Profile.protocol.fields（ProtocolFieldType + offset + scale/bias）解析，越界字段跳过。",
                    "曲线取首个有限字段值，缺省用首字节 & 0xFF，保留 120 点。",
                ),
            ),
            sec(
                "3. 导出格式",
                code(
                    "文本导出（节选）",
                    "# BUC Monitor Export",
                    "profile: ESP32 BLE robot",
                    "stats: tx=120 rx=118 frames=118 crc=0 fail=0",
                    "12:30:01.204  TX  4C 45 44 20 31 0A   |  LED 1.",
                ),
            ),
            sec(
                "4. 排查优先级",
                bullets(
                    "先确认链路（TX 出现、RX 是否到来），再看协议（CRC/长度），最后看业务（字段值是否合理）。",
                    "发送失败优先看 lastError 与 transport 类型（BLE 写入超时、TCP 未连接、USB 无权限）。",
                ),
            ),
        ),
    )

    val settings = HelpTopic(
        page = PageGuideId.SETTINGS,
        summary = "一台设备保存一份配置（Profile）：连接参数、协议、摇杆手感、布局和映射都在这里。",
        novice = listOf(
            sec(
                "1. 本页面是做什么的",
                para(
                    "设备配置页是「一台设备的档案袋」。你可以给小车存一套配置、给机械臂存另一套，切换配置就切换了连接参数、协议和操作方式。",
                    "新建、复制、删除、导入导出都在这里完成。",
                ),
                tip("像给不同的游戏存不同的档：换游戏就换存档，互不干扰。"),
            ),
            sec(
                "2. 使用前需要准备什么",
                bullets(
                    "开发板的连接信息：蓝牙名称/地址，或 Wi-Fi IP 与端口，或 USB 设备。",
                    "固件使用的协议（默认二进制帧、ASCII、HEX 或自定义）。",
                    "（可选）BLE 的服务与写入/通知 UUID。",
                ),
            ),
            sec(
                "3. 页面上的词和按钮是什么意思",
                glossary(
                    "常用词",
                    "设备配置（Profile）" to "一台设备的一整套参数，名字由你起。",
                    "传输方式" to "经典蓝牙、BLE、Wi-Fi TCP/UDP、USB 串口、Mock（模拟，不连真设备）。",
                    "协议模式" to "数据怎么封装：默认二进制帧、ASCII 文本、纯 HEX、自定义帧头。",
                    "周期发送" to "手柄多久发一包控制帧（毫秒）。",
                    "心跳间隔" to "多久发一次心跳告诉设备「我还活着」（毫秒，0 关闭）。",
                    "安全超时" to "设备多久没收到控制帧就应停车（毫秒），需要固件配合。",
                    "仅变化发送" to "只有摇杆/按键变化时才发，减少流量。",
                    "摇杆参数" to "死区、灵敏度、反向、最大输出、回中等手感设置。",
                    "自动化" to "连接成功后自动发送哪些指令、启动哪个宏。",
                    "导入 / 导出" to "把配置存成 JSON 文件或从文件恢复。",
                ),
            ),
            sec(
                "4. 第一次保存配置怎么做",
                steps(
                    null,
                    "进入设置页，点“新建”，输入名字（例如“小车”）。",
                    "传输方式选 BLE，填写服务与特征值 UUID（不知道就选 NUS 预设）。",
                    "协议保持默认二进制帧；周期 33 ms，心跳 5000 ms，安全超时 400 ms。",
                    "按喜好调死区与灵敏度。",
                    "点“保存”，然后到设备页选择这套配置进行连接。",
                ),
            ),
            sec(
                "5. 完整示例：两套配置",
                code(
                    "配置 A：HC-05 小车",
                    "传输：经典蓝牙（SPP）   协议：ASCII   行尾：LF",
                    "指令：FWD / BACK / LEFT / RIGHT / STOP",
                    "",
                    "配置 B：ESP32 BLE 机器人",
                    "传输：BLE（NUS）        协议：默认二进制帧",
                    "周期：33 ms   心跳：5000 ms   安全超时：400 ms",
                    "布局：双摇杆 + 急停   映射：默认控制帧",
                ),
                warning("切换配置不会自动连接；配置里的 UUID 与协议必须和固件一致，否则连上也无法通信。"),
            ),
            sec(
                "6. 常见问题与排查",
                glossary(
                    "现象 → 先查什么",
                    "保存后连接仍用旧参数" to "确认在设备页选中了这套配置（列表里会标出使用中）。",
                    "BLE 连不上" to "UUID 是否填对；先试 NUS 预设；设备是否已被占用。",
                    "导入失败" to "文件是否为 ConfigPack JSON、版本是否过高、id 是否重复。",
                    "改完摇杆没变化" to "保存后重新进入手柄页；死区/灵敏度只影响新的输入。",
                ),
            ),
            secAdvanced(
                "7. 进阶知识", para(
                    "配置会随控制台指令、布局、指令映射、宏一起导出；导入时可选择合并或替换。数据库升级会保留既有数据（迁移脚本）。",
                ),
            ),
        ),
        professional = listOf(
            sec(
                "1. Profile 结构",
                bullets(
                    "DeviceProfile：id/name/transportType/三个 UUID/writeType/host/port/protocol/joystick/layout/mapping/automation/schemaVersion/updatedAtMs。",
                    "ProtocolConfig：mode、asciiLineEnding、hexSeparator、customHeaderHex、customIncludeCrc、periodicIntervalMs(20..1000)、heartbeatIntervalMs(0..60000)、safetyTimeoutMs(100..5000)、changeOnlySending、stopOnDisconnect、fields(≤32)。",
                    "内置预设：DEFAULT（Mock）、BLE_HM10（FFE0/FFE1）、BLE_NUS、WIFI_ESP32（192.168.4.1:3333）。",
                ),
            ),
            sec(
                "2. 校验与持久化",
                bullets(
                    "保存前 sanitized()：截断字符串、夹紧数值、去重、限制字段数量。",
                    "存于 device_profile 表（profileJson 整份 JSON + updatedAtMs）；首次启动 ensureSeeded() 写入三条预设。",
                    "删除当前配置会回退到 DEFAULT 并更新 preferences.selectedProfileId。",
                ),
            ),
            sec(
                "3. 导入导出",
                para(
                    "ConfigPack v2（version/exportedAtMs/profiles/layouts/commands/macros）；decode 校验空文件、JSON 错误、版本过高、重复 id；import 逐条 save/importAll，成功后重读活动配置。",
                ),
            ),
            sec(
                "4. 迁移历史",
                bullets(
                    "v1：device_profile/console_history/connection_history。",
                    "v2：+console_command +gamepad_layout（MIGRATION_1_2）。",
                    "v3：+macro（MIGRATION_2_3）。",
                ),
            ),
        ),
    )

    val protocol = HelpTopic(
        page = PageGuideId.PROTOCOL,
        summary = "数据帧怎么拼、怎么校验、怎么拆包——让两边说同一种语言。",
        novice = listOf(
            sec(
                "1. 本页面是做什么的",
                para(
                    "协议就是「双方约定的说话格式」。没有协议，发出去的就是一串孤零零的字节，对方不知道哪里是开头、哪里是结尾、要不要相信。",
                    "本页解释本 APP 的默认帧，以及 ASCII / HEX / 自定义三种简化模式。",
                ),
                tip("像寄快递：帧头是收件人，命令字是物品类型，长度是包裹大小，校验码是封条。"),
            ),
            sec(
                "2. 使用前需要准备什么",
                bullets(
                    "决定用哪种协议：默认二进制帧（推荐）、ASCII（最简单）、HEX（只发原始字节）。",
                    "如果两端都要自己写，先约定好帧格式再写代码。",
                ),
            ),
            sec(
                "3. 页面上的词和按钮是什么意思",
                glossary(
                    "常用词",
                    "帧 / 数据帧" to "一次完整、有意义的数据包。",
                    "帧头" to "固定的起始字节（默认 AA 55），用来找到一帧从哪里开始。",
                    "版本" to "协议版本号，方便以后升级。",
                    "序列号" to "每帧递增的编号，用来发现丢包。",
                    "命令字" to "表示这一帧要干什么，例如 0x10 是控制。",
                    "长度" to "后面 Payload 有多少字节。",
                    "Payload" to "真正的内容，例如四个轴值与按键。",
                    "校验 / CRC" to "根据内容算出的“封条”，内容被改动或传错就会对不上。",
                    "字节序" to "多字节数字的排列顺序，本协议统一用「小端」：低位字节在前。",
                    "ACK" to "设备收到后回一条确认。",
                    "分包 / 组包" to "蓝牙一次只能发一小段，所以要把长帧切开发，再拼回完整帧。",
                ),
            ),
            sec(
                "4. 第一次看懂一帧",
                code(
                    "默认帧结构",
                    "AA 55 | 版本(1B) | 序列号(2B 小端) | 命令字(1B) | 长度(2B 小端) | Payload | CRC16(2B 小端)",
                    "",
                    "示例字段（不是可直接发送的帧，CRC 需按实际内容计算）",
                    "AA 55 | 01 | 01 00 | 10 | 0A 00 | 4 个 int16 + buttons | ?? ??",
                ),
                steps(
                    null,
                    "先找帧头 AA 55。",
                    "读版本与命令字，判断这是什么帧。",
                    "读长度，知道后面要取多少字节。",
                    "取 Payload，按命令字解释字段。",
                    "读 CRC16，用同样算法核对内容是否完整。",
                ),
                warning(
                    "教程里的示例通常是「字段示意」，不是合法帧；真正发送请用 APP 或按 CRC 算法生成。",
                ),
            ),
            sec(
                "5. 完整示例：控制帧与心跳",
                code(
                    "心跳（无 payload，命令 0x01）——发送后设备回 0x81 状态 + 0x80 ACK",
                    "AA 55 01 01 00 01 00 00 ?? ??",
                    "",
                    "控制（命令 0x10，payload 10 字节 = 4×int16 + uint16）",
                    "左X=1000 → E8 03；左Y=-1000 → 18 FC；…；buttons=0001 → 01 00",
                ),
                code(
                    "MCU 端伪代码",
                    "buf = []",
                    "on_uart_byte(b):",
                    "  buf.append(b)",
                    "  while true:",
                    "    i = find(buf, [0xAA,0x55])",
                    "    if i < 0: buf = [] ; return",
                    "    buf = buf[i:]",
                    "    if len(buf) < 10: return",
                    "    n = u16le(buf[6:8])",
                    "    if len(buf) < 10+n: return",
                    "    frame = buf[:10+n]; buf = buf[10+n:]",
                    "    if crc16(frame[2:8+n]) != u16le(frame[8+n:10+n]): continue",
                    "    handle(frame[5], frame[8:8+n])",
                ),
            ),
            sec(
                "6. 常见问题与排查",
                glossary(
                    "现象 → 先查什么",
                    "设备不响应控制帧" to "命令字与长度是否匹配；CRC 是否覆盖同样范围；字节序是否一致。",
                    "CRC 一直错" to "多项式/初值/异或值是否一致（MODBUS：poly 0xA001，init 0xFFFF，xorout 0）。",
                    "偶尔错位" to "流式解析是否在坏帧后重新找帧头；是否按长度而不是固定包长切分。",
                    "数值异常" to "int16 有符号；小端；轴范围 −1000..1000。",
                ),
            ),
            secAdvanced(
                "7. 进阶知识", para(
                    "若不需要帧头与校验，可把协议模式改为 ASCII（发文本行）或 HEX（只发 Payload）。自定义二进制模式允许修改帧头与是否附加 CRC，适合对接已有固件。",
                ),
            ),
        ),
        professional = listOf(
            sec(
                "1. 默认帧定义",
                bullets(
                    "帧头 AA 55；版本 1 字节；序列号 uint16 LE；命令字 1 字节；长度 uint16 LE；Payload；CRC16 LE（覆盖版本到 Payload 末尾）。",
                    "OVERHEAD=10，MAX_PAYLOAD_SIZE=4096；CRC-16/MODBUS（poly 0xA001，init 0xFFFF，xorout 0），\"123456789\" → 0x4B37。",
                    "控制 Payload=10 字节：leftX/leftY/rightX/rightY 各 int16（−1000..1000），buttons uint16。",
                ),
            ),
            sec(
                "2. 命令字",
                glossary(
                    "命令字表",
                    "0x01 心跳" to "设备回 0x81 DeviceStatus（状态位、uptime、free heap KB、frames、crcErrors）。",
                    "0x10 控制帧" to "10 字节控制 Payload。",
                    "0x11 停止" to "payload[0] 为原因码；设备应清零输出并锁存。",
                    "0x80 ACK" to "payload[0]=seq, payload[1]=原命令字。",
                    "0x81 状态" to "设备状态上报。",
                    "0x82 错误" to "错误码。",
                ),
            ),
            sec(
                "3. 组包与重同步",
                para(
                    "PacketAssembler 以 1024 字节缓冲（倍增扩容）流式解析：帧头错位逐字节重同步；长度超过 MAX_PAYLOAD_SIZE 丢弃两字节；CRC 失败丢弃首个字节继续找帧头；单次 feed 最多解 512 帧。",
                ),
            ),
            sec(
                "4. 其它模式",
                glossary(
                    "编码器分支",
                    "BINARY_DEFAULT" to "FrameCodec 编码完整帧。",
                    "HEX" to "只发 Payload 原始字节（心跳为空）。",
                    "ASCII" to "控制帧 → \"C,lx,ly,rx,ry,btn<行尾>\"；其他 → \"0xNN,<payload hex><行尾>\"。",
                    "CUSTOM_BINARY" to "自定义帧头（默认 AA 55）+ 版本/序列号/命令/长度/Payload，可选 CRC。",
                ),
            ),
        ),
    )

    val safety = HelpTopic(
        page = PageGuideId.SAFETY,
        summary = "超时、看门狗、急停——让「连不上」和「程序卡住」都不会变成事故。",
        novice = listOf(
            sec(
                "1. 本页面是做什么的",
                para(
                    "无线控制最危险的时刻不是正常操作，而是「连接断了但电机还在转」。安全机制负责在这种情况下把设备停下来。",
                    "本页解释三件事：APP 的安全超时、急停按钮、以及为什么 MCU 必须有自己的保护。",
                ),
                tip("像汽车的刹车：不能只靠刹车踏板，还要有手刹和电路保险。"),
            ),
            sec(
                "2. 使用前需要准备什么",
                bullets(
                    "能给设备断电的开关（最可靠的保护）。",
                    "可以修改固件的能力（实现超时停车）。",
                    "了解设备的运动范围，避免第一次测试就全速。",
                ),
            ),
            sec(
                "3. 页面上的词和按钮是什么意思",
                glossary(
                    "常用词",
                    "安全超时" to "设备超过一段时间没收到控制帧就自动停车。默认 400 毫秒。",
                    "看门狗" to "单片机里的计时器：程序卡住没有按时“喂狗”，硬件就自动复位。",
                    "无线急停" to "APP 发一包停止命令，让固件停车。",
                    "硬件急停" to "物理开关直接切断电机电源，不依赖软件与无线。",
                    "急停锁存" to "急停后保持停止状态，必须手动解除才能继续。",
                ),
            ),
            sec(
                "4. 第一次配置安全怎么做",
                steps(
                    null,
                    "在设置里把安全超时设为 400–800 ms。",
                    "在固件里实现「超过超时时间没收到控制帧就 motor_stop()」。",
                    "把设备架起来（轮子离地）测试：连上手柄推杆，然后直接关掉手机蓝牙。",
                    "观察设备是否在一个超时周期内停下。",
                    "再接一个物理断电开关做第二道保险。",
                ),
            ),
            sec(
                "5. 完整示例：断连测试",
                code(
                    "预期时间线",
                    "t=0    手柄持续发送控制帧（33 ms 一包）",
                    "t=100  关闭手机蓝牙 / 走出范围",
                    "t=500  固件检测到超时 → 输出清零、进入安全状态",
                    "t=500+ 设备保持停止，直到重新连接并收到新的控制帧",
                ),
                warning(
                    "APP 的急停按钮不能替代 MCU 本地安全逻辑：无线断开时，按键根本发不出去。",
                ),
            ),
            sec(
                "6. 常见问题与排查",
                glossary(
                    "现象 → 先查什么",
                    "断连后设备还在动" to "固件没有实现超时停车，或超时时间设得太长。",
                    "正常操作时频繁停车" to "控制帧间隔大于超时时间；提高心跳/降低超时矛盾；检查仅变化发送。",
                    "急停后无法恢复" to "解除急停锁存；重新进入手柄页。",
                    "程序跑飞后设备乱动" to "开启硬件看门狗 esp_task_wdt / WDT，并在复位后默认停车。",
                ),
            ),
            secAdvanced(
                "7. 进阶知识", para(
                    "安全是分层的：无线急停（最快但会失效）→ APP 超时 → MCU 通信超时 → MCU 看门狗 → 硬件切断。层次越多，越不容易出现「失控且停不下来」。",
                ),
            ),
        ),
        professional = listOf(
            sec(
                "1. APP 侧机制",
                bullets(
                    "safetyTimeoutMs 写入协议配置（100..5000，默认 400），作为 MCU 端超时参数的建议值/说明值，APP 自身不强制停车。",
                    "断连：connectionState 非 CONNECTED 时 scheduler.stop()、mode→IDLE、解除急停锁存；发送队列不再有控制帧。",
                    "退出 GAMEPAD：releaseAllButtons()，松手归中，避免按键卡住。",
                    "急停：setEmergencyStop(true) 清空轴与按键并锁存，同时 sendStop(reason=1)；解除需显式调用。",
                ),
            ),
            sec(
                "2. MCU 侧要求",
                bullets(
                    "通信超时：记录最后收到 0x10 的时间，超过阈值清零输出并置安全标志。",
                    "看门狗：主循环喂狗，任何阻塞超过阈值即复位；复位后默认输出关闭。",
                    "停止命令 0x11：立即停车并锁存，需显式恢复命令才允许再动。",
                    "硬件急停：串在电机电源回路上的常闭开关。",
                ),
            ),
            sec(
                "3. 调试与验证",
                code(
                    "验证清单",
                    "1) 拉距/屏蔽测试：断连后 1 s 内停车",
                    "2) 拔电重启：上电默认停止，不自动执行最后一条指令",
                    "3) 按急停：APP 停发 + 设备清零并锁存",
                    "4) 模拟死循环：看门狗复位，电机断电",
                ),
            ),
            sec(
                "4. 常见设计错误",
                bullets(
                    "只在 APP 做超时，MCU 收到最后一包就一直执行（最危险）。",
                    "把“停止”做成一次性命令而不锁存，下一包控制帧又恢复运动。",
                    "看门狗在中断里喂，主循环卡死也照样喂。",
                ),
            ),
        ),
    )
}
