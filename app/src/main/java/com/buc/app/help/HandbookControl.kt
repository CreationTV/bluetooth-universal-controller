package com.buc.app.help

/** Guides for gamepad, layout editor, mapping editor, commands and macros. */
internal object HandbookControl {

    val gamepad = HelpTopic(
        page = PageGuideId.GAMEPAD,
        summary = "用屏幕上的双摇杆和按键实时控制单片机（小车、机械臂、机器人）。",
        novice = listOf(
            sec(
                "1. 本页面是做什么的",
                para(
                    "手柄页把屏幕变成游戏手柄：两个圆盘是摇杆，按钮是功能键，右下角的红色按钮是急停。",
                    "手指动一下，APP 立刻把「摇杆在什么位置」编码成一小包数据，通过蓝牙连续发给单片机。",
                ),
                tip("它像游戏机手柄，只是线换成了蓝牙，接收方从游戏机变成了你的单片机。"),
            ),
            sec(
                "2. 使用前需要准备什么",
                bullets(
                    "已经连接设备（顶部会显示连接状态，绿色表示在线）。",
                    "单片机固件知道如何解析控制帧（默认协议里的 0x10 命令）。",
                    "如果要做真实动作（电机、舵机），先接好电源和驱动模块，并确认能安全断电。",
                ),
            ),
            sec(
                "3. 页面上的词和按钮是什么意思",
                glossary(
                    "常用词",
                    "摇杆 / 摇杆轴" to "圆盘可以上下左右推。左右方向叫 X 轴，上下方向叫 Y 轴，数值范围 −1000 到 1000。",
                    "左摇杆 / 右摇杆" to "对应默认协议里的 LeftX/LeftY 与 RightX/RightY。",
                    "回中" to "松手后摇杆自己回到中间（0,0），避免小车一直往前冲。",
                    "死区" to "中间一小圈不响应，防止手抖导致电机嗡嗡响。默认 8%。",
                    "灵敏度" to "推同样距离，输出变化多快。数值越高越灵敏。",
                    "反向" to "把轴的正负方向颠倒，用来适配电机或舵机的安装方向。",
                    "控制频率" to "每秒发送多少次控制帧。默认 33 ms 一次，约 30 次/秒。",
                    "按键" to "屏幕上的 A/B/X/Y、L1/R1、方向键，按下会置位并随控制帧发送。",
                    "急停" to "立刻把摇杆和按键清零，并发送停止命令，把手柄模式切到急停状态。",
                ),
            ),
            sec(
                "4. 第一次操作怎么做",
                steps(
                    null,
                    "连接设备后进入手柄页。",
                    "用一根手指按住左摇杆圆盘，慢慢往上推。",
                    "观察顶部的轴值显示：LeftY 会从 0 变到接近 1000。",
                    "松手，数值应回到 0（若没有回中，检查「回中」开关）。",
                    "按一下 A 键，顶部按键位会显示对应位被置 1。",
                    "点“急停”，轴值与按键全部归零，状态显示急停。",
                ),
            ),
            sec(
                "5. 完整示例：用双摇杆控制双电机小车",
                para(
                    "硬件：ESP32 + 两个直流电机驱动（如 L298N）+ 轮子；前置：小车能通过 5V 电源独立驱动。APP 设置：连接后进入手柄页，周期 33 ms，死区 8%。",
                ),
                code(
                    "摇杆推到「前进 + 右转」时 APP 发出的控制数据（示意）",
                    "LeftX=0  LeftY=800  RightX=-300  RightY=0  Buttons=0001",
                ),
                para(
                    "MCU 端把左右摇杆混合成左右轮的速度：左轮 = LeftY + LeftX，右轮 = LeftY − LeftX；再按范围换算成 PWM。",
                ),
                code(
                    "MCU 端伪代码",
                    "if (control_timeout) { motor_stop(); return; }   // 800 ms 没收到就停车",
                    "left  = clamp(control.leftY + control.leftX, -1000, 1000)",
                    "right = clamp(control.leftY - control.leftX, -1000, 1000)",
                    "motor_set(L, left);  motor_set(R, right)",
                ),
                warning(
                    "APP 的急停只是发一包停止数据，不会切断电机电源。真实项目里必须有硬件急停或电源开关。",
                ),
            ),
            sec(
                "6. 常见问题与排查",
                glossary(
                    "现象 → 先查什么",
                    "推杆小车不动" to "看监视页有没有控制帧 TX；MCU 是否实现了 0x10 解析；电机供电是否独立。",
                    "松手后还一直动" to "检查固件的超时停车逻辑；检查 APP 的「松手回中」是否打开。",
                    "方向相反" to "在设置里把对应轴的「反向」打开，或在固件里乘 −1。",
                    "电机抖动或嗡鸣" to "死区太小、电源不足、PWM 频率过低。",
                    "按急停后无法恢复" to "再点「解除急停」，或退出重进手柄页。",
                ),
            ),
            secAdvanced(
                "7. 进阶知识", para(
                    "控制帧默认每 33 ms 发一次，且只在摇杆/按键变化时才发（「仅变化发送」开关）。持续发送的意义是让 MCU 知道「我还活着、当前状态是什么」，配合接收端超时即可实现失控保护。",
                ),
            ),
        ),
        professional = listOf(
            sec(
                "1. 数据模型",
                bullets(
                    "ControlState 是单一数据源：左/右摇杆各 (x,y)，16 个按键位，方向键位图，急停锁存，mode（IDLE/GAMEPAD/ESTOP）。",
                    "ControlFrame 的轴被 clamp 到 AXIS_MIN=−1000..AXIS_MAX=1000；摇杆数学为 死区 → 灵敏度 → 输出上限。",
                    "默认控制 Payload = 4×int16 LE + uint16 buttons = 10 字节，命令字 0x10。",
                ),
            ),
            sec(
                "2. 调度与发送",
                bullets(
                    "ControlScheduler 周期 = ProtocolConfig.periodicIntervalMs（20..1000，默认 33），changeOnlySending=true 时按 revision 变化发送。",
                    "控制帧走 SendPriority.CONTROL，优先于控制台与自动发送；队列上限 128，溢出丢最旧。",
                    "心跳按 heartbeatIntervalMs（默认 5000）独立发送；停止命令 0x11 在急停与退出时发送。",
                    "BleTransport 分片 mtu−3；Write Without Response 超时 300 ms 记「已提交」而非失败。",
                ),
            ),
            sec(
                "3. 事件与绑定",
                glossary(
                    "元素事件",
                    "PRESS" to "按下置位，松开清零。",
                    "RELEASE" to "绑定的指令在松开时发送。",
                    "CLICK" to "按下并松开（短按）触发一次。",
                    "LONG_PRESS" to "按住超过 longPressMs（100..3000）触发。",
                    "TOGGLE" to "按一下置位、再按清零，状态随控制帧发送。",
                ),
            ),
            sec(
                "4. 稳定性与安全",
                para(
                    "断连时 connectionState collector 会停止调度、清零状态、解除急停锁存并释放所有按键；进入/退出 GAMEPAD 页同样会释放未松开的按键与方向键，避免「按键卡住」导致 MCU 持续动作。",
                ),
            ),
        ),
    )

    val layoutEditor = HelpTopic(
        page = PageGuideId.LAYOUT_EDITOR,
        summary = "自己摆放摇杆、按键、开关和急停按钮的位置与大小，做成顺手的手柄。",
        novice = listOf(
            sec(
                "1. 本页面是做什么的",
                para(
                    "布局编辑器是「画手柄」的地方：把摇杆、按钮、方向键、开关、急停、状态显示摆到屏幕上你顺手的位置，再保存成一套布局。",
                    "编辑的时候不会发送任何控制数据；点“应用布局”后，手柄页才会按新布局显示。",
                ),
                tip("像装修房子：先摆家具（控件），确认满意后点“应用”；不应用就还是原来的房间。"),
            ),
            sec(
                "2. 使用前需要准备什么",
                bullets(
                    "想清楚要几个摇杆、几个动作键；默认布局是双摇杆 + ABXY + L1/R1 + 方向键。",
                    "知道每个按键要绑哪条指令（不需要的话可以留空，只发送按键位）。",
                ),
            ),
            sec(
                "3. 页面上的词和按钮是什么意思",
                glossary(
                    "常用词",
                    "控件" to "屏幕上的一个可操作元素，例如摇杆、按钮、开关。",
                    "归一化坐标" to "位置用 0 到 1 的比例表示，换不同尺寸的手机也不会跑位。",
                    "层级" to "谁盖在谁上面。置顶的元素会挡住下面的元素。",
                    "编辑模式 / 运行模式" to "编辑模式下拖动不发送数据；运行模式（手柄页）才会真正控制设备。",
                    "布局库" to "保存了的多套布局，可以加载、删除。",
                    "按键位" to "按键在控制帧里对应的位序号（0–15）。",
                    "附加命令字" to "按下这个键时额外发送的一条命令帧。",
                ),
            ),
            sec(
                "4. 第一次编辑怎么做",
                steps(
                    null,
                    "进入布局编辑器，画布会显示当前布局。",
                    "点“添加”里的「按键」，新按键出现在中间。",
                    "用手指拖动它到你想要的位置。",
                    "在下方属性面板里改文字、宽度、高度、颜色。",
                    "把「按键位」改成 4（例如映射到 L1）。",
                    "点“应用布局”，回到手柄页确认显示正确。",
                ),
            ),
            sec(
                "5. 完整示例：做一套遥控车布局",
                para(
                    "需求：左手油门（左摇杆上下）、右手方向（右摇杆左右）、一个大号急停、一个开关控制前后灯。",
                ),
                steps(
                    null,
                    "添加左摇杆，放在左下角，尺寸 0.28。",
                    "添加右摇杆，放在右下角。",
                    "添加「开关」控件，标签写“车灯”，绑定一条指令（例如 LIGHT 1 与 LIGHT 0 用两条指令切换可在指令库里配置）。",
                    "添加「急停」控件，放在右上角，尺寸加大到 0.16。",
                    "保存到布局库，命名为“遥控车”，点应用。",
                ),
                warning("急停控件在运行模式会立即触发急停；不要把它放在容易误触的位置。"),
            ),
            sec(
                "6. 常见问题与排查",
                glossary(
                    "现象 → 先查什么",
                    "拖不动控件" to "先点一下选中它；画布边缘的控件可能被裁掉，往里拖一点。",
                    "控件挡住了按钮" to "选中被挡的控件，点“置顶”，或把挡住它的控件“置底”。",
                    "应用后位置不对" to "归一化坐标以屏幕比例计算，横竖屏切换后位置会重新排；保存前在目标方向下预览。",
                    "开关按了没反应" to "把手柄页的连接状态确认一下；开关只在运行模式下发送。",
                ),
            ),
            secAdvanced(
                "7. 进阶知识", para(
                    "布局以 JSON 保存（GamepadLayout），元素坐标是中心点 + 宽高比例；多套布局可以导入导出，随设备配置一起备份。",
                ),
            ),
        ),
        professional = listOf(
            sec(
                "1. 布局模型",
                bullets(
                    "GamepadLayout：id/name/elements/joystick 参数/背景色/showLabels/hapticFeedback。",
                    "ControlElement：类型（LEFT_STICK/RIGHT_STICK/BUTTON/DPAD/TOGGLE_BUTTON/EMERGENCY_STOP/STATUS/LABEL）、x/y 中心、width/height、buttonIndex、command、colorArgb、shape、event、longPressMs。",
                    "坐标 clamp：x/y 0.02..0.98；宽高 0.06..0.6；longPressMs 100..3000。",
                ),
            ),
            sec(
                "布局 JSON 片段",
                code(
                    "gamepad_layout 表里的 layoutJson（节选）",
                    "{",
                    "  \"id\": \"default\",",
                    "  \"name\": \"默认布局\",",
                    "  \"showLabels\": true,",
                    "  \"elements\": [",
                    "    { \"id\": \"left-stick\", \"type\": \"LEFT_STICK\", \"x\": 0.20, \"y\": 0.70, \"width\": 0.30, \"height\": 0.30 },",
                    "    { \"id\": \"btn-0\", \"type\": \"BUTTON\", \"label\": \"A\", \"x\": 0.86, \"y\": 0.40, \"width\": 0.13, \"height\": 0.13, \"buttonIndex\": 0, \"command\": 32 }",
                    "  ]",
                    "}",
                ),
            ),
            sec(
                "2. 渲染与交互",
                para(
                    "GamepadScreen 用 BoxWithConstraints 取画布尺寸，元素像素尺寸 = width × min(maxWidth,maxHeight)，位置 = x × maxWidth − size/2；拖动产生的位移除以画布尺寸得到归一化增量。",
                ),
            ),
            sec(
                "3. 事件分派",
                bullets(
                    "BUTTON/TOGGLE_BUTTON 走 onElementDown/onElementUp；TOGGLE 在 down 时切换锁存，up 忽略。",
                    "EMERGENCY_STOP 在 down 时触发急停；STATUS 只读显示连接与轴值。",
                    "DPAD 四方向独立 hold，按位与/或更新 dpadMask。",
                ),
            ),
            sec(
                "4. 持久化与导入导出",
                para(
                    "布局保存到 gamepad_layout 表（id/name/layoutJson/updatedAtMs），同时写入当前 Profile.layout；ConfigPack v2 会导出 layouts/macros，导入时逐条 sanitized。",
                ),
            ),
        ),
    )

    val mappingEditor = HelpTopic(
        page = PageGuideId.MAPPING_EDITOR,
        summary = "把摇杆、按键、方向键映射成自己的指令和字节，不用改代码就能适配固件。",
        novice = listOf(
            sec(
                "1. 本页面是做什么的",
                para(
                    "映射编辑器决定「摇杆和按键的数据怎么变成指令」。默认只有一条规则：把整个手柄状态打包成控制帧。",
                    "如果你的固件想收更简单的数据，可以在这里加规则，例如「按 A 键发一条 LED_ON」「左摇杆 X 轴单独发一个字节」。",
                ),
                tip("映射像遥控器的”学习键”：按哪个键、发什么信号，由你在这个页面里配对。"),
            ),
            sec(
                "2. 使用前需要准备什么",
                bullets(
                    "知道单片机固件期待的命令字和数据类型（一个字节？两个字节？带符号？）。",
                    "知道哪个输入控件（左摇杆 X/Y、右摇杆 X/Y、方向键、某个按键）对应哪个动作。",
                ),
            ),
            sec(
                "3. 页面上的词和按钮是什么意思",
                glossary(
                    "常用词",
                    "输入源" to "规则的触发来源：整个控制帧、某个轴、方向键或某个按键。",
                    "输出类型" to "发出去的数据格式：控制帧、int8、uint8、int16、uint16、bool。",
                    "输入范围 / 输出范围" to "把输入值线性换算到输出值，例如摇杆 −1000..1000 换成 0..255。",
                    "死区" to "这条规则自己的死区，轴在中间时不发或归零。",
                    "反向" to "把输出值取反后再发。",
                    "触发方式" to "变化时发送（ON_CHANGE）或按下时发送（ON_PRESS）。",
                    "命令字" to "这条规则用哪个命令字封装。0x10 是默认控制帧。",
                ),
            ),
            sec(
                "4. 第一次加规则怎么做",
                steps(
                    null,
                    "进入映射编辑器，默认有一条「控制帧」规则。",
                    "点“新增规则”。",
                    "输入源选「按键」，按键序号填 0（对应 A 键）。",
                    "输出类型选 uint8，触发方式选「按下时」。",
                    "命令字填 0x20（自定义命令，不作为控制帧）。",
                    "点保存，回到手柄页按 A，用监视页观察是否发出。",
                ),
            ),
            sec(
                "5. 完整示例：左摇杆 X 轴控制舵机",
                para(
                    "固件约定：命令字 0x21，payload 是一个 uint8（0..255），中位 127。",
                ),
                steps(
                    null,
                    "新增规则，输入源选「左摇杆 X」。",
                    "输出类型选 uint8，输入范围 −1000..1000，输出范围 0..255。",
                    "死区设 0.05，触发方式「变化时」，命令字 0x21。",
                    "保存后推左摇杆，观察监视页的发送字节是否为 0x7F 附近。",
                ),
                code(
                    "MCU 端伪代码",
                    "on_frame(cmd, payload):",
                    "  if cmd == 0x21 and len(payload) == 1:",
                    "      angle = payload[0] * 180 / 255",
                    "      servo_write(angle)",
                ),
            ),
            sec(
                "6. 常见问题与排查",
                glossary(
                    "现象 → 先查什么",
                    "按了没发" to "规则是否启用；按键位是否和布局里一致；触发方式是否设成按下。",
                    "数值方向反了" to "打开规则的「反向」，或交换输出范围。",
                    "数值一直不变" to "输入源选错轴；或触发方式为按下但没按下对应的键。",
                    "固件收到多余数据" to "默认控制帧规则也在发；如果只需要自定义规则，删掉控制帧规则。",
                ),
            ),
            secAdvanced(
                "7. 进阶知识", para(
                    "多条规则会按顺序编码；轴规则按死区重标定后线性映射并 clamp；规则保存在 Profile.mapping 里，随配置导入导出。",
                ),
            ),
        ),
        professional = listOf(
            sec(
                "1. 规则模型",
                bullets(
                    "MappingRule：id/name/enabled/source/buttonIndex/command/payloadType/inputMin/inputMax/outputMin/outputMax/invert/deadZone/trigger。",
                    "MappingSource：CONTROL_FRAME/LEFT_X/LEFT_Y/RIGHT_X/RIGHT_Y/DPAD/BUTTON；PayloadType：CONTROL_FRAME/INT16/UINT16/INT8/UINT8/BOOL。",
                    "sanitized() 保证 inputMin < inputMax、deadZone 0..0.9。",
                ),
            ),
            sec(
                "2. 编码顺序与语义",
                bullets(
                    "CommandMapper.frames(snapshot, sequence) 依次应用规则；CONTROL_FRAME 规则忽略范围字段。",
                    "轴规则先应用死区：|v|≤dz×1000 → 0；否则按 (|v|−dz×1000)/(1−dz) 重新标定后乘符号。",
                    "INT8/UINT8 单字节、INT16/UINT16 小端、BOOL 0/1；数值超出范围 clamp。",
                    "ON_PRESS 规则只在对应按键按下那一刻出现一次；ON_CHANGE 跟随状态 revision。",
                ),
            ),
            sec(
                "3. 与协议编码器的关系",
                para(
                    "CommandMapper 只产出 ProtocolFrame；真正的字节由 ProtocolEncoder 按 Profile.protocol.mode 编码（二进制帧 / HEX 原始字节 / ASCII 行 / 自定义帧头）。",
                ),
            ),
            sec(
                "4. 常见坑",
                bullets(
                    "命令字 0x10 会被固件当作控制帧长度校验；自定义规则请用 0x20 以上的命令字。",
                    "规则过多会加大每帧体积，BLE 上注意 MTU 分片。",
                    "删除所有规则时保存会被拒绝，至少保留一条。",
                ),
            ),
        ),
    )

    val commands = HelpTopic(
        page = PageGuideId.COMMANDS,
        summary = "把常用指令存起来，分类、收藏、一键发送，还能绑定到按键和自动化。",
        novice = listOf(
            sec(
                "1. 本页面是做什么的",
                para(
                    "指令库是「常用语收藏夹」：把经常要发的内容存成一条条指令，下次不用手打，点一下就发。",
                    "例如 PING、STAT、LED 1、STOP，都可以存起来，并在控制台快捷面板里一键发送。",
                ),
                tip("像微信的快捷回复：提前写好，用的时候点一下。"),
            ),
            sec(
                "2. 使用前需要准备什么",
                bullets(
                    "知道你的固件认哪些指令（文本还是十六进制）。",
                    "想好分类：例如调试、外设、安全。",
                ),
            ),
            sec(
                "3. 页面上的词和按钮是什么意思",
                glossary(
                    "常用词",
                    "名称" to "给你自己看的标签，例如“点亮 LED”。名称不会发出去。",
                    "内容" to "真正发送的数据，例如 LED_ON 或 01 02 FF。",
                    "格式" to "内容按文本（ASCII）发送还是按十六进制（HEX）发送。",
                    "行尾" to "ASCII 模式下是否在末尾加换行，很多固件靠换行判断一句结束。",
                    "间隔" to "自动重复发送时的间隔，单位毫秒；0 表示不自动发送。",
                    "分类" to "把指令分组，方便在快捷面板里筛选。",
                    "收藏" to "把常用指令顶到前面。",
                ),
            ),
            sec(
                "4. 第一次创建指令怎么做",
                steps(
                    null,
                    "进入指令库，点右侧的“新建”。",
                    "名称填“点亮 LED”。",
                    "内容填 LED 1，格式选 ASCII，行尾选 LF。",
                    "分类填“调试”，保存。",
                    "回到控制台，在快捷面板里找到它并点一下发送。",
                ),
            ),
            sec(
                "5. 完整示例：三条常用指令",
                para("假设固件实现了 LED、蜂鸣器和一个舵机指令。"),
                code(
                    "指令库示例",
                    "名称：点亮 LED      内容：LED 1           格式：ASCII  行尾：LF",
                    "名称：蜂鸣器短响   内容：0xA1 0x01 0x32  格式：HEX   行尾：无",
                    "名称：舵机回中     内容：SERVO 90        格式：ASCII  行尾：LF",
                ),
                warning("内容必须和你的单片机固件里实现的命令一致，否则只是把字发出去了，设备不会有动作。"),
            ),
            sec(
                "6. 常见问题与排查",
                glossary(
                    "现象 → 先查什么",
                    "快捷面板里没有指令" to "确认已保存；分类筛选是否排除了它。",
                    "发出去没反应" to "格式选对了吗；行尾是否需要换行；固件是否实现。",
                    "HEX 保存不了" to "HEX 只能有偶数位十六进制字符，例如 01 02 或 0102。",
                    "自动发送停不下来" to "点快捷面板上的「停」，或离开控制台页面；断连也会自动停止。",
                ),
            ),
            secAdvanced(
                "7. 进阶知识", para(
                    "指令会随配置包一起导出（JSON），可以在多台手机之间迁移；也可以绑定到布局里的按键或自动化里，连接成功后自动发送。",
                ),
            ),
        ),
        professional = listOf(
            sec(
                "1. 数据模型与编码",
                bullets(
                    "ConsoleCommand：id/name/content/format/appendLineEnding/intervalMs/category/favorite/note；interval clamp 20..60000。",
                    "encode(protocol)：ASCII 走 AsciiCodec 并按 Profile 的 asciiLineEnding；HEX 走 HexCodec.parse，失败返回中文错误。",
                    "快捷面板自动发送是 ConsoleViewModel 内的协程循环，connectionState 非 CONNECTED 时立即取消。",
                ),
            ),
            sec(
                "2. 存储",
                para(
                    "存于 console_command 表（id/name/content/format/appendLineEnding/intervalMs/category/favorite/note/updatedAtMs），首次启动写入 8 条默认指令。",
                ),
            ),
            sec(
                "3. 与自动化/宏的关系",
                bullets(
                    "自动化在连接建立后按 onConnectCommandIds 逐条发送。",
                    "宏的 SEND_COMMAND 步按 commandId 查表后编码发送。",
                    "删除被引用指令不会级联删除宏步，运行时该步会记为失败。",
                ),
            ),
            sec(
                "4. 导入导出",
                code("JSON 结构（示意）", "{ \"version\": 2, \"commands\": [ { \"id\": \"cmd-1\", \"name\": \"PING\", \"content\": \"PING\", \"format\": \"ASCII\" } ] }"),
            ),
        ),
    )

    val macros = HelpTopic(
        page = PageGuideId.MACROS,
        summary = "把多条指令按顺序自动执行，可以循环、加延时，适合开机自检或演示。",
        novice = listOf(
            sec(
                "1. 本页面是做什么的",
                para(
                    "宏就是「一串自动动作」：把几条指令、几段 HEX、几个控制帧和延时排好队，点一次运行，APP 就会按顺序自动发出去。",
                    "例如开机自检：亮灯 → 延时 1 秒 → 响一下 → 延时 1 秒 → 关灯。",
                ),
                tip("像录音机的“自动演奏”，你不用一下下地按键。"),
            ),
            sec(
                "2. 使用前需要准备什么",
                bullets(
                    "连接设备。",
                    "指令库里已经有要用的指令（发 HEX 或控制帧则不需要）。",
                    "想清楚每一步的先后与等待时间。",
                ),
            ),
            sec(
                "3. 页面上的词和按钮是什么意思",
                glossary(
                    "常用词",
                    "步骤" to "宏里的一行动作：发送指令、发送 HEX、发送控制帧、延时。",
                    "延时" to "这一步执行前等待多少毫秒。",
                    "循环次数" to "整个宏重复跑几遍（1–100）。",
                    "轮间延时" to "每轮之间间隔多少毫秒。",
                    "运行 / 停止" to "开始执行或中途取消。",
                ),
            ),
            sec(
                "4. 第一次创建宏怎么做",
                steps(
                    null,
                    "进入指令宏页，点“新建”。",
                    "名称填“开机自检”。",
                    "点“发送指令”添加第一步，选择指令库里的 LED 1。",
                    "点“延时”添加第二步，把延时改成 1000。",
                    "再添加一条 LED 0。",
                    "保存，然后在卡片上点“运行”。",
                ),
            ),
            sec(
                "5. 完整示例：灯光闪烁三下",
                code(
                    "宏步骤",
                    "1. 发送指令  LED 1      延时 0",
                    "2. 延时                  1000 ms",
                    "3. 发送指令  LED 0      延时 0",
                    "4. 延时                  1000 ms",
                    "循环次数：3   轮间延时：200 ms",
                ),
                warning("运行宏需要先连接设备；中途断连会取消并记录失败原因。"),
            ),
            sec(
                "6. 常见问题与排查",
                glossary(
                    "现象 → 先查什么",
                    "宏不能运行" to "设备是否连接；宏里是否有步骤。",
                    "某一步失败" to "该指令是否被删除；HEX 是否合法；控制帧数值是否超范围。",
                    "动作顺序不对" to "检查步骤顺序和延时；延时是“执行前等待”。",
                    "停不下来" to "点运行状态卡上的“停止”。",
                ),
            ),
            secAdvanced(
                "7. 进阶知识", para(
                    "宏可以设为自动化的一部分：设备连接成功后自动运行指定宏。宏日志会显示每一步的结果，方便排查。",
                ),
            ),
        ),
        professional = listOf(
            sec(
                "1. 步骤类型",
                bullets(
                    "SEND_COMMAND：按 commandId 查 ConsoleCommand 后 encode。",
                    "RAW_BYTES：rawHex 经 HexCodec.parse。",
                    "CONTROL_FRAME：4×int16 + buttons 构造 ControlFrame 后 ProtocolEncoder.encodeControl。",
                    "DELAY：delayBeforeMs 0..60000。",
                ),
            ),
            sec(
                "2. 执行语义",
                bullets(
                    "MacroRunner 顺序执行；每轮结束等待 loopDelayMs；steps ≤64，loopCount 1..100。",
                    "MacroExecutor 单实例保护，运行中重复 start 会被忽略；取消记为 cancelled。",
                    "发送走 SendPriority.NORMAL，与控制帧不抢占优先级。",
                ),
            ),
            sec(
                "3. 存储与配置包",
                para("存于 macro 表（id/name/category/macroJson/updatedAtMs），ConfigPack v2 导出 macros，导入时 sanitize 并重新分配。"),
            ),
            sec(
                "4. 自动化",
                para("AutomationConfig.startMacroId 指向宏 id；连接边沿触发时若宏已在运行则跳过，避免重复执行。"),
            ),
        ),
    )
}
