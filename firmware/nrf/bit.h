#pragma once
#include "ble.h"
#include "nrf.h"
#include "nrf_sdm.h"
#include "nrf_soc.h"
#include <stdbool.h>
#include <stdint.h>
#include <string.h>

#define APP 0x1f000u
#define STAGE 0x25000u
#define SLOT 0x6000u
#define CONFIRM ((volatile uint32_t *)(APP + SLOT - 16))
#define HEALTHY 0x474f4f44u
#define PAGE 4096u
#define BLUE (1u << 7)
#define GREEN (1u << 8)
#define RED (1u << 9)
#define KEY (1u << 10)
#define DOUT (1u << 13)
#define SCK (1u << 14)
#define GPIO NRF_P0
#define DOWN (!(GPIO->IN & KEY))
#define DEBUG ((volatile uint32_t *)0x20005fc0)
#define MS(n) (((n) * 128u + 999) / 1000)
#define SEC(n) ((n) * 128u)
#define REQUIRE(expr)                                                          \
  do {                                                                         \
    uint32_t err = (expr);                                                     \
    if (err)                                                                   \
      fail(__LINE__, err);                                                     \
  } while (0)
extern uint32_t now;
extern bool connected, subscribed;
void fail(uint32_t line, uint32_t code) __attribute__((noreturn));
void reboot(uint8_t reason) __attribute__((noreturn));
void sleep_off(void);
void led(unsigned mask);
void radio_init(const char *name);
void poll(void);
void wait_event(void);
bool confirm_action(int16_t weight);
bool notify(uint8_t *data, uint16_t length);
void diagnostic(const void *data, uint16_t length);
void status(const void *data, uint16_t length);
void command(const uint8_t *data, unsigned length);
void flash_event(bool success);
void run(void);
