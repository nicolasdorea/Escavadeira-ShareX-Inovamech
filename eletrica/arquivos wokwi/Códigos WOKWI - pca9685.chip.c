// PCA9685 (16 canais PWM por I2C) para o Wokwi, que nao tem essa placa.
// Segue o datasheet da NXP no que o firmware usa: MODE1 (SLEEP, AI), PRESCALE, LEDn_ON/OFF,
// ALL_LED e os bits de ligado/desligado total. Oscilador de 25 MHz: periodo = (PRESCALE+1)*4096*40 ns.
// Pino OE em nivel alto desliga as saidas, como na placa. Liga em reset com tudo desligado.
#include "wokwi-api.h"

#define MODE1 0x00
#define PRESCALE 0xFE
typedef struct { pin_t pin; timer_t t; int fase; uint32_t on, off; } canal_t;
static canal_t ch[16];
static uint8_t r[256];
static uint8_t ptr; static int primeiro;
static pin_t oe; static timer_t periodo;

static uint32_t ns_tick(void) { return (r[PRESCALE] + 1u) * 40u; }   // um passo do contador de 12 bits
static uint32_t periodo_ns(void) { return 4096u * ns_tick(); }

static void desliga_todos(void) { for (int i = 0; i < 16; i++) { timer_stop(ch[i].t); pin_write(ch[i].pin, LOW); } }

static void novo_periodo(void *u) {
  (void)u;
  if ((r[MODE1] & 0x10) || pin_read(oe)) { desliga_todos(); return; }
  for (int i = 0; i < 16; i++) {
    canal_t *c = &ch[i]; uint8_t *b = &r[0x06 + 4 * i];
    uint32_t on = b[0] | (b[1] & 15) << 8, off = b[2] | (b[3] & 15) << 8;
    timer_stop(c->t);
    if (b[3] & 0x10) { pin_write(c->pin, LOW); continue; }       // desligado total tem prioridade
    if (b[1] & 0x10) { pin_write(c->pin, HIGH); continue; }      // ligado total
    if (on == off) { pin_write(c->pin, LOW); continue; }
    c->on = on; c->off = off;
    if (on == 0) { pin_write(c->pin, HIGH); c->fase = 1; timer_start_ns(c->t, (uint64_t)off * ns_tick(), false); }
    else { pin_write(c->pin, LOW); c->fase = 0; timer_start_ns(c->t, (uint64_t)on * ns_tick(), false); }
  }
}
static void borda(void *u) {   // fase 0: sobe no ON; fase 1: desce no OFF
  canal_t *c = u;
  if (c->fase == 0) {
    pin_write(c->pin, HIGH); c->fase = 1;
    uint32_t d = c->off > c->on ? c->off - c->on : 4096 - c->on + c->off;
    timer_start_ns(c->t, (uint64_t)d * ns_tick(), false);
  } else pin_write(c->pin, LOW);
}
static void reinicia_periodo(void) { timer_stop(periodo); novo_periodo(0); timer_start_ns(periodo, periodo_ns(), true); }

static void grava(uint8_t a, uint8_t v) {
  if (a == PRESCALE && !(r[MODE1] & 0x10)) return;               // so aceita dormindo
  if (a >= 0xFA && a <= 0xFD) { for (int i = 0; i < 16; i++) r[0x06 + 4 * i + (a - 0xFA)] = v; return; }
  uint8_t antes = r[MODE1]; r[a] = v;
  if (a == MODE1 && ((antes ^ v) & 0x10)) reinicia_periodo();     // dormiu ou acordou
}
static bool conecta(void *u, uint32_t a, bool ler) { (void)u; (void)a; (void)ler; primeiro = 1; return true; }
static uint8_t le(void *u) { (void)u; uint8_t v = r[ptr]; if (r[MODE1] & 0x20) ptr++; return v; }
static bool escreve(void *u, uint8_t d) {
  (void)u;
  if (primeiro) { ptr = d; primeiro = 0; return true; }
  grava(ptr, d); if (r[MODE1] & 0x20) ptr++;
  return true;
}
static void solta(void *u) { (void)u; }

void chip_init(void) {
  r[MODE1] = 0x11; r[0x01] = 0x04; r[PRESCALE] = 0x1E;
  for (int i = 0; i < 16; i++) r[0x06 + 4 * i + 3] = 0x10;
  oe = pin_init("OE", INPUT_PULLDOWN);
  char nome[6] = "PWM";
  for (int i = 0; i < 16; i++) {
    if (i < 10) { nome[3] = '0' + i; nome[4] = 0; } else { nome[3] = '1'; nome[4] = '0' + i - 10; nome[5] = 0; }
    ch[i].pin = pin_init(nome, OUTPUT_LOW);
    const timer_config_t tc = { .user_data = &ch[i], .callback = borda };
    ch[i].t = timer_init(&tc);
  }
  const timer_config_t tp = { .user_data = 0, .callback = novo_periodo };
  periodo = timer_init(&tp);
  const i2c_config_t ic = { .user_data = 0, .address = attr_init("endereco", 0x40), .scl = pin_init("SCL", INPUT), .sda = pin_init("SDA", INPUT),
                            .connect = conecta, .read = le, .write = escreve, .disconnect = solta };
  i2c_init(&ic);
  timer_start_ns(periodo, periodo_ns(), true);
}
