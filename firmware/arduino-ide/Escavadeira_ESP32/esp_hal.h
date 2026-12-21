#pragma once
// Incluido por main.cpp: implementacao do Hal + setup/loop.
class Esp : public Hal {
  Preferences nvs;
  char ring[4096]; size_t head = 0, used = 0;       // saida BLE ritmada: nao perde linhas em rajada
 public:
  void flushBle() {
#ifndef SEM_BLE
    if (!bleUp) { head = used = 0; return; }
    static uint32_t t = 0; if (!tx || !used || millis() - t < 8) return;
    t = millis(); uint8_t b[182]; size_t m = bleMtu > 23 ? bleMtu - 3 : 20, n = 0; if (m > sizeof b) m = sizeof b;
    while (n < m && used) { b[n++] = ring[head]; head = (head + 1) % sizeof ring; used--; }
    tx->setValue(b, n); tx->notify();
#endif
  }
  // PCA9685: registradores do datasheet NXP
  static constexpr uint8_t MODE1 = 0x00, MODE2 = 0x01, LED0 = 0x06, ALL_LED = 0xFA, PRESCALE = 0xFE;
  static constexpr uint8_t PRE = uint8_t(PCA_OSC / (4096.0 * 50) + 0.5) - 1;   // 121: 50 Hz
  int16_t ultimo[N_SERVOS];
  bool reg(uint8_t r, const uint8_t* d, uint8_t n) {
    Wire.beginTransmission(PCA_ADDR); Wire.write(r); Wire.write(d, n); return Wire.endTransmission() == 0;
  }
  bool reg1(uint8_t r, uint8_t v) { return reg(r, &v, 1); }
  bool pcaOk = false;
  bool pcaBegin() {   // tambem no boot apos um reset: a placa guarda o ultimo pulso, entao tudo comeca desligado
    static const uint8_t todosOff[4] = {0, 0, 0, 0x10};
    for (auto& u : ultimo) u = -1;
    return pcaOk = reg1(MODE1, 0x10)             // dorme: o prescaler so muda dormindo
                && reg1(PRESCALE, PRE)
                && reg1(MODE2, 0x04)             // saidas totem-pole
                && reg(ALL_LED, todosOff, 4)     // todos os canais em desligado total
                && reg1(MODE1, 0x20);            // acorda com auto-incremento
  }
  void begin() {
    nvs.begin("escav", false); analogSetPinAttenuation(PIN_BAT, ADC_11db);
    Wire.begin(PIN_SDA, PIN_SCL, 400000);
    pcaBegin(); delayMicroseconds(500);          // oscilador estabiliza
  }
  // us = 0: bit "desligado total" do canal, sem pulso. So escreve quando muda; se falhar, tenta no proximo tick.
  void servo(int i, int us) override {
    if (us == ultimo[i] || (!pcaOk && !pcaBegin())) return;   // placa ausente: tenta de novo no proximo tick
    uint32_t t = us ? uint32_t((uint64_t)us * PCA_OSC / ((PRE + 1) * 1000000ull)) : 0;
    const uint8_t d[4] = {0, 0, uint8_t(t), uint8_t(us ? t >> 8 : 0x10)};
    ultimo[i] = reg(LED0 + 4 * CANAL_SERVO[i], d, 4) ? us : -1;
  }
  uint32_t batteryMv() override { return (uint32_t)(analogReadMilliVolts(PIN_BAT) * DIV_BAT); }
  bool load(const char* k, void* d, size_t n) override { return nvs.isKey(k) && nvs.getBytesLength(k) == n && nvs.getBytes(k, d, n) == n; }
  bool save(const char* k, const void* s, size_t n) override { return nvs.putBytes(k, s, n) == n; }
  void send(const char* l) override {
#ifdef DIGITADO   // so no site do Wokwi: esconde o eco do ping e repete a telemetria apenas quando muda
    static char antes[128] = "";
    if (!strcmp(l, "O,0")) return;
    if (l[0] == 'T') { const char* c = strchr(l + 2, ','); if (!c || !strcmp(c, antes)) return; strncpy(antes, c, sizeof antes - 1); }
#endif
    Serial.println(l);
#ifndef SEM_BLE
    if (!bleUp) return;
    size_t n = strlen(l); if (used + n + 1 > sizeof ring) return;      // cheio: descarta a linha inteira
    for (size_t i = 0; i <= n; i++) { ring[(head + used) % sizeof ring] = i < n ? l[i] : char(10); used++; }
#endif
  }
};
static Esp hal;
static Controller ctl(hal);

void setup() {
  setCpuFrequencyMhz(80);   // 80 MHz basta para BLE + I2C e gasta ~25 mA a menos que 240 MHz
  Serial.begin(115200); rxq = xQueueCreate(24, sizeof(Line)); hal.begin(); ctl.begin(millis());
#ifndef SEM_BLE
  bleBegin(ctl.cfg.name);
#endif
  if (!hal.pcaOk) Serial.println("ERRO: PCA9685 nao respondeu no I2C 0x40 (confira SDA 21, SCL 22, VCC 3V3 e GND)");
  Serial.println("PRONTO");
}

void loop() {
  static uint32_t next = millis();
  while (Serial.available()) asSerial.feed((char)Serial.read());
  if (bleDown) { bleDown = false; asBle.clear(); ctl.linkDown(); }
#ifdef DIGITADO   // quem digita nao manda ping: mantem o sinal vivo para o braco terminar o movimento
  static uint32_t ping = 0; static char repD[64] = "", repJ[64] = "";   // D e J valem ate D,0,0 / J,0,0,0,0 / S
  if (millis() - ping > 200) { ping = millis(); ctl.onLine("P,0", millis()); if (*repD) ctl.onLine(repD, millis()); if (*repJ) ctl.onLine(repJ, millis()); }
#endif
  Line l; while (xQueueReceive(rxq, &l, 0) == pdTRUE) {
#ifdef DIGITADO
    if (l.s[0] == '?') { Serial.print(AJUDA); continue; }
    if (l.s[0] == 'D') strcpy(repD, strcmp(l.s, "D,0,0") ? l.s : "");
    if (l.s[0] == 'J') strcpy(repJ, strcmp(l.s, "J,0,0,0,0") ? l.s : "");
    if (strchr("SMUX", l.s[0])) *repD = 0;
    if (strchr("SMUXAGR", l.s[0])) *repJ = 0;
#endif
    ctl.onLine(l.s, millis());
  }
  uint32_t now = millis();
  if ((int32_t)(now - next) >= 0) { next += 20; if ((int32_t)(now - next) > 100) next = now + 20; ctl.tick(now); }
  hal.flushBle();
  delay(1);
}
