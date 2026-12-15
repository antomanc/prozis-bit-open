#include <Arduino.h>
#include <driver/gpio.h>

// Battery-powered scale: keep green (GPIO19) out of every driven pair.
constexpr int pins[] = {22, 23, 18, 21};
constexpr int inputs[] = {18, 19, 21, 22, 23};
constexpr uint32_t expected = 0x2ba01477;
int clk, dio, edges;
bool attached, weak, mismatch, slow;

void releaseBus() {
  attached = false;
  for (int p : inputs)
    pinMode(p, INPUT);
}

void drive(int pin, bool high) {
  if (mismatch)
    return;
  if (weak) {
    pinMode(pin, high ? INPUT_PULLUP : INPUT_PULLDOWN);
  } else {
    gpio_set_level((gpio_num_t)pin, high);
    gpio_set_direction((gpio_num_t)pin, GPIO_MODE_INPUT_OUTPUT);
  }
  delayMicroseconds(slow ? 20 : (weak ? 12 : 2));
  ++edges;
  if (!weak && digitalRead(pin) != high) {
    mismatch = true;
    releaseBus();
    Serial.printf("conflict pin=%d requested=%d step=%d\n", pin, high, edges);
  }
}

bool cycle() {
  bool bit = digitalRead(dio);
  drive(clk, true);
  drive(clk, false);
  return bit;
}

void sendBits(uint32_t value, int count) {
  while (count--) {
    drive(dio, value & 1);
    cycle();
    value >>= 1;
  }
}

uint32_t receive(int count) {
  uint32_t value = 0;
  for (int i = 0; i < count; ++i)
    value |= uint32_t(cycle()) << i;
  return value;
}

// Request nibble: APnDP, RnW, A2, A3 (LSB first).
int transfer(unsigned req, uint32_t &value) {
  for (int retry = 0; retry < 32; ++retry) {
    sendBits(0x81 | (req << 1) | (__builtin_parity(req) << 5), 8);
    pinMode(dio, INPUT_PULLUP);
    cycle();
    int ack = receive(3);
    if (ack == 1 && (req & 2)) {
      value = receive(32);
      if (cycle() != __builtin_parity(value))
        ack = 8;
    }
    cycle();
    if (ack == 1 && !(req & 2)) {
      sendBits(value, 32);
      sendBits(__builtin_parity(value), 1);
    }
    sendBits(0, 8);
    if (mismatch)
      return 9;
    if (ack != 2)
      return ack;
  }
  return 2;
}

void connectPair(int c, int d, bool passive) {
  releaseBus();
  edges = 0;
  mismatch = false;
  clk = c;
  dio = d;
  weak = passive;
  for (int p : {clk, dio})
    gpio_set_drive_capability((gpio_num_t)p, GPIO_DRIVE_CAP_0);
  drive(clk, false);
  sendBits(~0u, 32);
  sendBits(~0u, 32);
  if (!slow)
    sendBits(0xe79e, 16);
  sendBits(~0u, 32);
  sendBits(~0u, 32);
  sendBits(0, 8);
  uint32_t id = 0;
  int ack = transfer(2, id);
  if (mismatch)
    ack = 9;
  Serial.printf("CLK=%d DIO=%d ACK=%d ID=%08x\n", c, d, ack, id);
  attached = ack == 1 && id == expected;
  if (!attached)
    releaseBus();
}

void setup() {
  Serial.begin(115200);
  releaseBus();
}

void loop() {
  if (!Serial.available()) {
    delay(1);
    return;
  }
  String line = Serial.readStringUntil('\n');
  unsigned req, value;
  if (line != "off" && !line.startsWith("x "))
    slow = line.startsWith("slow");
  if (line == "matrix") {
    // Weak bias only. Correlated logic levels do not establish continuity.
    releaseBus();
    Serial.println("source time_us 18 19 21 22 23");
    for (int source : inputs) {
      for (int p : inputs)
        pinMode(p, INPUT_PULLDOWN);
      delay(150);
      releaseBus();
      pinMode(source, INPUT_PULLUP);
      uint32_t start = micros();
      for (unsigned t : {20, 200, 2000, 20000, 100000}) {
        while (micros() - start < t)
          delayMicroseconds(2);
        unsigned elapsed = micros() - start;
        uint32_t levels = GPIO.in;
        Serial.printf("%d %u", source, elapsed);
        for (int p : inputs)
          Serial.printf(" %u", (levels >> p) & 1);
        Serial.println();
      }
      releaseBus();
    }
  } else if (line == "pins") {
    releaseBus();
    for (int p : inputs) {
      Serial.printf("%d:", p);
      for (int mode : {INPUT, INPUT_PULLUP, INPUT_PULLDOWN}) {
        pinMode(p, mode);
        delay(3);
        int ones = 0;
        for (int i = 0; i < 100; ++i) {
          ones += digitalRead(p);
          delayMicroseconds(50);
        }
        Serial.printf(" %d", ones);
      }
      pinMode(p, INPUT);
      Serial.println();
    }
  } else if (line == "probe" || line == "scan" || line == "slow") {
    for (int c : pins)
      for (int d : pins)
        if (c != d) {
          connectPair(c, d, line == "probe");
          releaseBus();
          if (mismatch) {
            Serial.println("END");
            return;
          }
        }
  } else if (sscanf(line.c_str() + (slow ? 4 : 0), "link %u %u", &req,
                    &value) == 2) {
    releaseBus();
    for (int c : pins)
      for (int d : pins)
        if (c == req && d == value && c != d)
          connectPair(c, d, false);
  } else if (line == "off") {
    releaseBus();
  } else if (attached && sscanf(line.c_str(), "x %x %x", &req, &value) == 2 &&
             req < 16) {
    int ack = transfer(req, value);
    Serial.printf("%d %08x\n", ack, value);
    return;
  } else {
    Serial.println("ERR");
  }
  Serial.println("END");
}
