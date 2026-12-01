package com.buc.app.help

/** Guides for the connection and console pages. */
internal object HandbookConnection {

    val devices = HelpTopic(
        page = PageGuideId.DEVICES,
        summary = "扫描附近的蓝牙设备、建立连接，并管理已经连接的设备。",
        novice = listOf(
            sec(
                "1. 本页面是做什么的",
                para(
                    "这一页的任务只有一个：让手机和单片机（比如 ESP32、Arduino 开发板）之间建立一条无线通道。",
                    "通道建好之后，后面「控制台」「手柄」里发出去的内容才有地方可去。",
                ),
                tip("把这条通道想成一根看不见的数据线：连上以后，手机发送的字就像从串口线里流出去一样。"),
            ),
            sec(
                "2. 使用前需要准备什么",
                bullets(
                    "一块已经烧好程序、并且打开了蓝牙的 MCU 开发板（ESP32、HC-05、HC-06、nRF52 等）。",
                    "开发板已通电。很多模块必须通电才会出现在扫描结果里。",
                    "手机蓝牙已打开，并允许本 APP 使用「附近的设备」权限。",
                    "知道你的模块是经典蓝牙还是 BLE（下一页「词是什么意思」会解释）。",
                ),
            ),
            sec(
                "3. 页面上的词和按钮是什么意思",
                glossary(
                    "常用词",
                    "蓝牙" to "一种短距离无线通信方式，手机和开发板之间不用插线就能传数据。",
                    "经典蓝牙（SPP）" to "老式但稳定的蓝牙串口。HC-05、HC-06 属于这一类，连接后就像一根无线串口线。",
                    "低功耗蓝牙（BLE）" to "省电的新式蓝牙。ESP32、nRF52 常用它。它不是「一根线」，而是分成若干「服务」和「数据通道」。",
                    "扫描" to "让手机问一圈「附近谁在广播自己的名字」，然后把结果列出来。扫描不会自动连接。",
                    "配对" to "手机和模块互相记住对方。经典蓝牙连接前通常要配对；BLE 一般不需要手动配对。",
                    "Service UUID" to "BLE 设备里一个「服务」的编号，可以理解成功能分类，例如「串口转发服务」。",
                    "Characteristic UUID" to "服务下面的具体数据通道编号。手机往「写入通道」发数据，从「通知通道」收数据。",
                    "RSSI" to "信号强度，数字越接近 0 表示越近。0 附近很弱，-40 左右很近。",
                    "Wi-Fi 直连 / USB 串口" to "M3 新增的两种连接方式：后者不需要蓝牙，用 USB 线把手机和开发板连起来即可。",
                ),
            ),
            sec(
                "4. 第一次连接怎么做",
                bullets(
                    "教程 A：HC-05 经典蓝牙",
                ),
                steps(
                    null,
                    "打开开发板电源，确认模块上的指示灯在闪。",
                    "在本页点「开始扫描」，等待附近设备列表出现。",
                    "在列表里点你的 HC-05（名字可能是 HC-05 或一串地址），选择连接。如果系统弹出配对框，输入模块的配对码（常见 1234 或 0000）。",
                    "连接成功后本页会显示「已连接」，状态灯变绿。",
                    "进入「控制台」，用 ASCII 模式发送一条测试指令，例如 PING。",
                ),
                bullets("教程 B：ESP32 BLE"),
                steps(
                    null,
                    "给 ESP32 通电，确认它的固件正在广播蓝牙（本项目的调试固件广播名为 BUC-ESP32）。",
                    "点「开始扫描」，在 BLE 结果里找到它并连接。",
                    "APP 会自动尝试常见的串口服务编号（本项目内置 Nordic UART 与 HM-10 两套）。连上后会提示使用了哪一套特征值。",
                    "若提示需要 UUID，请在「设置 → 设备配置」里选择一条 BLE 配置，或手动填写服务 / 写入 / 通知三个 UUID。",
                    "进入「控制台」，发送 PING；在「监视」页可以看到发出去的字节。",
                ),
            ),
            sec(
                "5. 完整示例：让 ESP32 亮灯",
                para(
                    "硬件：ESP32 开发板 + 一条 USB 线 + 手机。前置条件：ESP32 已烧录本项目调试固件或你自己的串口固件。",
                ),
                steps(
                    null,
                    "手机扫描并连接名为 BUC-ESP32 的设备。",
                    "连接成功后打开「控制台」。",
                    "发送模式选 ASCII，输入 LED 1 并发送。",
                    "如果固件按约定实现了 LED 命令，开发板上的灯会亮；本页「监视」里能看到 TX 字节。",
                    "发送 LED 0 关灯。",
                ),
                warning(
                    "连接成功只代表蓝牙通道通了，不代表单片机会处理你发的字。",
                    "LED 1 是本项目调试固件的约定指令，不是所有开发板都支持；你的固件必须自己实现解析，否则灯不会动。",
                ),
            ),
            sec(
                "6. 常见问题与排查",
                glossary(
                    "现象 → 先查什么",
                    "扫描列表是空的" to "开发板是否通电、是否在广播；手机蓝牙是否打开；是否授予了「附近的设备」权限；距离是否太远。",
                    "能看到设备但连不上" to "经典蓝牙先确认已配对；BLE 设备可能已被别的手机占用，先断开其他手机。",
                    "连上后发指令没反应" to "看「监视」页有没有 TX；再看 MCU 的串口监视器有没有收到字节；最后检查 MCU 是否实现了这条指令。",
                    "BLE 提示缺少 UUID" to "在「设置 → 设备配置」里选择 NUS 或 HM-10 配置；或向固件作者要三个 UUID 手动填写。",
                    "连接一会儿就断" to "距离、供电、模块天线；BLE 还需要固件定期广播或维持连接参数。",
                ),
            ),
            secAdvanced(
                "7. 进阶知识", para(
                    "经典蓝牙使用 RFCOMM/SPP，本质上是一条字节流，没有消息边界；BLE 使用 GATT，写入与通知是两个独立通道，单次写入长度受 MTU 限制。",
                    "本项目统一了两种链路的接口，所以控制台、手柄、协议帧在两种连接上的行为一致；不同的是 BLE 需要先发现服务并订阅通知，APP 会自动完成。",
                ),
            ),
            sec(
                "8. 没有蓝牙？用 USB-TTL 模块（USB 转 TTL，M5 新增）",
                para(
                    "如果开发板没有蓝牙，或者你希望有线连接更稳定，可以买一个 USB 转 TTL 串口模块（USB-TTL，常见芯片 CH340、CP2102），用 OTG 线插到手机上，效果和蓝牙串口一样。",
                ),
                steps(
                    null,
                    "确认手机支持 OTG（系统设置里搜「OTG」，或查手机参数；多数 Android 7 以上机型支持）。",
                    "接线：模块 TX → 开发板 RX，模块 RX → 开发板 TX，GND → GND。只接这三根也能通信。",
                    "插上 OTG 线和模块，回到设备页，下拉「USB 串口（OTG）」，列表里会出现你的模块。",
                    "点「连接」，系统会弹窗询问是否允许访问 USB 设备，选择允许。",
                    "连接成功后，控制台、手柄、监视器都和蓝牙链路一样使用。",
                ),
                glossary(
                    "常见模块",
                    "CH340 / CH341" to "最常见的廉价 USB 转 TTL 芯片，模块上常标 CH340。",
                    "CP2102 / CP2104" to "Silicon Labs 的芯片，稳定性好，常用于官方开发板。",
                    "FTDI FT232" to "老牌芯片，价格较高，很多工业设备在用。",
                    "PL2303" to "Prolific 芯片，老模块较多。",
                    "CDC-ACM" to "开发板自己模拟出的 USB 串口（如 ESP32-S3、STM32），不需要转接芯片。",
                ),
                warning(
                    "接线前先确认开发板电平：3.3V 的 MCU 请把模块跳线切到 3.3V，不要把 5V 电平直接接到 3.3V 引脚上。",
                    "不要同时用 USB 线和外部电源给同一块板供电，容易回灌烧坏模块或开发板。",
                ),
            ),
        ),
        professional = listOf(
            sec(
                "1. 传输层与技术约束",
                glossary(
                    "链路对照",
                    "Classic / SPP" to "RFCOMM over L2CAP，连接前通常需要 bond；读写是 socket 流，无帧边界，必须由上层组包。",
                    "BLE GATT" to "需要发现 Service → Characteristic → Descriptor(CCCD) 并订阅通知；写入分 Write With Response / Without Response。",
                    "Wi-Fi TCP" to "面向连接字节流，Nagle 已关闭；单次写入上限 4096 B。",
                    "Wi-Fi UDP" to "无连接数据报，单包上限 1472 B，不保证送达。",
                    "USB CDC-ACM" to "OTG 主机模式，bulk 端点；需要运行时 USB 权限，行编码默认 115200 8N1。M5 起改为通用 USB 串口驱动（CH340/CP2102/FTDI/PL2303/CDC），参数可在 Profile 里配置。",
                ),
            ),
            sec(
                "2. BLE 参数与自动匹配",
                bullets(
                    "ConnectionConfig：deviceId / transportType / serviceUuid / writeCharacteristicUuid / notifyCharacteristicUuid / writeType / connectTimeoutMs(默认 15 s)。",
                    "BleEndpointResolver：Profile 为空时回退 NUS（6E400001/002/003-B5A3-F393-E0A9-E50E24DCCA9E）；自定义 UUID 失败后依次尝试 HM-10（FFE0/FFE1）与 NUS。",
                    "requestMtu 默认请求 247，失败回退 23；写入分片为 mtu−3，范围 20..512。",
                    "Write Without Response 超时 300 ms 记为「已提交」；With Response 超时 3 s 记发送失败。",
                ),
            ),
            sec(
                "3. 权限矩阵",
                bullets(
                    "API 31+：BLUETOOTH_SCAN（neverForLocation）+ BLUETOOTH_CONNECT。",
                    "API 26–30：BLUETOOTH + BLUETOOTH_ADMIN + ACCESS_FINE_LOCATION。",
                    "USB OTG：运行时 UsbManager.requestPermission，EXTRA_PERMISSION_GRANTED 广播。",
                    "Wi-Fi：INTERNET + ACCESS_NETWORK_STATE，无运行时弹窗。",
                ),
            ),
            sec(
                "4. 多设备语义（M3）",
                para(
                    "ConnectionManager 以「传输类型:deviceId」为键维护多条链路，连接同键设备会替换旧链路，其他链路保留；activeDeviceId 指向当前用于发送的链路，切换后 sender/receiver 会重绑。",
                ),
            ),
            sec(
                "5. 典型错误与定位",
                code(
                    "串口/日志关键字",
                    "BLE 连接需要 Service UUID、写入 UUID 和通知 UUID  → Profile 三个 UUID 为空且没有可用回退",
                    "GATT_ERROR / status=133                         → 连接被占用或底层栈异常，重试前先 close",
                    "SocketTimeoutException                        → TCP 对端未监听或防火墙拦截",
                    "UsbDevice permission denied                   → 未处理 ACTION_USB_PERMISSION 结果",
                ),
            ),
            sec(
                "6. USB 串口参数与实现（USB-TTL，M5）",
                bullets(
                    "依赖：com.github.mik3y:usb-serial-for-android:3.12.0（MIT，JitPack，固定版本；AAR SHA-256 61221d698f71d2e4ac182e7b55ffeee17a01426ebb92e6e3c407b7c6df90f279）。",
                    "UsbSerialConfig(baudRate=115200, dataBits=8, stopBits=1, parity=NONE, flowControl=NONE, dtr=true, rts=true) 存在 DeviceProfile.usbSerial 里，整份 Profile 以 JSON 入库，不需要数据库迁移。",
                    "UsbSerialTransport.activeConfig / activePortLabel 表示这条链路『实际生效』的参数：切换 Profile、改设置都不会改已连接链路的参数，必须断开重连才生效。",
                    "ConnectionInfo.usbSerial 由 activeConfig 填充，activeDevice 显示 deviceId · 115200 8N1；ConnectionConfig 新增 usbPort（多端口模块的端口序号）与 usbSerial。",
                    "连接前校验波特率 50..3000000、数据位 5..8、停止位 1..2；请求的流控不在 getSupportedFlowControl() 里会直接失败并给出中文原因。",
                    "写路径：单写 Mutex → UsbSerialSession.write（库内部 SerialTimeoutException 带 bytesTransferred，被转成可读失败原因）；读路径：4096 字节缓冲 + 200 ms 超时循环。",
                ),
                code(
                    "USB 链路排障关键词",
                    "USB 写入超时              → 线太长/模块供电不足/流控打开但对端未配合 RTS/CTS",
                    "设备未识别 / driverName=null → 芯片不在支持列表（CH340/CP2102/FTDI/PL2303/CDC-ACM 之外）",
                    "端口 X 不存在             → 多端口模块的端口序号选错",
                    "open 后立即断开            → 串口被其它 APP 占用，或 OTG 供电不足",
                ),
            ),
        ),
    )

    val console = HelpTopic(
        page = PageGuideId.CONSOLE,
        summary = "像聊天一样给单片机发送文本或十六进制数据，并查看它返回的内容。",
        novice = listOf(
            sec(
                "1. 本页面是做什么的",
                para(
                    "控制台是「手动发命令」的地方：输入一行字或一串十六进制数字，点发送，APP 就把它通过蓝牙或 Wi-Fi 送出去。",
                    "它适合做调试：确认单片机是否收到数据、测试一条新指令、观察设备主动返回的信息。",
                ),
                tip("如果手柄是「方向盘」，控制台就是「对讲机」——你一句一句地说，单片机一条一条地回。"),
            ),
            sec(
                "2. 使用前需要准备什么",
                bullets(
                    "已经在「设备」页连上一个设备（控制台右上角会显示连接状态）。",
                    "知道单片机的串口参数：波特率（常见 9600 或 115200）、数据位、停止位。APP 不需要设置波特率，但蓝牙模块与 MCU 之间的串口必须一致。",
                    "知道你的固件认「文本指令」还是「十六进制字节」。",
                ),
            ),
            sec(
                "3. 页面上的词和按钮是什么意思",
                glossary(
                    "常用词",
                    "串口 / UART" to "单片机与蓝牙模块之间用两根线（TX、RX）传数据的方式，像一条窄窄的单行道。",
                    "波特率" to "每秒传多少个二进制位。两端必须一样，否则收到的会是乱码。常见 9600、115200。",
                    "ASCII" to "把字母、数字当成文字发送。例如输入 LED_ON，实际发出 6 个字符的编码。",
                    "HEX" to "把数据当成十六进制字节发送。例如输入 01 02 FF 会真的发出三个字节 0x01、0x02、0xFF。",
                    "换行符（LF/CR/CRLF）" to "一行的结束标记。很多单片机程序靠换行来判断「这一句说完了」。",
                    "发送 / 接收" to "发送是手机→单片机；接收是单片机→手机。",
                ),
            ),
            sec(
                "4. 第一次发送怎么做",
                steps(
                    null,
                    "连接设备后进入本页。",
                    "发送模式选 ASCII。",
                    "在输入框里输入 PING，点击发送。",
                    "观察下方日志：出现一条 TX 记录表示已经发出。",
                    "如果固件会回复，日志里会出现 RX 记录；没有回复也不代表发送失败。",
                ),
            ),
            sec(
                "5. 完整示例：用一条指令点亮 LED",
                para(
                    "约定（只是示例约定）：固件识别文本 LED_ON 打开灯、LED_OFF 关闭灯，并在执行后回复 OK。",
                ),
                steps(
                    null,
                    "连接蓝牙模块。",
                    "进入控制台，选择 ASCII。",
                    "输入 LED_ON 并发送。",
                    "看 MCU 串口监视器是否打印收到 LED_ON；如果固件有回包，控制台日志会出现 RX：OK。",
                    "输入 LED_OFF 关闭。",
                ),
                code(
                    "MCU 端需要实现的逻辑（伪代码）",
                    "loop:",
                    "  line = read_line_from_uart()      // 收到一行",
                    "  if line == \"LED_ON\":  gpio_high(LED); reply(\"OK\")",
                    "  if line == \"LED_OFF\": gpio_low(LED);  reply(\"OK\")",
                ),
                warning(
                    "LED_ON / LED_OFF 是教程约定，不是标准指令。你的单片机程序必须自己写解析逻辑，否则不会动作。",
                ),
            ),
            sec(
                "6. 常见问题与排查",
                glossary(
                    "现象 → 先查什么",
                    "发了没反应" to "监视页有没有 TX；MCU 串口监视器有没有收到；固件是否认这条指令；指令末尾是否少了换行。",
                    "收到乱码" to "蓝牙模块与 MCU 的波特率不一致，或数据位/停止位不一致。",
                    "日志里只有 TX 没有 RX" to "固件没有实现回包，或回包线路没接好。",
                    "HEX 发送失败" to "HEX 只能包含 0-9 a-f 和分隔符，且必须是偶数位，例如 A1 B2 或 A1B2。",
                ),
            ),
            secAdvanced(
                "7. 进阶知识", para(
                    "控制台支持常用指令面板：把多条指令存进指令库，按分类一键发送；点 ∞ 会按指令里配置的间隔自动重复，页面退出、断连或手动点「停」时立即取消。",
                ),
            ),
        ),
        professional = listOf(
            sec(
                "1. 数据通路",
                para(
                    "输入 → ConsoleCommand.encode(protocol) 或 AsciiCodec/HexCodec → ConnectionManager.send(bytes, SendPriority.NORMAL) → DataSender 队列 → 当前活动 Transport → 对端。",
                    "接收侧由 DataReceiver 收集 incomingData；BINARY_DEFAULT 模式同时喂给 PacketAssembler 解析成帧，控制台展示原始日志。",
                ),
            ),
            sec(
                "2. 编码规则",
                glossary(
                    "发送模式",
                    "ASCII" to "UTF-8 文本 + 可选行尾（NONE/LF/CR/CRLF）；HEX 输入不允许出现在 ASCII 模式。",
                    "HEX" to "HexCodec.parse：忽略空格、逗号、冒号、短横线；奇数位或非法字符返回中文错误。",
                    "协议模式联动" to "当 Profile.protocol.mode == ASCII 且开关打开时，发送会追加 Profile 配置的行尾，避免和设备约定不一致。",
                    "自动发送" to "指令的 intervalMs 被 clamp 到 20..60000；循环在断连时由 connectionState collector 取消。",
                ),
            ),
            sec(
                "3. 发送优先级与背压",
                bullets(
                    "控制帧走 CONTROL 队列，优先于 NORMAL；每类队列上限 128，溢出丢弃最旧一条。",
                    "控制台发送不会阻塞 UI：发送在协程中完成，成功/失败都会写日志与统计。",
                ),
            ),
            sec(
                "4. 常见错误",
                code(
                    "错误文本",
                    "HEX 数据必须包含偶数个十六进制字符",
                    "HEX 数据包含非法字符：X",
                    "尚未连接设备",
                    "发送失败：BLE 写入超时",
                ),
            ),
        ),
    )
}
