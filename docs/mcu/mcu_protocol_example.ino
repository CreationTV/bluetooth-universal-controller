/*
 * 蓝牙通用控制终端 —— MCU 端参考实现（Arduino / C++）
 *
 * 配套文档：docs/PROTOCOL.md
 * 帧格式：AA 55 | ver | seq(LE) | cmd | len(LE) | payload | crc16(LE)
 * CRC：CRC-16/MODBUS，覆盖 ver..payload
 *
 * 功能：
 *  - 流式组包（帧头重同步、长度限制、CRC 校验）
 *  - 0x10 控制帧：解析 4 个摇杆轴与按键位，映射到两路舵机 / 两路电机与 LED
 *  - 0x01 心跳：每 5 秒回一次 DeviceStatus（0x81）
 *  - 0x11 停止：立即停电机、回 ACK
 *
 * 适配说明：
 *  - 通过任何串口（HC-05 / HM-10 透传）与 App 通信；App 侧选对应 Profile。
 *  - 摇杆值域 -1000..1000，y 轴正方向为“上”。
 */

#include <Arduino.h>

// ---------------- 协议常量 ----------------
static const uint8_t SOF0 = 0xAA;
static const uint8_t SOF1 = 0x55;
static const uint8_t PROTOCOL_VERSION = 0x01;

static const uint8_t CMD_HEARTBEAT = 0x01;
static const uint8_t CMD_CONTROL_FRAME = 0x10;
static const uint8_t CMD_STOP = 0x11;
static const uint8_t CMD_ACK = 0x80;
static const uint8_t CMD_DEVICE_STATUS = 0x81;

static const uint16_t MAX_PAYLOAD = 64;
static const uint8_t CONTROL_PAYLOAD_SIZE = 10;

// 按钮位（与 App 默认布局一致）
static const uint16_t BTN_A = 1 << 0;
static const uint16_t BTN_B = 1 << 1;
static const uint16_t BTN_X = 1 << 2;
static const uint16_t BTN_Y = 1 << 3;
static const uint16_t BTN_L1 = 1 << 4;
static const uint16_t BTN_R1 = 1 << 5;
static const uint16_t DPAD_UP = 1 << 8;
static const uint16_t DPAD_DOWN = 1 << 9;
static const uint16_t DPAD_LEFT = 1 << 10;
static const uint16_t DPAD_RIGHT = 1 << 11;

// ---------------- 引脚（按板子改） ----------------
static const uint8_t PIN_SERVO_LEFT = 9;
static const uint8_t PIN_SERVO_RIGHT = 10;
static const uint8_t PIN_MOTOR_PWM = 5;
static const uint8_t PIN_MOTOR_DIR = 6;
static const uint8_t PIN_LED = 13;

// ---------------- CRC-16/MODBUS ----------------
static uint16_t crc16Modbus(const uint8_t *data, size_t length) {
  uint16_t crc = 0xFFFF;
  for (size_t i = 0; i < length; i++) {
    crc ^= (uint16_t)data[i];
    for (uint8_t bit = 0; bit < 8; bit++) {
      if (crc & 0x0001) {
        crc = (crc >> 1) ^ 0xA001;
      } else {
        crc >>= 1;
      }
    }
  }
  return crc;
}

// ---------------- 接收状态机 ----------------
enum RxState { RX_SOF0, RX_SOF1, RX_HEADER, RX_PAYLOAD, RX_CRC };

static RxState rxState = RX_SOF0;
static uint8_t header[6];       // ver, seq(2), cmd, len(2)
static uint8_t headerLen = 0;
static uint8_t payload[MAX_PAYLOAD];
static uint16_t payloadLen = 0;
static uint16_t expectedLen = 0;
static uint8_t crcBytes[2];
static uint8_t crcLen = 0;

static uint16_t outSequence = 1;

// ---------------- 发送 ----------------
static void writeFrame(uint8_t command, const uint8_t *payloadData, uint16_t length) {
  uint8_t frame[10 + MAX_PAYLOAD];
  uint16_t index = 0;
  frame[index++] = SOF0;
  frame[index++] = SOF1;
  frame[index++] = PROTOCOL_VERSION;
  frame[index++] = (uint8_t)(outSequence & 0xFF);
  frame[index++] = (uint8_t)((outSequence >> 8) & 0xFF);
  frame[index++] = command;
  frame[index++] = (uint8_t)(length & 0xFF);
  frame[index++] = (uint8_t)((length >> 8) & 0xFF);
  for (uint16_t i = 0; i < length; i++) {
    frame[index++] = payloadData[i];
  }
  uint16_t crc = crc16Modbus(frame + 2, 6 + length);
  frame[index++] = (uint8_t)(crc & 0xFF);
  frame[index++] = (uint8_t)((crc >> 8) & 0xFF);
  Serial.write(frame, index);
  outSequence++;
}

static void sendAck(uint16_t ackedSequence) {
  uint8_t data[2] = { (uint8_t)(ackedSequence & 0xFF), (uint8_t)((ackedSequence >> 8) & 0xFF) };
  writeFrame(CMD_ACK, data, 2);
}

static void sendDeviceStatus() {
  // 状态位：bit0 运行中、bit1 急停、bit2 电机转动
  uint8_t status = 0x01;
  uint8_t data[3];
  data[0] = status;
  data[1] = 0x00;  // 电压低字节（示例固定值）
  data[2] = 0x00;
  writeFrame(CMD_DEVICE_STATUS, data, 3);
}

// ---------------- 执行器 ----------------
static bool emergencyStopped = false;

static int16_t readInt16LE(const uint8_t *data) {
  return (int16_t)((uint16_t)data[0] | ((uint16_t)data[1] << 8));
}

static void applyStop() {
  emergencyStopped = true;
  analogWrite(PIN_MOTOR_PWM, 0);
  digitalWrite(PIN_MOTOR_DIR, LOW);
  digitalWrite(PIN_LED, LOW);
}

static void applyControl(const uint8_t *data) {
  int16_t leftX = readInt16LE(data + 0);
  int16_t leftY = readInt16LE(data + 2);
  int16_t rightX = readInt16LE(data + 4);
  int16_t rightY = readInt16LE(data + 6);
  uint16_t buttons = (uint16_t)data[8] | ((uint16_t)data[9] << 8);

  if (emergencyStopped) {
    // 只有显式的重启命令（这里用 A+B 同时按下）才解除急停
    if ((buttons & (BTN_A | BTN_B)) == (BTN_A | BTN_B)) {
      emergencyStopped = false;
    } else {
      return;
    }
  }

  // 左摇杆 X → 舵机 1（-1000..1000 → 0..180）
  long servoLeft = map((long)leftX, -1000, 1000, 0, 180);
  long servoRight = map((long)rightY, -1000, 1000, 0, 180);
  // 没有 Servo 库时用 PWM 模拟，实际项目请替换为 Servo.write()
  analogWrite(PIN_SERVO_LEFT, map(servoLeft, 0, 180, 0, 255));
  analogWrite(PIN_SERVO_RIGHT, map(servoRight, 0, 180, 0, 255));

  // 右摇杆 Y → 电机速度与方向
  int16_t speed = (int16_t)constrain((long)rightY * 255 / 1000, -255, 255);
  digitalWrite(PIN_MOTOR_DIR, speed >= 0 ? HIGH : LOW);
  analogWrite(PIN_MOTOR_PWM, (uint8_t)abs(speed));

  digitalWrite(PIN_LED, (buttons & (BTN_A | BTN_X)) ? HIGH : LOW);
  (void)leftY;
}

// ---------------- 帧分发 ----------------
static uint16_t currentSequence = 0;

static void handleFrame(uint8_t command, const uint8_t *data, uint16_t length) {
  switch (command) {
    case CMD_CONTROL_FRAME:
      if (length == CONTROL_PAYLOAD_SIZE) {
        applyControl(data);
        sendAck(currentSequence);
      }
      break;
    case CMD_HEARTBEAT:
      sendAck(currentSequence);
      break;
    case CMD_STOP:
      applyStop();
      sendAck(currentSequence);
      break;
    default:
      break;
  }
}

// ---------------- 接收解析 ----------------
static void feedByte(uint8_t byteIn) {
  switch (rxState) {
    case RX_SOF0:
      if (byteIn == SOF0) {
        rxState = RX_SOF1;
      }
      break;

    case RX_SOF1:
      if (byteIn == SOF1) {
        rxState = RX_HEADER;
        headerLen = 0;
      } else {
        rxState = (byteIn == SOF0) ? RX_SOF1 : RX_SOF0;
      }
      break;

    case RX_HEADER:
      header[headerLen++] = byteIn;
      if (headerLen == 6) {
        expectedLen = (uint16_t)header[4] | ((uint16_t)header[5] << 8);
        if (expectedLen > MAX_PAYLOAD) {
          // 伪帧头：丢弃并重新找起点
          rxState = RX_SOF0;
          break;
        }
        currentSequence = (uint16_t)header[1] | ((uint16_t)header[2] << 8);
        payloadLen = 0;
        crcLen = 0;
        rxState = expectedLen == 0 ? RX_CRC : RX_PAYLOAD;
      }
      break;

    case RX_PAYLOAD:
      payload[payloadLen++] = byteIn;
      if (payloadLen == expectedLen) {
        rxState = RX_CRC;
      }
      break;

    case RX_CRC:
      crcBytes[crcLen++] = byteIn;
      if (crcLen == 2) {
        uint8_t buffer[6 + MAX_PAYLOAD];
        for (uint8_t i = 0; i < 6; i++) buffer[i] = header[i];
        for (uint16_t i = 0; i < expectedLen; i++) buffer[6 + i] = payload[i];
        uint16_t computed = crc16Modbus(buffer, 6 + expectedLen);
        uint16_t received = (uint16_t)crcBytes[0] | ((uint16_t)crcBytes[1] << 8);
        if (computed == received) {
          handleFrame(header[3], payload, expectedLen);
        }
        rxState = RX_SOF0;
      }
      break;
  }
}

// ---------------- 初始化 ----------------
static unsigned long lastStatusAt = 0;

void setup() {
  Serial.begin(115200);
  pinMode(PIN_MOTOR_PWM, OUTPUT);
  pinMode(PIN_MOTOR_DIR, OUTPUT);
  pinMode(PIN_LED, OUTPUT);
  pinMode(PIN_SERVO_LEFT, OUTPUT);
  pinMode(PIN_SERVO_RIGHT, OUTPUT);
  applyStop();
  emergencyStopped = false;
  lastStatusAt = millis();
}

void loop() {
  while (Serial.available() > 0) {
    feedByte((uint8_t)Serial.read());
  }
  unsigned long now = millis();
  if (now - lastStatusAt >= 5000) {
    lastStatusAt = now;
    sendDeviceStatus();
  }
}
