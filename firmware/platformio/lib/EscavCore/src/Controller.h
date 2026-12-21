#pragma once
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include "Hal.h"
#include "Kinematics.h"
#include "Motion.h"
namespace escav {
#define ESCAV_FW "1.0.0"

enum State : uint8_t { DISARMED = 0, ARMED, ESTOP, LOWBAT };
enum Flag : uint16_t { F_LINK = 1, F_BLOCK = 2, F_REC = 4, F_PLAY = 8, F_WARN = 16, F_MOVING = 32, F_DIRTY = 128, F_NOBAT = 256 };

class Controller {
 public:
  explicit Controller(Hal& h) : hal(h) {}
  Settings cfg; Axis ax[N_JOINTS]; Drive drive;
  State state = DISARMED; uint16_t flags = 0; uint8_t hit = 0;

  void begin(uint32_t now);
  void tick(uint32_t now);                    // chamar a 50 Hz
  void onLine(const char* line, uint32_t now);
  void linkDown();                            // BLE caiu
  Pose pose() const { Pose p; for (int i = 0; i < N_JOINTS; i++) p.q[i] = ax[i].q; return p; }
  int lastUs(int i) const { return us[i]; }

 private:
  Hal& hal; uint32_t tLast = 0, tLink = 0, tTel = 0, tBat = 0, tBlock = 0, tArm = 0, tKey = 0, tDrive = 0, tJoy = 0;
  uint32_t mv = 0, lowSince = 0; bool attached[N_SERVOS] = {}, linked = false, loop = false, jogging = false; int us[N_SERVOS] = {};
  uint8_t playSlot = 0, playIdx = 0; float scale = 1.f; Sequence rec, play;

  void reply(const char* f, int a = 0, int b = 0) { char s[64]; snprintf(s, sizeof s, f, a, b); hal.send(s); }
  void ok(char c) { char s[8]; snprintf(s, sizeof s, "K,%c", c); hal.send(s); }
  void err(const char* m) { char s[64]; snprintf(s, sizeof s, "Z,%s", m); hal.send(s); }
  void out(int i, int v) { us[i] = v; hal.servo(i, v); }
  void halt() { drive.stop(); for (auto& a : ax) a.hold(); flags &= ~(F_PLAY); jogging = false; }
  void detachAll() { for (int i = 0; i < N_SERVOS; i++) { attached[i] = false; out(i, 0); } }
  void arm(uint32_t now) { state = ARMED; tArm = now; }
  void motion(uint32_t now, float dt);
  void battery(uint32_t now);
  void telemetry(uint32_t now);
  void sequence(uint32_t now);
  void dumpConfig();
  bool setConfig(const char* k, const char* v);
  void recordCmd(const char* a, uint32_t now);
  static void slotKey(char* d, int s) { snprintf(d, 8, "seq%d", s); }
};

inline void Controller::begin(uint32_t now) {
  Settings t; if (hal.load("cfg", &t, sizeof t) && t.magic == CONFIG_MAGIC && t.version == CONFIG_VERSION) { t.name[16] = 0; cfg = t; }
  for (int i = 0; i < N_JOINTS; i++) ax[i].reset(PRESETS[0].p.q[i]);
  detachAll(); tLast = now; mv = hal.batteryMv(); hal.send("I,BOOT," ESCAV_FW);
}

inline void Controller::linkDown() { linked = false; halt(); flags |= F_LINK; }

inline void Controller::tick(uint32_t now) {
  float dt = (now - tLast) * 0.001f; tLast = now; if (dt > 0.1f) dt = 0.1f;
  if (linked && now - tLink > LINK_TIMEOUT_MS) { linkDown(); err("LINK"); }
  battery(now);
  if (state == ARMED) {
    // comando de joystick sem renovacao para sozinho
    if (now - tDrive > LINK_TIMEOUT_MS) drive.set(0, 0);
    if (jogging && now - tJoy > LINK_TIMEOUT_MS) { for (auto& a : ax) if (!a.position) a.setRate(0); jogging = false; }
    sequence(now); motion(now, dt);
  }
  // 10 Hz em movimento, 4 Hz parada (o app so acusa falta apos 1,5 s)
  if (now - tTel >= ((flags & F_MOVING) ? 100u : 250u)) { tTel = now; telemetry(now); }
}

inline void Controller::motion(uint32_t now, float dt) {
  Pose cur = pose(), nx = cur; float nv[N_JOINTS]; const float s = scale * cfg.armMax * 0.01f;
  for (int i = 0; i < N_JOINTS; i++) nx.q[i] = ax[i].next(JOINTS[i], s, dt, nv[i]);
  flags &= ~F_BLOCK; hit = HIT_NONE;
  if (cfg.guard) {
    const uint8_t c2 = checkPose(cur, 2.f), c0 = c2 ? checkPose(cur, 0.f) : 0; const float m = c2 ? 0.f : 2.f;
    if (!c0 && (hit = checkPose(nx, m)) != HIT_NONE) {   // tenta junta a junta
      flags |= F_BLOCK; Pose acc = cur;
      for (int i = 0; i < N_JOINTS; i++) {
        if (nx.q[i] == cur.q[i]) continue;
        Pose t = acc; t.q[i] = nx.q[i];
        if (checkPose(t, m) == HIT_NONE) acc = t; else { nv[i] = 0; }
      }
      nx = acc;
    }
  }
  bool moving = false;
  for (int i = 0; i < N_JOINTS; i++) { moving |= fabsf(nx.q[i] - cur.q[i]) > 0.001f; ax[i].q = nx.q[i]; ax[i].v = nv[i]; }
  if ((flags & F_BLOCK) && !moving) {
    if (!tBlock) tBlock = now;
    else if (now - tBlock > 1500) { bool pos = false; for (auto& a : ax) pos |= a.position && fabsf(a.target - a.q) > 0.2f; if (pos) { halt(); char e[24]; snprintf(e, sizeof e, "BLOQ,%s", hitName(hit)); err(e); } tBlock = 0; }
  } else tBlock = 0;
  drive.step(dt, scale * cfg.driveMax * 0.01f);
  moving |= fabsf(drive.l) > 0.02f || fabsf(drive.r) > 0.02f;
  flags = moving ? (flags | F_MOVING) : (flags & ~F_MOVING);
  for (int i = 0; i < N_SERVOS; i++) if (!attached[i] && now - tArm >= (uint32_t)i * 150) attached[i] = true;  // partida escalonada
  for (int j = 0; j < N_JOINTS; j++) if (attached[j]) out(j, jointUs(ax[j].q, cfg, j));
  const float w[N_WHEELS] = {drive.l, drive.r, drive.l, drive.r};
  for (int k = 0; k < N_WHEELS; k++) if (attached[N_JOINTS + k]) out(N_JOINTS + k, wheelUs(w[k], cfg, N_JOINTS + k));
}

inline void Controller::battery(uint32_t now) {
  if (now - tBat < 100) return;
  tBat = now; uint32_t r = hal.batteryMv() * cfg.adcCal / 1000; mv = mv ? (mv * 7 + r) / 8 : r;
  flags &= ~(F_WARN | F_NOBAT);
  if (mv < 3000) { flags |= F_NOBAT; lowSince = 0; return; }       // alimentado so pelo USB
  if (mv < cfg.lowMv) flags |= F_WARN;
  if (mv < cfg.cutMv) { if (!lowSince) lowSince = now; else if (now - lowSince > 2000 && state != LOWBAT) { halt(); detachAll(); state = LOWBAT; err("BATERIA"); } }
  else { lowSince = 0; if (state == LOWBAT && mv > cfg.cutMv + 300u) state = DISARMED; }
}

inline void Controller::telemetry(uint32_t now) {
  char s[120]; int q[N_JOINTS]; for (int i = 0; i < N_JOINTS; i++) q[i] = (int)lroundf(ax[i].q * 10);
  snprintf(s, sizeof s, "T,%lu,%d,%d,%d,%lu,%d,%d,%d,%d,%d,%d,%d", (unsigned long)now, state, flags, hit, (unsigned long)mv, q[0], q[1], q[2], q[3],
           (int)lroundf(drive.l * 100), (int)lroundf(drive.r * 100), rec.n);
  hal.send(s);
}

inline void Controller::sequence(uint32_t now) {
  if (!(flags & F_PLAY)) return;
  bool there = true; for (int i = 0; i < N_JOINTS; i++) there &= fabsf(ax[i].target - ax[i].q) < 0.2f;
  if (!there) { tKey = now; return; }
  if (now - tKey < play.k[playIdx].holdMs) return;
  if (++playIdx >= play.n) { if (!loop) { flags &= ~F_PLAY; reply("R,FIM,%d", playSlot); return; } playIdx = 0; }
  for (int i = 0; i < N_JOINTS; i++) ax[i].setTarget(play.k[playIdx].q[i] * 0.1f);
  tKey = now; reply("R,PASSO,%d,%d", playIdx + 1, play.n);
}
}  // namespace escav
#include "Commands.h"
