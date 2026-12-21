#pragma once
#include <math.h>
#include "Config.h"
namespace escav {
inline float clampf(float v, float a, float b) { return v < a ? a : (v > b ? b : v); }

// Eixo com limite de velocidade e aceleracao: modo taxa (joystick) ou posicao.
struct Axis {
  float q = 0, v = 0, target = 0, rate = 0; bool position = true;
  void reset(float a) { q = target = a; v = rate = 0; position = true; }
  void setRate(float r) { position = false; rate = r; }
  void setTarget(float t) { position = true; target = t; }
  void hold() { position = true; target = q; v = 0; rate = 0; }
  float next(const JointSpec& s, float scale, float dt, float& vout) const {
    const float vm = s.maxSpeed * scale, am = s.maxAccel * scale, h = am * dt * 0.5f; float want;
    auto brake = [&](float d) { return d <= 0 ? 0.f : sqrtf(h * h + 2.f * am * d) - h; };   // perfil discreto: para sem tranco
    if (position) {
      float e = target - q, d = fabsf(e);
      want = (e > 0 ? 1.f : -1.f) * fminf(vm, brake(d));
      if (d < 0.05f && fabsf(v) < am * dt) { vout = 0; return target; }
      if (fabsf(want) * dt > d) want = e / dt;
    } else {
      want = clampf(rate, -1.f, 1.f) * vm;
      float room = want > 0 ? s.max - q : q - s.min; if (room < 0) room = 0;
      float cap = brake(room); want = clampf(want, -cap, cap);
    }
    vout = v + clampf(want - v, -am * dt, am * dt);
    float n = q + vout * dt;
    if (position && ((target - q) * (target - n) < 0)) { vout = 0; return target; }
    if (n < s.min) { n = s.min; vout = 0; }
    if (n > s.max) { n = s.max; vout = 0; }
    return n;
  }
};

// Rodas: mistura tanque com rampa. Saida -1..1 por lado.
struct Drive {
  float thr = 0, trn = 0, l = 0, r = 0;
  void set(float t, float n) { thr = clampf(t, -1, 1); trn = clampf(n, -1, 1); }
  void stop() { thr = trn = l = r = 0; }
  void step(float dt, float scale) {
    float a = thr + trn, b = thr - trn, m = fmaxf(1.f, fmaxf(fabsf(a), fabsf(b)));
    a = a / m * scale; b = b / m * scale; const float k = 4.0f * dt;   // 0 a 100% em 250 ms
    l += clampf(a - l, -k, k); r += clampf(b - r, -k, k);
  }
};
inline int wheelUs(float u, const Settings& c, int servo) {
  // parada: sem pulso (0). O servo 360 para e nao gasta corrente corrigindo o ponto neutro.
  int mid = SERVO_MID_US + c.trimUs[servo]; if (fabsf(u) < 0.02f) return 0;
  float span = c.driveDeadbandUs + fabsf(u) * (WHEEL_SPAN_US - c.driveDeadbandUs);
  return (int)clampf(mid + (u > 0 ? span : -span) * c.dir[servo], SERVO_MIN_US, SERVO_MAX_US);
}
inline int jointUs(float q, const Settings& c, int j) {
  return (int)lroundf(clampf(SERVO_MID_US + c.trimUs[j] + c.dir[j] * (q - JOINTS[j].center) * c.usPerDeg, SERVO_MIN_US, SERVO_MAX_US));
}
}  // namespace escav
