#include <stdint.h>

#define REG(a) (*(volatile uint32_t *)(a))
#define CNF(n) REG(0x50000700u + 4u * (n))
#define SET REG(0x50000508)
#define CLR REG(0x5000050c)
#define IN REG(0x50000510)
#define SCK (1u << 14)
#define DATA (1u << 13)
#define LEDS (7u << 7)
#define BUTTON (1u << 10)

struct report {
  uint32_t magic, ms, input, presses, lows, highs;
  uint32_t pulses, samples, last_ms, interval, high_after;
  int32_t raw;
  uint32_t led_test, led_start, previous;
};
#define R (*(volatile struct report *)0x20001000)

static void delay_half(void) {
  for (volatile int i = 0; i < 10; ++i)
    __asm volatile("nop");
}

static void sample(void) {
  uint32_t value = 0;
  unsigned pulses = R.pulses;
  if (pulses < 25 || pulses > 27)
    pulses = 25;
  for (unsigned i = 0; i < pulses; ++i) {
    SET = SCK;
    delay_half();
    if (i < 24)
      value = (value << 1) | !!(IN & DATA);
    CLR = SCK;
    delay_half();
  }
  R.high_after += !!(IN & DATA);
  R.raw = (int32_t)(value << 8) >> 8;
  R.interval = R.ms - R.last_ms;
  R.last_ms = R.ms;
  ++R.samples;
}

static void reset(void) {
  __asm volatile("cpsid i");
  for (unsigned i = 0; i < sizeof R; i += 4)
    REG(0x20001000u + i) = 0;
  SET = LEDS | (1u << 6) | SCK;
  for (unsigned i = 6; i <= 9; ++i)
    CNF(i) = 3;
  CNF(10) = 12;
  CNF(12) = 0;
  CNF(13) = 0;
  CNF(14) = 3;
  R.pulses = 25;
  R.previous = BUTTON;
  R.magic = 0x42495432;
  REG(0xe000e014) = 63999;
  REG(0xe000e018) = 0;
  REG(0xe000e010) = 5;
  for (;;) {
    if (!(REG(0xe000e010) & (1u << 16)))
      continue;
    ++R.ms;
    if (R.ms == 10)
      CLR = SCK;
    uint32_t in = IN;
    R.input = in;
    R.highs |= in;
    R.lows |= ~in;
    if (R.ms % 20 == 0) {
      if ((R.previous & BUTTON) && !(in & BUTTON))
        ++R.presses;
      R.previous = in;
    }
    if (R.ms > 20 && !(in & DATA))
      sample();
    if (R.led_test == 1) {
      R.led_start = R.ms;
      R.led_test = 2;
    }
    if (R.led_test == 2) {
      unsigned t = R.ms - R.led_start;
      unsigned group = t / 3000;
      unsigned phase = t % 3000;
      if (group >= 3) {
        SET = LEDS;
        R.led_test = 0;
      } else if (phase < (group + 1) * 600 && phase % 600 < 300) {
        CLR = 1u << (group + 7);
      } else
        SET = LEDS;
    }
  }
}

__attribute__((section(".vectors")))
const uintptr_t vectors[] = {0x20006000, (uintptr_t)reset};
