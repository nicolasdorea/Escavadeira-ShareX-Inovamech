#pragma once
namespace escav {
inline void Controller::onLine(const char* s, uint32_t now) {
  while (*s == ' ') s++;
  if (!*s) return;
  tLink = now; linked = true; flags &= ~F_LINK;
  const char c = s[0]; if (s[1] && s[1] != ',') return err("COMANDO");
  const char* a = s[1] ? s + 2 : s + 1; int v[4];
  switch (c) {
    case 'H': { char b[96]; snprintf(b, sizeof b, "I,ESCAV,%s,%s,%d", ESCAV_FW, cfg.name, N_PRESETS); hal.send(b); break; }
    case 'P': { char b[40]; snprintf(b, sizeof b, "O,%.24s", a); hal.send(b); break; }
    case 'S': halt(); detachAll(); if (state != LOWBAT) state = ESTOP; err("PARADA"); break;
    case 'U': if (state == LOWBAT) return err("BATERIA"); if (state != ARMED) { halt(); arm(now); } ok('U'); break;
    case 'M': halt(); detachAll(); if (state != LOWBAT) state = DISARMED; ok('M'); break;
    case 'D':
      if (ints(a, v, 2) != 2) return err("FORMATO");
      if (state != ARMED) return;
      drive.set(v[0] * .01f, v[1] * .01f); tDrive = now; break;
    case 'J': {
      if (ints(a, v, 4) != 4) return err("FORMATO");
      if (state != ARMED) return;
      const bool any = v[0] | v[1] | v[2] | v[3];
      if (!any && !jogging) return;                 // joystick parado nao cancela preset nem sequencia
      flags &= ~F_PLAY; jogging = any; tJoy = now;
      for (int i = 0; i < N_JOINTS; i++) ax[i].setRate(clampf(v[i] * .01f, -1, 1));
      break; }
    case 'A': case 'G': {
      Pose p;
      if (c == 'A') { if (ints(a, v, 4) != 4) return err("FORMATO"); for (int i = 0; i < N_JOINTS; i++) p.q[i] = clampf(v[i] * .1f, JOINTS[i].min, JOINTS[i].max); }
      else { if (ints(a, v, 1) != 1 || v[0] < 0 || v[0] >= N_PRESETS) return err("FORMATO"); p = PRESETS[v[0]].p; p.q[SLEW] = ax[SLEW].q; }
      if (state != ARMED) return err("DESARMADA");
      if (cfg.guard) { uint8_t h = checkPose(p, 2.f); if (h) { char b[24]; snprintf(b, sizeof b, "BLOQ,%s", hitName(h)); return err(b); } }
      flags &= ~F_PLAY; jogging = false; for (int i = 0; i < N_JOINTS; i++) ax[i].setTarget(p.q[i]);
      ok(c); break; }
    case 'V': if (ints(a, v, 1) != 1 || v[0] < 10 || v[0] > 100) return err("FORMATO"); scale = v[0] * .01f; ok('V'); break;
    case 'R': recordCmd(a, now); break;
    case 'Q': dumpConfig(); break;
    case 'C': {
      char b[48]; strncpy(b, a, sizeof b - 1); b[sizeof b - 1] = 0; char* m = strchr(b, ','); if (!m) return err("FORMATO");
      *m = 0; if (!setConfig(b, m + 1)) return err("VALOR");
      flags |= F_DIRTY; ok('C'); break; }
    case 'W': if (!hal.save("cfg", &cfg, sizeof cfg)) return err("GRAVAR"); flags &= ~F_DIRTY; ok('W'); break;
    case 'X': cfg = Settings(); hal.save("cfg", &cfg, sizeof cfg); flags &= ~F_DIRTY; ok('X'); break;
    default: err("COMANDO");
  }
}
}  // namespace escav
