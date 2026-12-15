#include <stdint.h>

#define REG(address) (*(volatile uint32_t *)(address))

static void reset(void) {
  REG(0x20000000) = 0x42495431;
  REG(0x20000004) = 0;
  // SysTick, 64 MHz core clock, 100 ms period.
  REG(0xe000e014) = 6399999;
  REG(0xe000e018) = 0;
  REG(0xe000e010) = 5;
  for (;;) {
    if (REG(0xe000e010) & (1u << 16))
      ++REG(0x20000004);
  }
}

__attribute__((section(".vectors"))) const uintptr_t vectors[] = {
    0x20006000, (uintptr_t)reset};
