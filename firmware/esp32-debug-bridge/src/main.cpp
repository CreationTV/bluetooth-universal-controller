/*
 * ESP32-WROOM-32E 调试固件 —— 蓝牙通用控制终端 (Bluetooth Universal Controller) 的对端
 *
 * 功能：
 *   1. 同时开两种链路，手机连任意一种都能用：
 *        - BLE   : Nordic UART Service（App 内置「BLE NUS」Profile 直接可用）
 *        - 经典蓝牙 : SPP，设备名 BUC-ESP32
 *   2. 实现 App 默认二进制协议（AA 55 帧头 + CRC-16/MODBUS）：
 *        0x01 心跳      -> 回 0x81 DeviceStatus
 *        0x10 控制帧    -> 驱动两路 PWM 输出 + 板载 LED，回 0x80 ACK
 *        0x11 停止      -> 输出清零并锁存，回 0x80 ACK
 *        其他命令        -> 回 0x82 ErrorReport
 *   3. ASCII 调试控制台（三种链路都可用，\n 结尾）：PING / STAT / LED / OUT /
 *      ECHO / STREAM / STOP / SAFETY / HELP / RESET
 *   4. 控制链路安全超时：超过 SAFETY ms 没收到控制帧就自动把输出清零
 *   5. 板载 LED 状态指示、串口启动自检、收发统计
 *
 * 引脚（ESP32-WROOM-32E DevKit）：
 *   GPIO25 -> 输出 A（PWM，5 kHz，8 bit）
 *   GPIO26 -> 输出 B（PWM，5 kHz，8 bit）
 *   GPIO2  -> 板载 LED（状态指示，也可被 LED 命令改写亮度）
 */

#include <Arduino.h>
#include <BluetoothSerial.h>
#include <BLEDevice.h>
#include <BLEServer.h>
#include <BLEUtils.h>
#include <BLE2902.h>
#include <esp_system.h>
#include <esp_mac.h>
#include <freertos/FreeRTOS.h>
#include <freertos/queue.h>

// ---------------------------------------------------------------- 常量

static const char *DEVICE_NAME = "BUC-ESP32";

// Nordic UART Service
static const char *NUS_SERVICE_UUID = "6E400001-B5A3-F393-E0A9-E50E24DCCA9E";
static const char *NUS_RX_UUID = "6E400002-B5A3-F393-E0A9-E50E24DCCA9E"; // 手机 -> ESP32
static const char *NUS_TX_UUID = "6E400003-B5A3-F393-E0A9-E50E24DCCA9E"; // ESP32 -> 手机

// 协议
static const uint8_t FRAME_HEADER_0 = 0xAA;
static const uint8_t FRAME_HEADER_1 = 0x55;
static const uint8_t PROTOCOL_VERSION = 0x01;
static const uint8_t CMD_HEARTBEAT = 0x01;
static const uint8_t CMD_CONTROL_FRAME = 0x10;
static const uint8_t CMD_STOP = 0x11;
static const uint8_t CMD_ACK = 0x80;
static const uint8_t CMD_DEVICE_STATUS = 0x81;
static const uint8_t CMD_ERROR_REPORT = 0x82;
static const uint16_t MAX_PAYLOAD = 256;

// 控制帧按钮位（与 App 默认布局一致）
static const uint16_t BTN_A = 1 << 0;
static const uint16_t BTN_B = 1 << 1;
static const uint16_t BTN_X = 1 << 2;
static const uint16_t BTN_Y = 1 << 3;
static const uint16_t BTN_L1 = 1 << 4;
static const uint16_t BTN_R1 = 1 << 5;

// 引脚 / PWM
static const int PIN_OUT_A = 25;
static const int PIN_OUT_B = 26;
static const int PIN_LED = 2;
static const int PWM_CH_A = 0;
static const int PWM_CH_B = 1;
static const int PWM_CH_LED = 2;
static const int PWM_FREQ = 5000;
static const int PWM_RESOLUTION = 8;

// 安全
static const uint32_t DEFAULT_SAFETY_MS = 800;

// ---------------------------------------------------------------- 链路

enum Transport { TR_SERIAL = 0, TR_BLE = 1, TR_SPP = 2, TR_COUNT = 3 };

static const char *transportName(Transport t) {
  switch (t) {
    case TR_SERIAL: return "USB";
    case TR_BLE: return "BLE";
    case TR_SPP: return "SPP";
    default: return "?";
  }
}

// 每条链路各有一个字节缓冲与文本行缓冲
struct Channel {
  std::vector<uint8_t> bytes;
  String line;
};

static Channel channels[TR_COUNT];

static BluetoothSerial SerialBT;
static BLECharacteristic *txCharacteristic = nullptr;
static volatile bool bleConnected = false;
static volatile bool sppConnected = false;

// BLE 回调在蓝牙任务里执行，用队列把字节交回主循环
static QueueHandle_t bleRxQueue = nullptr;

// ---------------------------------------------------------------- 统计

struct Stats {
  uint32_t framesOk = 0;
  uint32_t framesCrcError = 0;
  uint32_t controlFrames = 0;
  uint32_t heartbeats = 0;
  uint32_t stopCommands = 0;
  uint32_t textCommands = 0;
  uint32_t noiseBytes = 0;
  uint32_t streamFrames = 0;
  uint32_t txFrames = 0;
};

static Stats stats;

// ---------------------------------------------------------------- 状态

static bool outputsLatched = false;   // 停止命令后锁存
static int outA = 0;
static int outB = 0;
static int ledLevel = 0;
static bool ledOverridden = false;    // LED 命令接管板载灯
static bool echoEnabled = false;
static bool safetyEnabled = true;
static uint32_t safetyMs = DEFAULT_SAFETY_MS;
static uint32_t lastControlAt = 0;
static uint32_t buttonFlashUntil = 0;

static bool streaming = false;
static uint32_t streamIntervalMs = 50;
static uint32_t lastStreamAt = 0;
static Transport streamTransport = TR_BLE;

// ---------------------------------------------------------------- CRC

static uint16_t crc16Modbus(const uint8_t *data, size_t length) {
  uint16_t crc = 0xFFFF;
  for (size_t i = 0; i < length; i++) {
    crc ^= static_cast<uint16_t>(data[i]);
    for (int bit = 0; bit < 8; bit++) {
      if (crc & 0x0001) {
        crc = static_cast<uint16_t>((crc >> 1) ^ 0xA001);
      } else {
        crc >>= 1;
      }
    }
  }
  return crc;
}

// ---------------------------------------------------------------- 发送

static void writeBytes(Transport t, const uint8_t *data, size_t length) {
  switch (t) {
    case TR_SERIAL:
      Serial.write(data, length);
      break;
    case TR_BLE:
      if (bleConnected && txCharacteristic != nullptr) {
        // NUS TX 单次最多 20 字节（MTU 23 未协商时），按 20 分片最保险
        for (size_t offset = 0; offset < length; offset += 20) {
          size_t chunk = length - offset;
          if (chunk > 20) chunk = 20;
          txCharacteristic->setValue(const_cast<uint8_t *>(data + offset), chunk);
          txCharacteristic->notify();
          delay(4);
        }
      }
      break;
    case TR_SPP:
      if (sppConnected) {
        SerialBT.write(const_cast<uint8_t *>(data), length);
      }
      break;
    default:
      break;
  }
}

static void sendFrame(Transport t, uint8_t command, const uint8_t *payload, uint16_t length) {
  uint8_t frame[10 + MAX_PAYLOAD];
  uint16_t index = 0;
  frame[index++] = FRAME_HEADER_0;
  frame[index++] = FRAME_HEADER_1;
  frame[index++] = PROTOCOL_VERSION;
  uint16_t sequence = static_cast<uint16_t>(stats.txFrames + 1);
  frame[index++] = static_cast<uint8_t>(sequence & 0xFF);
  frame[index++] = static_cast<uint8_t>((sequence >> 8) & 0xFF);
  frame[index++] = command;
  frame[index++] = static_cast<uint8_t>(length & 0xFF);
  frame[index++] = static_cast<uint8_t>((length >> 8) & 0xFF);
  for (uint16_t i = 0; i < length; i++) {
    frame[index++] = payload[i];
  }
  uint16_t crc = crc16Modbus(frame + 2, 6 + length);
  frame[index++] = static_cast<uint8_t>(crc & 0xFF);
  frame[index++] = static_cast<uint8_t>((crc >> 8) & 0xFF);
  writeBytes(t, frame, index);
  stats.txFrames++;
}

static void sendText(Transport t, const String &text) {
  String line = text;
  line += "\r\n";
  writeBytes(t, reinterpret_cast<const uint8_t *>(line.c_str()), line.length());
}

static void sendAck(Transport t, uint16_t sequence) {
  uint8_t payload[2] = {
      static_cast<uint8_t>(sequence & 0xFF),
      static_cast<uint8_t>((sequence >> 8) & 0xFF)};
  sendFrame(t, CMD_ACK, payload, 2);
}

static void sendError(Transport t, uint8_t code, const char *message) {
  uint8_t payload[4 + 48];
  payload[0] = code;
  payload[1] = 0;
  payload[2] = 0;
  payload[3] = 0;
  size_t len = 0;
  while (message[len] != '\0' && len < 44) {
    payload[4 + len] = static_cast<uint8_t>(message[len]);
    len++;
  }
  sendFrame(t, CMD_ERROR_REPORT, payload, static_cast<uint16_t>(4 + len));
}

static void sendDeviceStatus(Transport t) {
  // status(1) | uptime 秒(4, LE) | free heap KB(2, LE) | framesOk(2, LE) | crcErr(2, LE)
  uint8_t payload[11];
  uint8_t status = 0;
  if (outputsLatched) status |= 0x01;
  if (bleConnected) status |= 0x02;
  if (sppConnected) status |= 0x04;
  if (streaming) status |= 0x08;

  uint32_t uptimeSeconds = millis() / 1000;
  uint32_t heapKb = ESP.getFreeHeap() / 1024;

  payload[0] = status;
  payload[1] = static_cast<uint8_t>(uptimeSeconds & 0xFF);
  payload[2] = static_cast<uint8_t>((uptimeSeconds >> 8) & 0xFF);
  payload[3] = static_cast<uint8_t>((uptimeSeconds >> 16) & 0xFF);
  payload[4] = static_cast<uint8_t>((uptimeSeconds >> 24) & 0xFF);
  payload[5] = static_cast<uint8_t>(heapKb & 0xFF);
  payload[6] = static_cast<uint8_t>((heapKb >> 8) & 0xFF);
  payload[7] = static_cast<uint8_t>(stats.framesOk & 0xFF);
  payload[8] = static_cast<uint8_t>((stats.framesOk >> 8) & 0xFF);
  payload[9] = static_cast<uint8_t>(stats.framesCrcError & 0xFF);
  payload[10] = static_cast<uint8_t>((stats.framesCrcError >> 8) & 0xFF);
  sendFrame(t, CMD_DEVICE_STATUS, payload, sizeof(payload));
}

// ---------------------------------------------------------------- 输出

static void applyOutputs() {
  int a = outputsLatched ? 0 : outA;
  int b = outputsLatched ? 0 : outB;
  ledcWrite(PWM_CH_A, a);
  ledcWrite(PWM_CH_B, b);
  if (!ledOverridden) {
    ledcWrite(PWM_CH_LED, outputsLatched ? 8 : (a > b ? a : b));
  } else {
    ledcWrite(PWM_CH_LED, ledLevel);
  }
}

static void latchStop() {
  outputsLatched = true;
  stats.stopCommands++;
  applyOutputs();
}

static void releaseLatch() {
  outputsLatched = false;
  applyOutputs();
}

// 把 -1000..1000 映射到 0..255
static int axisToPwm(int16_t axis) {
  int32_t value = static_cast<int32_t>(axis) + 1000;
  if (value < 0) value = 0;
  if (value > 2000) value = 2000;
  return static_cast<int>(value * 255 / 2000);
}

// ---------------------------------------------------------------- 帧处理

static int16_t readInt16LE(const uint8_t *data) {
  return static_cast<int16_t>(static_cast<uint16_t>(data[0]) |
                              (static_cast<uint16_t>(data[1]) << 8));
}

static void writeInt16LE(uint8_t *data, int16_t value) {
  data[0] = static_cast<uint8_t>(value & 0xFF);
  data[1] = static_cast<uint8_t>((static_cast<uint16_t>(value) >> 8) & 0xFF);
}

static void handleControlFrame(Transport t, const uint8_t *payload, uint16_t length) {
  if (length != 10) {
    sendError(t, 1, "control payload must be 10 bytes");
    return;
  }
  if (outputsLatched) {
    sendError(t, 2, "latched, send STOP release via text cmd or reboot");
    return;
  }
  int16_t leftX = readInt16LE(payload + 0);
  int16_t leftY = readInt16LE(payload + 2);
  int16_t rightX = readInt16LE(payload + 4);
  int16_t rightY = readInt16LE(payload + 6);
  uint16_t buttons = static_cast<uint16_t>(payload[8]) |
                     (static_cast<uint16_t>(payload[9]) << 8);

  outA = axisToPwm(leftX);
  outB = axisToPwm(rightY);
  applyOutputs();

  if ((buttons & (BTN_A | BTN_X)) && !ledOverridden) {
    // 按键提示：短暂把板载灯拉亮，之后由状态灯逻辑接管
    ledcWrite(PWM_CH_LED, 255);
    buttonFlashUntil = millis() + 120;
  }

  lastControlAt = millis();
  stats.controlFrames++;
  (void)leftY;
  (void)rightX;
  (void)buttons;
}

static void handleFrame(Transport t, const uint8_t *frame, size_t frameLength) {
  const uint8_t *payload = frame + 8;
  uint16_t length = static_cast<uint16_t>((frame[6] | (frame[7] << 8)));
  uint8_t command = frame[5];
  uint16_t sequence = static_cast<uint16_t>(frame[3] | (frame[4] << 8));
  (void)frameLength;

  stats.framesOk++;
  switch (command) {
    case CMD_HEARTBEAT:
      stats.heartbeats++;
      sendDeviceStatus(t);
      sendAck(t, sequence);
      break;
    case CMD_CONTROL_FRAME:
      handleControlFrame(t, payload, length);
      sendAck(t, sequence);
      break;
    case CMD_STOP:
      latchStop();
      sendAck(t, sequence);
      break;
    default:
      sendError(t, 3, "unknown command");
      break;
  }
}

// ------------------------------------------------- 串口注入（监视器里做协议测试）

static void pumpChannel(Transport t);  // 前向声明

static int hexNibble(char c) {
  if (c >= '0' && c <= '9') return c - '0';
  if (c >= 'a' && c <= 'f') return c - 'a' + 10;
  if (c >= 'A' && c <= 'F') return c - 'A' + 10;
  return -1;
}

// 把原始字节塞回指定链路的接收缓冲，走与 BLE / SPP 完全相同的解析路径
static void injectBytes(Transport t, const uint8_t *data, size_t length) {
  Channel &channel = channels[t];
  if (channel.bytes.size() + length > 2048) {
    sendText(t, "ERR inject buffer full");
    return;
  }
  channel.bytes.insert(channel.bytes.end(), data, data + length);
  pumpChannel(t);
}

// 按协议规则组一帧，只写进缓冲，不发送
static size_t buildFrameBytes(uint8_t *out, uint16_t sequence, uint8_t command,
                              const uint8_t *payload, uint16_t length) {
  size_t index = 0;
  out[index++] = FRAME_HEADER_0;
  out[index++] = FRAME_HEADER_1;
  out[index++] = PROTOCOL_VERSION;
  out[index++] = static_cast<uint8_t>(sequence & 0xFF);
  out[index++] = static_cast<uint8_t>((sequence >> 8) & 0xFF);
  out[index++] = command;
  out[index++] = static_cast<uint8_t>(length & 0xFF);
  out[index++] = static_cast<uint8_t>((length >> 8) & 0xFF);
  for (uint16_t i = 0; i < length; i++) out[index++] = payload[i];
  uint16_t crc = crc16Modbus(out + 2, 6 + length);
  out[index++] = static_cast<uint8_t>(crc & 0xFF);
  out[index++] = static_cast<uint8_t>((crc >> 8) & 0xFF);
  return index;
}

static void injectFrame(Transport t, uint8_t command, const uint8_t *payload,
                        uint16_t length) {
  uint8_t frame[10 + MAX_PAYLOAD];
  uint16_t sequence = static_cast<uint16_t>(stats.framesOk + 1);
  size_t size = buildFrameBytes(frame, sequence, command, payload, length);
  injectBytes(t, frame, size);
}

static bool parseHexBytes(const String &text, uint8_t *out, size_t maxLength,
                          size_t &outLength) {
  String compact;
  for (size_t i = 0; i < text.length(); i++) {
    char c = text[i];
    if (c == ' ' || c == ',' || c == ':' || c == '-' || c == '\t') continue;
    compact += c;
  }
  if (compact.length() == 0 || (compact.length() % 2) != 0) return false;
  size_t count = compact.length() / 2;
  if (count > maxLength) return false;
  for (size_t i = 0; i < count; i++) {
    int hi = hexNibble(compact[i * 2]);
    int lo = hexNibble(compact[i * 2 + 1]);
    if (hi < 0 || lo < 0) return false;
    out[i] = static_cast<uint8_t>((hi << 4) | lo);
  }
  outLength = count;
  return true;
}

// ---------------------------------------------------------------- 文本命令

static void handleTextCommand(Transport t, String line) {
  line.trim();
  if (line.length() == 0) return;

  stats.textCommands++;
  String upper = line;
  upper.toUpperCase();

  if (upper == "HELP") {
    sendText(t, "text: PING STAT WHO LED n OUT a b ECHO 0|1 STREAM on|off [ms] "
                 "STOP RELEASE SAFETY on|off [ms] RESET");
    sendText(t, "protocol self-test: HB  CTL lx ly rx ry [btn]  FRAME <hex>  BAD  (all injected "
                 "through the real parser)");
  } else if (upper == "PING") {
    sendText(t, String("PONG ") + millis());
  } else if (upper == "WHO") {
    sendText(t, String("WHO ") + DEVICE_NAME + " proto=1 transports=BLE,SPP,USB");
  } else if (upper == "STAT") {
    sendText(t, String("STAT up=") + (millis() / 1000) + "s heap=" + ESP.getFreeHeap() +
                     " ble=" + (bleConnected ? 1 : 0) + " spp=" + (sppConnected ? 1 : 0) +
                     " frames=" + stats.framesOk + " crc=" + stats.framesCrcError +
                     " ctl=" + stats.controlFrames + " hb=" + stats.heartbeats +
                     " stop=" + stats.stopCommands + " txt=" + stats.textCommands +
                     " tx=" + stats.txFrames + " noise=" + stats.noiseBytes +
                     " latch=" + (outputsLatched ? 1 : 0) + " safety=" +
                     (safetyEnabled ? safetyMs : 0));
  } else if (upper.startsWith("LED ")) {
    int value = upper.substring(4).toInt();
    if (value < 0) value = 0;
    if (value > 255) value = 255;
    ledOverridden = true;
    ledLevel = value;
    ledcWrite(PWM_CH_LED, value);
    sendText(t, String("OK LED ") + value);
  } else if (upper.startsWith("OUT ")) {
    int space = upper.indexOf(' ');
    int second = upper.indexOf(' ', space + 1);
    if (second < 0) {
      sendText(t, "ERR OUT <a> <b>, a/b in 0..255");
      return;
    }
    int a = upper.substring(space + 1, second).toInt();
    int b = upper.substring(second + 1).toInt();
    a = constrain(a, 0, 255);
    b = constrain(b, 0, 255);
    outputsLatched = false;
    outA = a;
    outB = b;
    applyOutputs();
    sendText(t, String("OK OUT ") + a + " " + b);
  } else if (upper.startsWith("ECHO ")) {
    echoEnabled = upper.substring(5).toInt() != 0;
    sendText(t, String("OK ECHO ") + (echoEnabled ? 1 : 0));
  } else if (upper.startsWith("STREAM")) {
    if (upper == "STREAM" || upper == "STREAM ON") {
      streaming = true;
      streamTransport = t;
      lastStreamAt = 0;
      sendText(t, String("OK STREAM ON every ") + streamIntervalMs + "ms");
    } else if (upper == "STREAM OFF") {
      streaming = false;
      sendText(t, "OK STREAM OFF");
    } else {
      // STREAM ON 100  /  STREAM 50
      int lastSpace = upper.lastIndexOf(' ');
      int value = upper.substring(lastSpace + 1).toInt();
      if (value >= 20 && value <= 2000) {
        streamIntervalMs = static_cast<uint32_t>(value);
      }
      streaming = true;
      streamTransport = t;
      lastStreamAt = 0;
      sendText(t, String("OK STREAM ON every ") + streamIntervalMs + "ms");
    }
  } else if (upper == "STOP") {
    latchStop();
    sendText(t, "OK STOP latch=1");
  } else if (upper == "RELEASE") {
    releaseLatch();
    sendText(t, "OK RELEASE latch=0");
  } else if (upper.startsWith("SAFETY")) {
    if (upper == "SAFETY OFF") {
      safetyEnabled = false;
      sendText(t, "OK SAFETY OFF");
    } else {
      int lastSpace = upper.lastIndexOf(' ');
      int value = upper.substring(lastSpace + 1).toInt();
      if (value >= 100 && value <= 10000) safetyMs = static_cast<uint32_t>(value);
      safetyEnabled = true;
      sendText(t, String("OK SAFETY ON ") + safetyMs + "ms");
    }
  } else if (upper == "RESET") {
    sendText(t, "OK RESET");
    delay(50);
    ESP.restart();
  } else if (upper == "HB") {
    injectFrame(t, CMD_HEARTBEAT, nullptr, 0);
    sendText(t, "OK HB injected (expect 0x81 DeviceStatus + 0x80 ACK)");
  } else if (upper.startsWith("CTL")) {
    int values[5] = {0, 0, 0, 0, 0};
    int count = 0;
    int start = upper.indexOf(' ');
    while (start >= 0 && count < 5) {
      int next = upper.indexOf(' ', start + 1);
      String token = next < 0 ? upper.substring(start + 1) : upper.substring(start + 1, next);
      token.trim();
      values[count++] = token.toInt();
      start = next;
    }
    if (count < 4) {
      sendText(t, "ERR CTL <lx> <ly> <rx> <ry> [buttons], axes -1000..1000, buttons bitmask");
      return;
    }
    uint8_t payload[10];
    writeInt16LE(payload + 0, static_cast<int16_t>(constrain(values[0], -1000, 1000)));
    writeInt16LE(payload + 2, static_cast<int16_t>(constrain(values[1], -1000, 1000)));
    writeInt16LE(payload + 4, static_cast<int16_t>(constrain(values[2], -1000, 1000)));
    writeInt16LE(payload + 6, static_cast<int16_t>(constrain(values[3], -1000, 1000)));
    uint16_t buttons = count >= 5 ? static_cast<uint16_t>(constrain(values[4], 0, 0xFFFF)) : 0;
    payload[8] = static_cast<uint8_t>(buttons & 0xFF);
    payload[9] = static_cast<uint8_t>((buttons >> 8) & 0xFF);
    injectFrame(t, CMD_CONTROL_FRAME, payload, sizeof(payload));
    sendText(t, String("OK CTL ") + values[0] + " " + values[1] + " " + values[2] + " " +
                     values[3] + " btn=" + buttons);
  } else if (upper.startsWith("FRAME")) {
    String hex = upper.substring(5);
    uint8_t buffer[512];
    size_t length = 0;
    if (!parseHexBytes(hex, buffer, sizeof(buffer), length)) {
      sendText(t, "ERR FRAME <hex>, e.g. FRAME AA 55 01 07 00 01 00 00 E5 CA");
      return;
    }
    injectBytes(t, buffer, length);
    sendText(t, String("OK FRAME ") + length + " byte(s) injected");
  } else if (upper == "BAD") {
    uint8_t frame[16];
    size_t size = buildFrameBytes(frame, static_cast<uint16_t>(stats.framesOk + 1),
                                  CMD_HEARTBEAT, nullptr, 0);
    frame[size - 1] ^= 0xFF;  // 故意破坏 CRC
    injectBytes(t, frame, size);
    sendText(t, "OK BAD injected with corrupted CRC (expect crc counter +1, no reply)");
  } else {
    sendText(t, "ERR unknown command, send HELP");
  }
}

// ---------------------------------------------------------------- 解析

static void pumpChannel(Transport t) {
  Channel &channel = channels[t];
  bool progress = true;
  while (progress) {
    progress = false;

    // 二进制帧：以 AA 55 开头
    if (channel.bytes.size() >= 2 && channel.bytes[0] == FRAME_HEADER_0 &&
        channel.bytes[1] == FRAME_HEADER_1) {
      if (channel.bytes.size() >= 8) {
        uint16_t payloadLength = static_cast<uint16_t>(channel.bytes[6] |
                                                       (channel.bytes[7] << 8));
        if (payloadLength > MAX_PAYLOAD) {
          // 伪帧头，丢掉首字节重来
          channel.bytes.erase(channel.bytes.begin());
          stats.framesCrcError++;
          progress = true;
          continue;
        }
        size_t total = 10 + payloadLength;
        if (channel.bytes.size() >= total) {
          uint8_t frame[10 + MAX_PAYLOAD];
          memcpy(frame, channel.bytes.data(), total);
          uint16_t computed = crc16Modbus(frame + 2, 6 + payloadLength);
          uint16_t received = static_cast<uint16_t>(frame[8 + payloadLength]) |
                              (static_cast<uint16_t>(frame[9 + payloadLength]) << 8);
          channel.bytes.erase(channel.bytes.begin(), channel.bytes.begin() + total);
          if (computed == received) {
            handleFrame(t, frame, total);
          } else {
            stats.framesCrcError++;
            if (echoEnabled) sendText(t, "BADCRC");
          }
          progress = true;
          continue;
        }
      }
    } else if (!channel.bytes.empty()) {
      // 文本行：可打印字符或换行
      uint8_t first = channel.bytes[0];
      if (first == '\n') {
        channel.bytes.erase(channel.bytes.begin());
        String line = channel.line;
        channel.line = "";
        progress = true;
        if (echoEnabled) sendText(t, String("ECHO ") + line);
        handleTextCommand(t, line);
        continue;
      }
      if (first >= 0x20 && first < 0x7F) {
        if (channel.line.length() < 200) channel.line += static_cast<char>(first);
        channel.bytes.erase(channel.bytes.begin());
        progress = true;
        continue;
      }
      if (first == '\r') {
        channel.bytes.erase(channel.bytes.begin());
        progress = true;
        continue;
      }
      // 非文本、非帧头，丢弃
      channel.bytes.erase(channel.bytes.begin());
      stats.noiseBytes++;
      if (echoEnabled) sendText(t, "NOISE");
      progress = true;
      continue;
    }
  }

  // 缓冲保护
  if (channel.bytes.size() > 1024) {
    channel.bytes.clear();
    channel.line = "";
    stats.noiseBytes += 1024;
  }
}

// ---------------------------------------------------------------- BLE 回调

class BleServerCallbacks : public BLEServerCallbacks {
  void onConnect(BLEServer *server) override {
    bleConnected = true;
    Serial.println("[BLE] central connected");
    server->getAdvertising()->start();
  }
  void onDisconnect(BLEServer *server) override {
    bleConnected = false;
    Serial.println("[BLE] central disconnected");
    server->startAdvertising();
  }
};

class BleRxCallbacks : public BLECharacteristicCallbacks {
  void onWrite(BLECharacteristic *characteristic) override {
    if (bleRxQueue == nullptr) return;
    std::string value = characteristic->getValue();
    for (size_t i = 0; i < value.size(); i++) {
      uint8_t byteIn = static_cast<uint8_t>(value[i]);
      // 队列满时丢弃，避免阻塞蓝牙任务
      xQueueSend(bleRxQueue, &byteIn, 0);
    }
  }
};

// ---------------------------------------------------------------- 状态灯

static void updateStatusLed(uint32_t now) {
  if (ledOverridden) return;
  if (buttonFlashUntil != 0 && now < buttonFlashUntil) return;
  buttonFlashUntil = 0;
  bool connected = bleConnected || sppConnected;
  // 板载灯由 LEDC 通道 2 驱动，不再用 digitalWrite（会与 PWM 抢引脚）
  ledcWrite(PWM_CH_LED, connected ? 24 : ((now / 500) % 2 ? 8 : 0));
}

// ---------------------------------------------------------------- 流测试

static void updateStream(uint32_t now) {
  if (!streaming) return;
  if (now - lastStreamAt < streamIntervalMs) return;
  lastStreamAt = now;
  if (streamTransport == TR_BLE && !bleConnected) return;
  if (streamTransport == TR_SPP && !sppConnected) return;

  // 生成一条正弦轨迹 + 缓慢切换的按键位，用于 App 监视器/手柄联调
  float phase = static_cast<float>(now % 4000) / 4000.0f;
  int16_t leftX = static_cast<int16_t>(sinf(phase * 2.0f * PI) * 900);
  int16_t leftY = static_cast<int16_t>(cosf(phase * 2.0f * PI) * 900);
  int16_t rightX = static_cast<int16_t>(sinf(phase * 4.0f * PI) * 500);
  int16_t rightY = static_cast<int16_t>(cosf(phase * 4.0f * PI) * 500);
  uint16_t buttons = ((now / 1000) % 4 == 0) ? BTN_A : 0;

  uint8_t payload[10];
  payload[0] = static_cast<uint8_t>(leftX & 0xFF);
  payload[1] = static_cast<uint8_t>((leftX >> 8) & 0xFF);
  payload[2] = static_cast<uint8_t>(leftY & 0xFF);
  payload[3] = static_cast<uint8_t>((leftY >> 8) & 0xFF);
  payload[4] = static_cast<uint8_t>(rightX & 0xFF);
  payload[5] = static_cast<uint8_t>((rightX >> 8) & 0xFF);
  payload[6] = static_cast<uint8_t>(rightY & 0xFF);
  payload[7] = static_cast<uint8_t>((rightY >> 8) & 0xFF);
  payload[8] = static_cast<uint8_t>(buttons & 0xFF);
  payload[9] = static_cast<uint8_t>((buttons >> 8) & 0xFF);
  sendFrame(streamTransport, CMD_CONTROL_FRAME, payload, sizeof(payload));
  stats.streamFrames++;
}

// ---------------------------------------------------------------- 安全超时

static void updateSafety(uint32_t now) {
  if (!safetyEnabled) return;
  if (lastControlAt == 0) return;
  if (now - lastControlAt > safetyMs) {
    if (outA != 0 || outB != 0) {
      outA = 0;
      outB = 0;
      applyOutputs();
      Serial.println("[SAFE] control timeout, outputs cleared");
    }
    lastControlAt = now;
  }
}

// ---------------------------------------------------------------- 初始化

static void printBootInfo() {
  Serial.println();
  Serial.println("==============================================");
  Serial.println(" BUC debug bridge / Bluetooth Universal Ctrl");
  Serial.println("==============================================");
  Serial.printf("chip      : %s rev%d, %d cores\n", ESP.getChipModel(), ESP.getChipRevision(),
                ESP.getChipCores());
  Serial.printf("flash     : %u MB, sdk %s\n", ESP.getFlashChipSize() / (1024 * 1024),
                ESP.getSdkVersion());
  Serial.printf("heap      : %u bytes free\n", ESP.getFreeHeap());
  uint8_t mac[6] = {0};
  esp_read_mac(mac, ESP_MAC_BT);
  Serial.printf("bt mac    : %02X:%02X:%02X:%02X:%02X:%02X\n", mac[0], mac[1], mac[2], mac[3],
                mac[4], mac[5]);
  Serial.printf("ble name  : %s (NUS)\n", DEVICE_NAME);
  Serial.printf("spp name  : %s\n", DEVICE_NAME);
  Serial.printf("outputs   : GPIO%d / GPIO%d, led GPIO%d\n", PIN_OUT_A, PIN_OUT_B, PIN_LED);
  Serial.printf("safety    : %ums\n", safetyMs);
  Serial.println("type HELP for commands");
  Serial.println();
}

static void setupBle() {
  BLEDevice::init(DEVICE_NAME);
  BLEServer *server = BLEDevice::createServer();
  server->setCallbacks(new BleServerCallbacks());

  BLEService *service = server->createService(NUS_SERVICE_UUID);
  BLECharacteristic *rx = service->createCharacteristic(
      NUS_RX_UUID, BLECharacteristic::PROPERTY_WRITE | BLECharacteristic::PROPERTY_WRITE_NR);
  rx->setCallbacks(new BleRxCallbacks());

  txCharacteristic = service->createCharacteristic(
      NUS_TX_UUID, BLECharacteristic::PROPERTY_NOTIFY);
  txCharacteristic->addDescriptor(new BLE2902());

  service->start();
  BLEAdvertising *advertising = BLEDevice::getAdvertising();
  advertising->addServiceUUID(NUS_SERVICE_UUID);
  advertising->setScanResponse(true);
  advertising->setMinPreferred(0x06);
  advertising->setMinPreferred(0x12);
  BLEDevice::startAdvertising();
  Serial.println("[BLE] advertising as BUC-ESP32 (NUS)");
}

void setup() {
  Serial.begin(115200);
  delay(200);

  ledcSetup(PWM_CH_A, PWM_FREQ, PWM_RESOLUTION);
  ledcAttachPin(PIN_OUT_A, PWM_CH_A);
  ledcSetup(PWM_CH_B, PWM_FREQ, PWM_RESOLUTION);
  ledcAttachPin(PIN_OUT_B, PWM_CH_B);
  ledcSetup(PWM_CH_LED, PWM_FREQ, PWM_RESOLUTION);
  ledcAttachPin(PIN_LED, PWM_CH_LED);
  ledcWrite(PWM_CH_A, 0);
  ledcWrite(PWM_CH_B, 0);
  ledcWrite(PWM_CH_LED, 8);

  printBootInfo();

  bleRxQueue = xQueueCreate(512, sizeof(uint8_t));

  SerialBT.begin(DEVICE_NAME);
  Serial.println("[SPP] started, discoverable as BUC-ESP32");

  setupBle();

  Serial.println("[READY] connect with the app: BLE profile 'BLE NUS' or classic SPP");
}

void loop() {
  uint32_t now = millis();

  // USB 串口
  while (Serial.available() > 0) {
    channels[TR_SERIAL].bytes.push_back(static_cast<uint8_t>(Serial.read()));
  }

  // 经典蓝牙
  static bool sppWasConnected = false;
  sppConnected = SerialBT.connected(0);
  if (sppConnected != sppWasConnected) {
    sppWasConnected = sppConnected;
    Serial.printf("[SPP] %s\n", sppConnected ? "connected" : "disconnected");
  }
  while (SerialBT.available() > 0) {
    channels[TR_SPP].bytes.push_back(static_cast<uint8_t>(SerialBT.read()));
  }

  // BLE：从队列搬到缓冲区
  uint8_t byteIn = 0;
  int drained = 0;
  while (xQueueReceive(bleRxQueue, &byteIn, 0) == pdTRUE && drained < 512) {
    channels[TR_BLE].bytes.push_back(byteIn);
    drained++;
  }

  for (int i = 0; i < TR_COUNT; i++) {
    pumpChannel(static_cast<Transport>(i));
  }

  updateStream(now);
  updateSafety(now);
  updateStatusLed(now);

  delay(1);
}
