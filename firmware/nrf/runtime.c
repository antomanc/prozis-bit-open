#include "bit.h"
#include "ble_hci.h"
void *memcpy(void *dst, const void *src, size_t n) {
  uint8_t *p = dst;
  const uint8_t *q = src;
  while (n--)
    *p++ = *q++;
  return dst;
}
void *memset(void *dst, int c, size_t n) {
  uint8_t *p = dst;
  while (n--)
    *p++ = c;
  return dst;
}
int memcmp(const void *a, const void *b, size_t n) {
  const uint8_t *p = a, *q = b;
  while (n--) {
    if (*p != *q)
      return *p - *q;
    p++;
    q++;
  }
  return 0;
}
size_t strlen(const char *p) {
  const char *s = p;
  while (*p)
    p++;
  return p - s;
}
uint32_t now;
bool connected, subscribed;
static uint16_t conn;
static ble_gatts_char_handles_t tx, rx, diag, action;
static bool listen;
static uint8_t adv = BLE_GAP_ADV_SET_HANDLE_NOT_SET;
static uint8_t payload[31] = {2, 1, 6};
static uint8_t scan[18] = {17, 7};
static const ble_uuid128_t base = {{0x9e, 0xca, 0xdc, 0x24, 0x0e, 0xe5, 0xa9,
                                    0xe0, 0x93, 0xf3, 0xa3, 0xb5, 0, 0, 0x40,
                                    0x6e}};
static ble_gap_adv_params_t params;
static ble_gap_adv_data_t ad;
static uint32_t last, advertising_since;
static void fault(uint32_t id, uint32_t pc, uint32_t info) {
  DEBUG[3] = pc;
  DEBUG[4] = info;
  fail(0, id);
}
void led(unsigned mask) {
  GPIO->OUTSET = (RED | GREEN | BLUE) & ~mask;
  GPIO->OUTCLR = mask;
}
void fail(uint32_t line, uint32_t code) {
  DEBUG[0] = 0xfa11;
  DEBUG[1] = line;
  DEBUG[2] = code;
  led(RED);
  // A watchdog reset tells the bootloader to offer recovery.
  if (!NRF_WDT->RUNSTATUS)
    NVIC_SystemReset();
  for (;;) {
  }
}
void reboot(uint8_t reason) {
  sd_power_gpregret_clr(0, 255);
  sd_power_gpregret_set(0, reason);
  NVIC_SystemReset();
  for (;;) {
  }
}
void sleep_off(void) {
  led(0);
  GPIO->OUTSET = SCK;
  GPIO->PIN_CNF[10] = 0x3000c;
  if (DOWN) {
    GPIO->PIN_CNF[10] = 12;
    return;
  }
  sd_power_system_off();
  for (;;)
    __WFE();
}
static void rtc(void) {
  NRF_RTC1->EVENTS_COMPARE[0] = 0;
  NRF_RTC1->CC[0] = (NRF_RTC1->COUNTER + 4) & 0xffffff;
}
static void wake(void) {}
static void crash(void) { fail(1, SCB->CFSR); }
extern uint32_t _data, _load, _edata, _zero, _end;
void start(void) {
  uint32_t *from = &_load;
  for (uint32_t *p = &_data; p < &_edata;)
    *p++ = *from++;
  for (uint32_t *p = &_zero; p < &_end;)
    *p++ = 0;
  GPIO->OUTSET = RED | GREEN | BLUE | SCK | (1 << 6);
  for (int i = 6; i <= 9; i++)
    GPIO->PIN_CNF[i] = 3;
  GPIO->PIN_CNF[10] = 12;
  GPIO->PIN_CNF[12] = 0;
  GPIO->PIN_CNF[13] = 0;
  GPIO->PIN_CNF[14] = 3;
  run();
  crash();
}
__attribute__((section(".vectors")))
const uintptr_t vectors[48] = {[0] = 0x20005fc0,
                               [1] = (uintptr_t)start,
                               [2] = (uintptr_t)crash,
                               [3] = (uintptr_t)crash,
                               [16 + RTC1_IRQn] = (uintptr_t)rtc,
                               [16 + SWI2_IRQn] = (uintptr_t)wake};
static void characteristic(uint16_t service, ble_uuid_t uuid, bool out) {
  ble_gatts_char_md_t c = {0};
  ble_gatts_attr_md_t m = {0}, cc = {0};
  BLE_GAP_CONN_SEC_MODE_SET_OPEN(&cc.read_perm);
  BLE_GAP_CONN_SEC_MODE_SET_OPEN(&cc.write_perm);
  cc.vloc = BLE_GATTS_VLOC_STACK;
  if (out) {
    c.char_props.notify = 1;
    c.char_props.read = 1;
    c.p_cccd_md = &cc;
    BLE_GAP_CONN_SEC_MODE_SET_OPEN(&m.read_perm);
  } else {
    c.char_props.write = 1;
    c.char_props.write_wo_resp = 1;
    BLE_GAP_CONN_SEC_MODE_SET_OPEN(&m.write_perm);
  }
  m.vloc = BLE_GATTS_VLOC_STACK;
  m.vlen = 1;
  ble_gatts_attr_t a = {.p_uuid = &uuid, .p_attr_md = &m, .max_len = 20};
  REQUIRE(sd_ble_gatts_characteristic_add(service, &c, &a,
                                          uuid.uuid == 5 ? &action
                                          : out          ? &tx
                                                         : &rx));
}
void diagnostic(const void *data, uint16_t length) {
  ble_gatts_value_t v = {.len = length, .p_value = (uint8_t *)data};
  REQUIRE(
      sd_ble_gatts_value_set(BLE_CONN_HANDLE_INVALID, diag.value_handle, &v));
}
static void advertise(void) {
  REQUIRE(sd_ble_gap_adv_set_configure(&adv, &ad, &params));
  REQUIRE(sd_ble_gap_adv_start(adv, BLE_CONN_CFG_TAG_DEFAULT));
}
void radio_init(const char *name) {
  nrf_clock_lf_cfg_t lf = {NRF_CLOCK_LF_SRC_RC, 16, 2,
                           NRF_CLOCK_LF_ACCURACY_500_PPM};
  REQUIRE(sd_softdevice_enable(&lf, fault));
  uint32_t ram = 0x20003000;
  uint32_t rc = sd_ble_enable(&ram);
  DEBUG[5] = ram;
  REQUIRE(rc);
  ble_gap_conn_sec_mode_t mode;
  BLE_GAP_CONN_SEC_MODE_SET_OPEN(&mode);
  unsigned n = strlen(name);
  REQUIRE(sd_ble_gap_device_name_set(&mode, (const uint8_t *)name, n));
  ble_gap_conn_params_t pref = {12, 24, 0, 400};
  REQUIRE(sd_ble_gap_ppcp_set(&pref));
  ble_uuid_t uuid = {.uuid = 1};
  REQUIRE(sd_ble_uuid_vs_add(&base, &uuid.type));
  uint16_t service;
  REQUIRE(
      sd_ble_gatts_service_add(BLE_GATTS_SRVC_TYPE_PRIMARY, &uuid, &service));
  uuid.uuid = 2;
  characteristic(service, uuid, false);
  uuid.uuid = 3;
  characteristic(service, uuid, true);
  uuid.uuid = 4;
  ble_gatts_char_md_t c = {0};
  c.char_props.read = 1;
  ble_gatts_attr_md_t m = {0};
  BLE_GAP_CONN_SEC_MODE_SET_OPEN(&m.read_perm);
  m.vloc = BLE_GATTS_VLOC_STACK;
  m.vlen = 1;
  ble_gatts_attr_t a = {.p_uuid = &uuid, .p_attr_md = &m, .max_len = 20};
  REQUIRE(sd_ble_gatts_characteristic_add(service, &c, &a, &diag));
  uuid.uuid = 5;
  characteristic(service, uuid, true);
  memcpy(scan + 2, base.uuid128, 16);
  scan[14] = 1;
  payload[3] = n + 1;
  payload[4] = 9;
  memcpy(payload + 5, name, n);
  ad.adv_data = (ble_data_t){payload, n + 5};
  ad.scan_rsp_data = (ble_data_t){scan, sizeof scan};
  params.properties.type = BLE_GAP_ADV_TYPE_CONNECTABLE_SCANNABLE_UNDIRECTED;
  params.primary_phy = BLE_GAP_PHY_1MBPS;
  params.interval = 48;
  conn = BLE_CONN_HANDLE_INVALID;
  advertise();
  NRF_RTC1->PRESCALER = 255;
  NRF_RTC1->CC[0] = 4;
  NRF_RTC1->INTENSET = 1 << 16;
  NVIC_SetPriority(RTC1_IRQn, 6);
  NVIC_EnableIRQ(RTC1_IRQn);
  NVIC_SetPriority(SWI2_IRQn, 6);
  NVIC_EnableIRQ(SWI2_IRQn);
  NRF_RTC1->TASKS_START = 1;
  DEBUG[6] = 0xb17;
}
bool notify(uint8_t *data, uint16_t length) {
  if (!subscribed)
    return false;
  ble_gatts_hvx_params_t h = {.handle = tx.value_handle,
                              .type = BLE_GATT_HVX_NOTIFICATION,
                              .p_len = &length,
                              .p_data = data};
  return sd_ble_gatts_hvx(conn, &h) == 0;
}
bool confirm_action(int16_t weight) {
  static uint8_t seq;
  uint8_t event[] = {1, ++seq, (uint8_t)(weight >> 8), (uint8_t)weight};
  uint16_t length = sizeof event;
  ble_gatts_hvx_params_t h = {.handle = action.value_handle,
                              .type = BLE_GATT_HVX_NOTIFICATION,
                              .p_len = &length,
                              .p_data = event};
  return listen && sd_ble_gatts_hvx(conn, &h) == 0;
}
void status(const void *data, uint16_t length) {
  ble_gatts_value_t v = {.len = length, .p_value = (uint8_t *)data};
  REQUIRE(sd_ble_gatts_value_set(BLE_CONN_HANDLE_INVALID, tx.value_handle, &v));
}
void poll(void) {
  uint32_t tick = NRF_RTC1->COUNTER;
  now += (tick - last) & 0xffffff;
  last = tick;
  uint32_t evt;
  while (sd_evt_get(&evt) == 0)
    if (evt == NRF_EVT_FLASH_OPERATION_SUCCESS ||
        evt == NRF_EVT_FLASH_OPERATION_ERROR)
      flash_event(evt == NRF_EVT_FLASH_OPERATION_SUCCESS);
  uint32_t buf[96];
  ble_evt_t *e = (ble_evt_t *)buf;
  uint16_t len = sizeof buf;
  while (sd_ble_evt_get((uint8_t *)buf, &len) == 0) {
    ble_gatts_evt_write_t *w = &e->evt.gatts_evt.params.write;
    switch (e->header.evt_id) {
    case BLE_GAP_EVT_CONNECTED:
      conn = e->evt.gap_evt.conn_handle;
      connected = true;
      sd_ble_gatts_sys_attr_set(conn, NULL, 0, 0);
      break;
    case BLE_GAP_EVT_DISCONNECTED:
      listen = connected = subscribed = false;
      conn = BLE_CONN_HANDLE_INVALID;
      advertising_since = now;
      params.interval = 48;
      advertise();
      break;
    case BLE_GATTS_EVT_SYS_ATTR_MISSING:
      sd_ble_gatts_sys_attr_set(conn, NULL, 0, 0);
      break;
    case BLE_GATTS_EVT_EXCHANGE_MTU_REQUEST:
      sd_ble_gatts_exchange_mtu_reply(conn, 23);
      break;
    case BLE_GAP_EVT_SEC_PARAMS_REQUEST:
      sd_ble_gap_sec_params_reply(conn, BLE_GAP_SEC_STATUS_PAIRING_NOT_SUPP,
                                  NULL, NULL);
      break;
    case BLE_GAP_EVT_PHY_UPDATE_REQUEST: {
      ble_gap_phys_t phys = {1, 1};
      sd_ble_gap_phy_update(conn, &phys);
      break;
    }
    case BLE_GATTS_EVT_WRITE:
      if (w->handle == action.cccd_handle && w->len == 2)
        listen = w->data[0] & 1;
      if (w->handle == tx.cccd_handle && w->len == 2)
        subscribed = w->data[0] & 1;
      if (w->handle == rx.value_handle && w->offset == 0)
        command(w->data, w->len);
      break;
    }
    len = sizeof buf;
  }
  if (!connected && params.interval == 48 &&
      now - advertising_since > SEC(10)) {
    if (sd_ble_gap_adv_stop(adv) == 0) {
      params.interval = 640;
      advertise();
    }
  }
  DEBUG[7] = now;
}
void wait_event(void) { sd_app_evt_wait(); }
