#include "bit.h"
#include "measure.h"

static Measure scale;
static uint32_t confirm = HEALTHY, quiet_since, zero_at, shutdown_at, next_temp;
static int32_t temperature, raw, anchor;
static bool stable, charging;
static uint32_t last_charge_change;
static unsigned consecutive;
static bool healthy(void) { return *CONFIRM == HEALTHY; }

static uint32_t activity, pressed, feedback, next_bat, last_sample, last_send,
    dfu_at;
static bool streaming, tare, was_down, ignore_press, off_requested;
static int32_t last_g, reference;
static uint16_t mv;
static uint8_t battery = 255;
static unsigned channel, settle, errors;
struct settings {
  uint32_t magic, generation;
  int32_t factor;
  uint32_t check;
};
static struct settings pending;
static const struct settings *current;
static unsigned writing;
#define A ((const struct settings *)0x2b000)
#define B ((const struct settings *)0x2c000)
static uint32_t checksum(const struct settings *s) {
  return s->generation ^ s->magic ^ (uint32_t)s->factor ^ 0xab36713c;
}
static bool valid(const struct settings *s) {
  return s->magic == 0xca1b0001 && s->check == checksum(s) &&
         s->factor >= -100000000 && s->factor <= 100000000 &&
         magnitude(s->factor) > 10000;
}
static const struct settings *dest(void) { return current == A ? B : A; }
static int32_t factor(void) { return current ? current->factor : 1077115; }
static void calibrate(uint16_t mass) {
  if (writing || !stable || errors || now - last_sample > MS(500) ||
      mass < 10 || mass > 10000 || !zero_at || now - zero_at > SEC(120) ||
      !healthy() || battery <= 10 || battery == 255)
    return;
  int64_t slope = (int64_t)(scale.filtered - scale.zero) * 1000 / mass;
  if (slope > 100000000 || slope < -100000000)
    return;
  pending = (struct settings){0xca1b0001, current ? current->generation + 1 : 1,
                              slope, 0};
  pending.check = checksum(&pending);
  if (valid(&pending) && !sd_flash_page_erase((uintptr_t)dest() / PAGE)) {
    writing = 1;
    zero_at = 0;
  }
}
void flash_event(bool good) {
  if (writing == 3) {
    writing = 0;
    if (!good || !healthy())
      reboot(0xd1);
    return;
  }
  if (good && writing == 1 &&
      sd_flash_write((uint32_t *)dest(), (uint32_t *)&pending, 4) == 0) {
    writing = 2;
    return;
  }
  if (good && writing == 2 && valid(dest())) {
    current = dest();
    feedback = now + SEC(1);
  }
  writing = 0;
}
static void sensor_init(void) {
  // Hardware raises and lowers SCK independently of radio preemption.
  NRF_TIMER1->PRESCALER = 4;
  NRF_TIMER1->CC[0] = 1;
  NRF_TIMER1->CC[1] = 4;
  NRF_TIMER1->SHORTS = (1 << 1) | (1 << 9);
  REQUIRE(sd_ppi_channel_assign(0, &NRF_TIMER1->EVENTS_COMPARE[0],
                                &NRF_GPIOTE->TASKS_SET[0]));
  REQUIRE(sd_ppi_channel_assign(1, &NRF_TIMER1->EVENTS_COMPARE[1],
                                &NRF_GPIOTE->TASKS_CLR[0]));
  REQUIRE(sd_ppi_channel_enable_set(3));
  NRF_GPIOTE->CONFIG[0] = 3 | (14 << 8) | (3 << 16);
}
static int32_t read_adc(unsigned n) {
  uint32_t bits = 0;
  for (unsigned i = 0; i < n; i++) {
    NRF_TIMER1->EVENTS_COMPARE[1] = 0;
    NRF_TIMER1->TASKS_START = 1;
    unsigned limit = 8000;
    while (!NRF_TIMER1->EVENTS_COMPARE[1] && --limit) {
    }
    if (!limit)
      return INT32_MIN;
    if (i < 24)
      bits = (bits << 1) | !!(GPIO->IN & DOUT);
  }
  return (int32_t)(bits << 8) >> 8;
}
static void sample(void) {
  if (GPIO->IN & DOUT) {
    if (now - last_sample > SEC(2)) {
      errors++;
      consecutive = 0;
      last_sample = now;
      NRF_GPIOTE->TASKS_SET[0] = 1;
      for (volatile int i = 0; i < 2000; i++)
        __NOP();
      NRF_GPIOTE->TASKS_CLR[0] = 1;
      settle = 2;
      channel = 25;
    }
    return;
  }
  unsigned next = now >= next_bat ? 26 : 27;
  if (channel == 26 && !settle)
    next = 27;
  int32_t x = read_adc(next);
  DEBUG[10] = x;
  DEBUG[11]++;
  DEBUG[12] = channel;
  if (x == INT32_MIN || !(GPIO->IN & DOUT) || x >= 8388606 || x <= -8388607) {
    errors++;
    consecutive = 0;
    return;
  }
  last_sample = now;
  errors = 0;
  if (settle)
    settle--;
  else if (channel == 26) {
    // HX712 internal 18.5:1 divider. Provisional AVDD = 3.3 V.
    mv = ((int64_t)x * 30525) >> 23;
    battery = mv < 2600 || mv > 4500 ? 255
              : mv <= 3300           ? 0
              : mv >= 4200           ? 100
                                     : (mv - 3300) / 9;
    next_bat = now + SEC(60);
  } else {
    raw = x;
    measure(&scale, x);
    consecutive++;
    if (magnitude(scale.filtered - anchor) > 250 ||
        magnitude(x - scale.filtered) > 500) {
      quiet_since = now;
      anchor = scale.filtered;
    }
    stable = scale.ready && now - quiet_since >= MS(320);

    if (tare && scale.ready && stable) {
      scale.zero = scale.filtered;
      tare = false;
      zero_at = 0;
      feedback = now + MS(180);
    }
    if (connected && magnitude(scale.filtered - reference) > 700) {
      activity = now;
      reference = scale.filtered;
    }
  }
  if (next != channel)
    settle = 1;
  channel = next;
}
void command(const uint8_t *d, unsigned n) {
  if (n == 3 && !memcmp(d, "gwc", 3)) {
    streaming = true;
    activity = now;
  }
  if (n == 2 && !memcmp(d, "st", 2)) {
    tare = true;
    activity = now;
  }
  if (n == 4 && !memcmp(d, "zero", 4) && stable && !errors && !writing) {
    scale.zero = scale.filtered;
    tare = false;
    zero_at = now;
    activity = now;
    feedback = now + MS(180);
  }
  if (n == 3 && !memcmp(d, "off", 3) && healthy())
    shutdown_at = now + MS(300);
  if (n == 3 && !memcmp(d, "dfu", 3) && !writing && battery != 255 &&
      battery > 10)
    dfu_at = now + MS(350);
  if (n == 5 && !memcmp(d, "cal", 3))
    calibrate(d[3] | d[4] << 8);
}
static uint32_t click_deadline;
static int16_t click_weight;
static void button(void) {
  bool down = DOWN;
  if (down && !was_down) {
    pressed = now;
    if (!click_deadline) {
      int32_t before = grams(&scale, factor());
      click_weight = (before >= -32768 && before <= 32767) ? before : 0;
    }
  }
  if (!down && !was_down && click_deadline && now >= click_deadline) {
    click_deadline = 0;
    tare = true;
    activity = now;
  }
  if (!down && was_down && !ignore_press) {
    unsigned duration = now - pressed;
    if (duration >= SEC(2))
      click_deadline = 0;
    if (duration >= SEC(5) && battery != 255 && battery > 10)
      dfu_at = now;
    else if (duration >= SEC(2))
      off_requested = true;
    else if (duration >= MS(30)) {
      activity = now;
      if (click_deadline && pressed <= click_deadline) {
        click_deadline = 0;
        if (confirm_action(click_weight))
          feedback = now + MS(300);
      } else
        click_deadline = now + MS(350);
    }
  }
  if (!down)
    ignore_press = false;
  was_down = down;
}
static void send(void) {
  if (!connected)
    streaming = false;
  if (!streaming || !subscribed || !scale.ready || errors ||
      now - last_sample > MS(500))
    return;
  int32_t g = grams(&scale, factor());
  if (g > 32767 || g < -32768)
    return;
  if (last_send && now - last_send < (g == last_g && stable ? MS(400) : MS(60)))
    return;
  uint8_t packet[] = {6, battery, mv >> 8, mv, g >> 8, g};
  if (notify(packet, 6)) {
    last_send = now;
    last_g = g;
  }
}
void run(void) {
  current = valid(A) ? A : NULL;
  if (valid(B) && (!current || B->generation > current->generation))
    current = B;
  ignore_press = DOWN;
  led(BLUE);
  radio_init("PROZIS Bit Scale");
  sensor_init();
  channel = 25;
  next_bat = SEC(1);

  bool previous = false;
  for (;;) {
    NRF_WDT->RR[0] = 0x6e524635;
    poll();
    if (connected != previous) {
      activity = now;
      previous = connected;
      last_send = 0;
      zero_at = 0;
    }
    button();
    sample();
    send();
    if (!healthy() && !writing) {
      if (now > SEC(6))
        reboot(0xd1);
      if (now >= SEC(2) && consecutive >= 16 && now - last_sample < MS(250) &&
          mv >= 3000 && mv <= 4500) {
        if (sd_flash_write((uint32_t *)CONFIRM, &confirm, 1) == 0)
          writing = 3;
      }
    }
    bool charger_low = !(GPIO->IN & (1u << 12));
    if (charger_low == charging)
      last_charge_change = now;
    else if (now - last_charge_change >= MS(200)) {
      charging = !charging;
      next_bat = now + SEC(1);
    }
    if (now >= next_temp) {
      sd_temp_get(&temperature);
      next_temp = now + SEC(15);
    }
    if (connected) {
      // 20-byte little endian record. Bit 4 reports the raw P0.12 level.
      uint32_t flags = (stable && !errors) | (healthy() << 1) |
                       ((errors != 0) << 2) | ((current != NULL) << 3) |
                       (!!(GPIO->IN & (1 << 12)) << 4) | ((zero_at != 0) << 5) |
                       ((writing != 0) << 6) | (charging << 7);
      uint32_t diag[] = {raw, DEBUG[13],
                         mv | ((uint32_t)(uint16_t)temperature << 16), flags,
                         *(const uint32_t *)(APP + SLOT - 116)};
      diagnostic(diag, sizeof diag);
    }
    if (connected && !subscribed) {
      uint32_t info[] = {0x31544942, *(const uint32_t *)(APP + SLOT - 116),
                         factor(), mv, scale.filtered - scale.zero};
      status(info, sizeof info);
    }
    if (dfu_at && now >= dfu_at && !writing)
      reboot(0xd1);
    if (!writing && healthy() && !DOWN &&
        ((mv >= 2600 && mv < 3300 && !charging) || off_requested ||
         (shutdown_at && now >= shutdown_at) ||
         now - activity > SEC(connected ? 300 : 35))) {
      NRF_GPIOTE->CONFIG[0] = 0;
      GPIO->OUTSET = SCK;
      sleep_off();
    }
    led(errors                    ? ((now % 128) < 10 ? RED : 0)
        : now < feedback          ? GREEN
        : DOWN                    ? (now - pressed > SEC(5)   ? BLUE
                                     : now - pressed > SEC(2) ? RED
                                                              : GREEN)
        : now < MS(250)           ? BLUE
        : (now % SEC(4) < MS(40)) ? (charging       ? RED | GREEN
                                     : battery < 10 ? RED
                                     : connected    ? GREEN
                                                    : BLUE)
                                  : 0);
    wait_event();
  }
}
