#pragma once
// Protocolo de texto: uma linha por comando, igual no BLE (Nordic UART) e na serial.
namespace escav {
inline int ints(const char* s, int* v, int max) {
  int n = 0;
  while (*s && n < max) { char* e; long x = strtol(s, &e, 10); if (e == s) return -1; v[n++] = (int)x; s = e; if (*s == ',') { s++; if (!*s) return -1; } else if (*s) return -1; }
  return *s ? -1 : n;
}

inline void Controller::dumpConfig() {
  char s[96]; snprintf(s, sizeof s, "C,nome,%s", cfg.name); hal.send(s);
  for (int i = 0; i < N_SERVOS; i++) { snprintf(s, sizeof s, "C,trim%d,%d", i, cfg.trimUs[i]); hal.send(s); snprintf(s, sizeof s, "C,dir%d,%d", i, cfg.dir[i]); hal.send(s); }
  const struct { const char* k; int v; } t[] = {{"usgrau", (int)lroundf(cfg.usPerDeg * 100)}, {"vrodas", cfg.driveMax}, {"vbraco", cfg.armMax}, {"morta", cfg.driveDeadbandUs}, {"guarda", cfg.guard}, {"avisomv", cfg.lowMv}, {"cortemv", cfg.cutMv}, {"adccal", cfg.adcCal}};
  for (auto& x : t) { snprintf(s, sizeof s, "C,%s,%d", x.k, x.v); hal.send(s); }
  for (uint32_t i = 0; i < SEQ_SLOTS; i++) { char k[8]; slotKey(k, i); Sequence q; int n = hal.load(k, &q, sizeof q) && q.n <= SEQ_MAX ? q.n : 0; snprintf(s, sizeof s, "R,SLOT,%lu,%d", (unsigned long)i, n); hal.send(s); }
  hal.send("C,fim,1");
}

inline bool Controller::setConfig(const char* k, const char* v) {
  if (!strcmp(k, "nome")) {
    if (!*v || strlen(v) > 16) return false;
    for (const char* c = v; *c; c++) if (*c < 32 || *c == ',' || (unsigned char)*c > 126) return false;
    strcpy(cfg.name, v); return true;
  }
  char* e; long x = strtol(v, &e, 10); if (e == v || *e) return false;
  auto in = [&](long a, long b) { return x >= a && x <= b; };
  if (!strncmp(k, "trim", 4)) { int i = k[4] - '0'; if (i < 0 || i >= N_SERVOS || k[5] || !in(-400, 400)) return false; cfg.trimUs[i] = x; return true; }
  if (!strncmp(k, "dir", 3)) { int i = k[3] - '0'; if (i < 0 || i >= N_SERVOS || k[4] || (x != 1 && x != -1)) return false; cfg.dir[i] = x; return true; }
  if (!strcmp(k, "usgrau")) { if (!in(800, 1200)) return false; cfg.usPerDeg = x * 0.01f; return true; }
  if (!strcmp(k, "vrodas")) { if (!in(10, 100)) return false; cfg.driveMax = x; return true; }
  if (!strcmp(k, "vbraco")) { if (!in(10, 100)) return false; cfg.armMax = x; return true; }
  if (!strcmp(k, "morta")) { if (!in(0, 200)) return false; cfg.driveDeadbandUs = x; return true; }
  if (!strcmp(k, "guarda")) { if (!in(0, 1)) return false; cfg.guard = 0; return true; }
  if (!strcmp(k, "avisomv")) { if (!in(6000, 8400)) return false; cfg.lowMv = x; return true; }
  if (!strcmp(k, "cortemv")) { if (!in(5500, 8000)) return false; cfg.cutMv = x; return true; }
  if (!strcmp(k, "adccal")) { if (!in(800, 1200)) return false; cfg.adcCal = x; return true; }
  return false;
}

// R,0 limpa | R,1,ms ponto | R,2,slot salva | R,3,slot,loop toca | R,4 para | R,5,slot apaga | R,6 desfaz
inline void Controller::recordCmd(const char* a, uint32_t now) {
  int v[3] = {0, 0, 0}; int n = ints(a, v, 3); if (n < 1) return err("FORMATO");
  char k[8]; const bool slotOk = v[1] >= 0 && v[1] < (int)SEQ_SLOTS;
  switch (v[0]) {
    case 0: rec.n = 0; flags |= F_REC; break;
    case 1:
      if (rec.n >= SEQ_MAX) return err("CHEIO");
      for (int i = 0; i < N_JOINTS; i++) rec.k[rec.n].q[i] = (int16_t)lroundf(ax[i].q * 10);
      rec.k[rec.n].holdMs = (uint16_t)clampf(n > 1 ? v[1] : 0, 0, 10000); rec.n++; flags |= F_REC; break;
    case 2: if (!slotOk || !rec.n) return err("SLOT"); slotKey(k, v[1]); if (!hal.save(k, &rec, sizeof rec)) return err("GRAVAR"); flags &= ~F_REC; reply("R,SLOT,%d,%d", v[1], rec.n); break;
    case 3:
      if (state != ARMED) return err("DESARMADA");
      if (!slotOk) return err("SLOT");
      slotKey(k, v[1]); if (!hal.load(k, &play, sizeof play) || !play.n || play.n > SEQ_MAX) return err("VAZIO");
      playSlot = v[1]; playIdx = 0; loop = n > 2 && v[2]; flags |= F_PLAY; tKey = now; jogging = false;
      for (int i = 0; i < N_JOINTS; i++) ax[i].setTarget(clampf(play.k[0].q[i] * 0.1f, JOINTS[i].min, JOINTS[i].max));
      break;
    case 4: if (flags & F_PLAY) halt(); break;
    case 5: { if (!slotOk) return err("SLOT"); Sequence z; slotKey(k, v[1]); hal.save(k, &z, sizeof z); reply("R,SLOT,%d,%d", v[1], 0); break; }
    case 6: if (rec.n) rec.n--; break;
    default: return err("FORMATO");
  }
  ok('R');
}
}  // namespace escav
#include "OnLine.h"
