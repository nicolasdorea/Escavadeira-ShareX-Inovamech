// Servo SG90 de 360 graus com roda, para o Wokwi (que so tem servo de 180).
// Le o pulso real: 1500 us = parada, 2000 us = maximo de um lado, 1000 us = maximo do outro.
// Centro: verde = frente, laranja = re, cinza = parada, vermelho = sem pulso (desarmada).
#include "wokwi-api.h"

#define N 80
typedef struct { pin_t sig; buffer_t fb; uint32_t inv; uint64_t up, last; float us, ang; } roda_t;
static roda_t pool[8];
static int used;
static uint32_t px[N * N];

static float seno(float d) {   // aproximacao de Bhaskara, sem biblioteca matematica
  while (d < 0) d += 360; while (d >= 360) d -= 360;
  float s = 1; if (d >= 180) { d -= 180; s = -1; }
  float k = d * (180 - d); return s * 4 * k / (40500 - k);
}
static uint32_t rgb(uint32_t r, uint32_t g, uint32_t b) { return 0xff000000u | b << 16 | g << 8 | r; }

static void desenha(roda_t *w, uint32_t centro) {
  float c = seno(w->ang + 90), s = seno(w->ang);
  for (int j = 0; j < N; j++) for (int i = 0; i < N; i++) {
    float x = i - N / 2 + .5f, y = j - N / 2 + .5f, r = x * x + y * y, u = x * c + y * s, v = y * c - x * s;
    float au = u < 0 ? -u : u, av = v < 0 ? -v : v, d1 = (u + v) * .707f, d2 = (u - v) * .707f;
    if (d1 < 0) d1 = -d1;
    if (d2 < 0) d2 = -d2;
    uint32_t p = 0;
    if (r < 49) p = centro;
    else if (r < 100) p = rgb(90, 95, 100);
    else if (r < 784) p = (u > 11 && u < 27 && av < 4.5f) ? rgb(225, 45, 35) : (au < 3.5f || av < 3.5f) ? rgb(40, 44, 50) : rgb(245, 179, 1);
    else if (r < 1156) p = rgb(28, 30, 34);
    else if (r < 1521) p = (au < 4 || av < 4 || d1 < 4 || d2 < 4) ? rgb(28, 30, 34) : rgb(70, 74, 80);
    px[j * N + i] = p;
  }
  buffer_write(w->fb, 0, px, sizeof px);
}

static void quadro(void *d) {
  roda_t *w = d; uint64_t now = get_sim_nanos(); float f = 0;
  uint32_t centro = rgb(190, 30, 30);
  if (w->last && now - w->last < 100000000ull) {
    f = (w->us - 1500) / 500; if (f > 1) f = 1; if (f < -1) f = -1; if (f < .03f && f > -.03f) f = 0;
    if (w->inv) f = -f;
    centro = f > 0 ? rgb(40, 190, 80) : f < 0 ? rgb(240, 130, 20) : rgb(150, 155, 160);
  }
  w->ang += f * 600 * .04f;            // 600 graus/s no maximo, como o SG90 de 360
  if (w->ang >= 360) w->ang -= 360;
  if (w->ang < 0) w->ang += 360;
  desenha(w, centro);
}
static void mudou(void *d, pin_t p, uint32_t v) {
  roda_t *w = d; uint64_t n = get_sim_nanos();
  if (v) w->up = n;
  else if (w->up) { float us = (float)(n - w->up) / 1000.f; if (us > 400 && us < 2600) { w->us = us; w->last = n; } w->up = 0; }
}

void chip_init(void) {
  roda_t *w = &pool[used++ & 7]; uint32_t ww, hh;
  w->sig = pin_init("SIG", INPUT); pin_init("VCC", INPUT); pin_init("GND", INPUT);
  w->inv = attr_init("invertida", 0); w->inv = attr_read(w->inv); w->fb = framebuffer_init(&ww, &hh);
  const pin_watch_config_t pc = {.edge = BOTH, .pin_change = mudou, .user_data = w}; pin_watch(w->sig, &pc);
  const timer_config_t tc = {.callback = quadro, .user_data = w}; timer_start(timer_init(&tc), 40000, true);
  desenha(w, rgb(190, 30, 30));
}
