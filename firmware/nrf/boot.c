#include "bit.h"
#include "owner.h"
#include "sha256.h"
#include "uECC.h"

struct header {
  uint32_t magic, address, length, version;
  uint8_t hash[32], sig[64];
};
#define HEADER(addr) ((const struct header *)((addr) + SLOT - 128))
static void digest(const void *src, unsigned n, uint8_t *hash) {
  sha256_context_t ctx;
  sha256_init(&ctx);
  sha256_update(&ctx, src, n);
  sha256_final(&ctx, hash, 0);
}
static uint32_t valid(uint32_t addr) {
  const struct header *h = HEADER(addr);
  const uint32_t *v = (const uint32_t *)addr;
  if (h->magic != 0x31544942 || h->address != APP || h->length < 192 ||
      h->length > SLOT - 128 || v[0] != 0x20005fc0 || v[1] < APP ||
      v[1] >= APP + h->length || !(v[1] & 1))
    return 0;
  // Reject hidden payloads in the unsigned gap between code and manifest.
  for (uint32_t i = h->length; i < SLOT - 128; i++)
    if (*(const uint8_t *)(addr + i) != 0xff)
      return 0;
  uint8_t hash[32];
  digest(v, h->length, hash);
  if (memcmp(hash, h->hash, 32))
    return 0;
  digest(h, 48, hash);
  return uECC_verify(owner, hash, 32, h->sig, uECC_secp256r1()) ? h->version
                                                                : 0;
}
static void ready(void) {
  while (!NRF_NVMC->READY) {
  }
}
static void install(void) {
  // Signed staging stays intact across power failure. Copy the manifest last.
  for (uint32_t page = 0; page < SLOT; page += PAGE) {
    if (!memcmp((void *)(APP + page), (void *)(STAGE + page), PAGE))
      continue;
    NRF_NVMC->CONFIG = 2;
    ready();
    NRF_NVMC->ERASEPAGE = APP + page;
    ready();
    NRF_NVMC->CONFIG = 1;
    ready();
    for (uint32_t i = page; i < page + PAGE; i += 4) {
      uint32_t value = *(const uint32_t *)(STAGE + i);
      if (value != 0xffffffff) {
        *(volatile uint32_t *)(APP + i) = value;
        ready();
      }
    }
    NRF_NVMC->CONFIG = 0;
    ready();
  }
}
static uint32_t page[PAGE / 4], offset, version;
enum phase { IDLE, RECEIVE, ERASE, WRITE, DONE, ERROR };
static enum phase phase;
static uint32_t last_command, restart;
static void publish(void) {
  uint32_t info[] = {0x31554644, phase, offset, version};
  status(info, sizeof info);
}
void flash_event(bool good) {
  if (!good)
    phase = ERROR;
  else if (phase == ERASE) {
    phase = WRITE;
    if (sd_flash_write((uint32_t *)(STAGE + offset - PAGE), page, PAGE / 4))
      phase = ERROR;
  } else if (phase == WRITE)
    phase = offset == SLOT ? DONE : RECEIVE;
  publish();
}
void command(const uint8_t *data, unsigned len) {
  if (restart || phase == ERASE || phase == WRITE)
    return;
  last_command = now;
  if (len == 5 && !memcmp(data, "begin", 5)) {
    offset = 0;
    phase = RECEIVE;
    publish();
    return;
  }
  if (len == 4 && !memcmp(data, "boot", 4)) {
    restart = now + MS(350);
    return;
  }
  if (len != 20 || phase != RECEIVE)
    return;
  uint32_t pos;
  memcpy(&pos, data, 4);
  if (pos != offset || offset >= SLOT) {
    phase = ERROR;
    publish();
    return;
  }
  memcpy(&page[(offset % PAGE) / 4], data + 4, 16);
  offset += 16;
  if (offset % PAGE == 0) {
    phase = ERASE;
    if (sd_flash_page_erase((STAGE + offset - PAGE) / PAGE))
      phase = ERROR;
    publish();
  }
}
// Do not advertise a transient recovery service during an ordinary wake.
static bool held_on_boot(void) {
  if (!DOWN)
    return false;
  SysTick->LOAD = 64000 - 1;
  SysTick->VAL = 0;
  SysTick->CTRL = 5;
  unsigned elapsed = 0;
  while (DOWN && elapsed < 1800) {
    if (SysTick->CTRL & SysTick_CTRL_COUNTFLAG_Msk)
      elapsed++;
  }
  SysTick->CTRL = 0;
  return elapsed == 1800;
}
static void jump(void) {
  REQUIRE(sd_softdevice_vector_table_base_set(APP));
  // Start before transferring control, including for a broken reset handler.
  if (!NRF_WDT->RUNSTATUS) {
    NRF_WDT->CONFIG = 1;
    NRF_WDT->CRV = 32768 * 8;
    NRF_WDT->RREN = 1;
    NRF_WDT->TASKS_START = 1;
  }
  NRF_WDT->RR[0] = 0x6e524635;
  uint32_t *v = (uint32_t *)APP;
  __asm volatile("msr msp,%0\n bx %1" ::"r"(v[0]), "r"(v[1]) : "memory");
  __builtin_unreachable();
}
void run(void) {
  uint32_t reset = NRF_POWER->RESETREAS;
  DEBUG[13] = reset;
  NRF_POWER->RESETREAS = reset;
  bool rescue = NRF_POWER->GPREGRET == 0xd1 || (reset & 2);
  NRF_POWER->GPREGRET = 0;
  version = valid(APP);
  uint32_t candidate = valid(STAGE);
  DEBUG[8] = version;
  DEBUG[9] = candidate;
  // Never accept a pre-confirmed staging slot. This word is outside the
  // signature.
  bool trial = candidate > version &&
               *(const uint32_t *)(STAGE + SLOT - 16) == 0xffffffff;
  if (trial) {
    led(BLUE);
    install();
    version = valid(APP);
    if (version == candidate)
      jump();
  }
  bool trusted = version && *CONFIRM == HEALTHY;
  if (trusted && !rescue && !held_on_boot())
    jump();
  radio_init("Bit Recovery");
  publish();
  uint32_t idle = 0;
  for (;;) {
    NRF_WDT->RR[0] = 0x6e524635;
    poll();
    if (restart && now >= restart)
      reboot(0);
    if (connected)
      idle = now;
    if (connected && now - last_command > SEC(120))
      reboot(0);

    if (trusted && now - idle > SEC(90) && !DOWN)
      reboot(0);
    if (!trusted && now - idle > SEC(180) && !DOWN)
      sleep_off();

    led(phase == ERROR ? RED : ((now % 128) < 10 ? BLUE : 0));
    wait_event();
  }
}
