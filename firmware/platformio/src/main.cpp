// Escavadeira ESP32 - casca de hardware. Toda a logica fica em lib/EscavCore.
#include <Arduino.h>
#include <Preferences.h>
#include <Wire.h>
#include <Controller.h>
#ifndef SEM_BLE
#include <NimBLEDevice.h>
#endif
using namespace escav;

// Servos pela placa PCA9685 (I2C). Canal da placa de cada servo:
//                                giro lanca braco cacamba  FE  FD  TE  TD
constexpr uint8_t CANAL_SERVO[N_SERVOS] = {0, 1, 2, 3, 4, 5, 6, 7};
constexpr uint8_t PIN_SDA = 21, PIN_SCL = 22;      // I2C padrao do ESP32
constexpr uint8_t PCA_ADDR = 0x40;                 // A0..A5 sem solda
constexpr uint32_t PCA_OSC = 25000000;             // oscilador interno (datasheet: 25 MHz, varia de placa para placa)
constexpr uint8_t PIN_BAT = 34;
constexpr float DIV_BAT = (100.f + 47.f) / 47.f;   // divisor 100k / 47k

struct Line { char s[64]; };
static QueueHandle_t rxq;
struct Assembler {
  char b[64]; uint8_t n = 0; bool drop = false;
  void feed(char c) {
    if (c == '\r') return;
    if (c == '\n') { if (!drop && n) { Line l; memcpy(l.s, b, n); l.s[n] = 0; xQueueSend(rxq, &l, 0); } n = 0; drop = false; }
    else if (n < 63) b[n++] = c; else drop = true;
  }
  void clear() { n = 0; drop = false; }
};
static Assembler asSerial, asBle;
static volatile bool bleDown = false, bleUp = false;

#ifndef SEM_BLE
static NimBLECharacteristic* tx = nullptr;
static volatile uint16_t bleMtu = 23;
struct SrvCb : NimBLEServerCallbacks {
  void onConnect(NimBLEServer* s, ble_gap_conn_desc* d) override { bleMtu = 23; asBle.clear(); bleUp = true; s->updateConnParams(d->conn_handle, 12, 24, 0, 200); }
  void onDisconnect(NimBLEServer*) override { bleUp = false; bleDown = true; NimBLEDevice::startAdvertising(); }
  void onMTUChange(uint16_t m, ble_gap_conn_desc*) override { bleMtu = m; }
};
struct RxCb : NimBLECharacteristicCallbacks {
  void onWrite(NimBLECharacteristic* c) override { std::string v = c->getValue(); for (char x : v) asBle.feed(x); }
};
static void bleBegin(const char* name) {
  NimBLEDevice::init(name); NimBLEDevice::setMTU(185); NimBLEDevice::setPower(ESP_PWR_LVL_P9);
  auto* srv = NimBLEDevice::createServer(); srv->setCallbacks(new SrvCb());
  auto* s = srv->createService("6E400001-B5A3-F393-E0A9-E50E24DCCA9E");
  tx = s->createCharacteristic("6E400003-B5A3-F393-E0A9-E50E24DCCA9E", NIMBLE_PROPERTY::NOTIFY);
  auto* rx = s->createCharacteristic("6E400002-B5A3-F393-E0A9-E50E24DCCA9E", NIMBLE_PROPERTY::WRITE | NIMBLE_PROPERTY::WRITE_NR);
  rx->setCallbacks(new RxCb()); s->start();
  auto* a = NimBLEDevice::getAdvertising(); a->addServiceUUID(s->getUUID()); a->setScanResponse(true); NimBLEDevice::startAdvertising();
}
#endif
#include "esp_hal.h"
