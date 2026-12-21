#pragma once
#include <math.h>
#include "Config.h"
// Cinematica direta e anticolisao 2D (plano do braco) + giro da torre.
// Convencao do CAD: rotacao positiva em +Y leva +Z para +X (lanca positiva = desce).
namespace escav {

struct V2 { float x, z; };
constexpr float DEG = 0.017453292519943295f;
inline V2 rot(V2 p, float deg) { float c = cosf(deg * DEG), s = sinf(deg * DEG); return {p.x * c + p.z * s, -p.x * s + p.z * c}; }
inline V2 operator+(V2 a, V2 b) { return {a.x + b.x, a.z + b.z}; }

constexpr V2 PIVOT_A{30.f, 94.f};      // pivo da lanca (torre)
constexpr V2 LINK_BOOM{75.f, 55.f};    // A -> T
constexpr V2 LINK_STICK{0.f, -72.f};   // T -> K

struct Frames { V2 t, k; float rb, rs, rk; };
inline Frames forward(const Pose& p) {
  Frames f; f.rb = p.q[BOOM]; f.rs = f.rb + p.q[STICK]; f.rk = f.rs + p.q[BUCKET];
  f.t = PIVOT_A + rot(LINK_BOOM, f.rb); f.k = f.t + rot(LINK_STICK, f.rs); return f;
}
inline V2 teeth(const Pose& p) { Frames f = forward(p); return f.k + rot({-33.f, -60.7f}, f.rk); }

struct Poly { V2 p[8]; int n; };
template <int N> inline Poly place(const V2 (&src)[N], V2 o, float r) { Poly q; q.n = N; for (int i = 0; i < N; i++) q.p[i] = o + rot(src[i], r); return q; }
inline Poly boxPoly(float x0, float x1, float z0, float z1) { return Poly{{{x0, z0}, {x1, z0}, {x1, z1}, {x0, z1}}, 4}; }

// true se a distancia entre os convexos for menor que margin (SAT)
inline bool overlap(const Poly& a, const Poly& b, float margin) {
  for (int w = 0; w < 2; w++) {
    const Poly& s = w ? b : a;
    for (int i = 0; i < s.n; i++) {
      V2 e{s.p[(i + 1) % s.n].x - s.p[i].x, s.p[(i + 1) % s.n].z - s.p[i].z};
      float l = sqrtf(e.x * e.x + e.z * e.z); if (l < 1e-4f) continue;
      float nx = -e.z / l, nz = e.x / l, a0 = 1e9f, a1 = -1e9f, b0 = 1e9f, b1 = -1e9f;
      for (int k = 0; k < a.n; k++) { float d = a.p[k].x * nx + a.p[k].z * nz; a0 = fminf(a0, d); a1 = fmaxf(a1, d); }
      for (int k = 0; k < b.n; k++) { float d = b.p[k].x * nx + b.p[k].z * nz; b0 = fminf(b0, d); b1 = fmaxf(b1, d); }
      if (a1 + margin <= b0 || b1 + margin <= a0) return false;
    }
  }
  return true;
}

// intervalo de x da parte do poligono abaixo de z
inline bool below(const Poly& a, float z, float& x0, float& x1) {
  x0 = 1e9f; x1 = -1e9f;
  for (int i = 0; i < a.n; i++) {
    V2 p = a.p[i], q = a.p[(i + 1) % a.n];
    if (p.z <= z) { x0 = fminf(x0, p.x); x1 = fmaxf(x1, p.x); }
    if ((p.z < z) != (q.z < z)) { float t = (z - p.z) / (q.z - p.z), x = p.x + t * (q.x - p.x); x0 = fminf(x0, x); x1 = fmaxf(x1, x); }
  }
  return x1 >= x0;
}

enum Hit : uint8_t { HIT_NONE = 0, HIT_CHASSIS, HIT_WHEEL, HIT_TURRET, HIT_BOOM };
inline const char* hitName(uint8_t h) { const char* n[] = {"ok", "chassi", "roda", "torre", "lanca"}; return n[h > 4 ? 0 : h]; }

constexpr float ARM_HALF = 24.f;   // meia largura da cacamba
// retangulo do braco [x0,x1]x[-24,24] girado por slew contra retangulo fixo do chassi
inline bool stripHits(float x0, float x1, float slew, float rx0, float rx1, float ry0, float ry1, float m) {
  float c = cosf(slew * DEG), s = sinf(slew * DEG);
  Poly a; a.n = 4; const float X[4] = {x0, x1, x1, x0}, Y[4] = {-ARM_HALF, -ARM_HALF, ARM_HALF, ARM_HALF};
  for (int i = 0; i < 4; i++) a.p[i] = {X[i] * c - Y[i] * s, X[i] * s + Y[i] * c};
  return overlap(a, boxPoly(rx0, rx1, ry0, ry1), m);
}

inline uint8_t checkPose(const Pose& p, float m) {
  static const V2 BK[] = {{-10, -22}, {-33, -60.7f}, {-24, -60}, {15, -56}, {25, -44}, {24, -32}, {12, -22}};
  static const V2 EAR[] = {{-9.5f, -23}, {11.5f, -23}, {10, 9}, {-10, 9}};
  static const V2 ST[] = {{-12, 11}, {-12, -89}, {12, -89}, {12, 11}};
  static const V2 BM[] = {{8.5f, -7}, {49.4f, 43}, {45, 67}, {36.1f, 61.5f}, {-8.5f, 7}};
  static const V2 TIP[] = {{44, 43}, {88, 43}, {92, 47}, {92, 63}, {88, 67}, {44, 67}};
  Frames f = forward(p);
  const Poly bk = place(BK, f.k, f.rk), ear = place(EAR, f.k, f.rk), st = place(ST, f.t, f.rs);
  const Poly bm = place(BM, PIVOT_A, f.rb), tip = place(TIP, PIVOT_A, f.rb);
  const Poly* mov[3] = {&bk, &ear, &st};
  const Poly tur[4] = {boxPoly(-66, -19, 60, 106.4f), boxPoly(-19, 14.4f, 60, 92.4f), boxPoly(14, 46, 60, 64), Poly{{{15, 64}, {45, 64}, {45, 97}, {39, 105}, {21, 105}, {15, 97}}, 6}};
  for (auto* q : mov) for (auto& t : tur) if (overlap(*q, t, m)) return HIT_TURRET;
  for (auto* q : mov) {
    float x0, x1;
    if (below(*q, 46.f + m, x0, x1) && stripHits(x0, x1, p.q[SLEW], -68, 68, -42, 42, m)) return HIT_CHASSIS;
    if (below(*q, 60.f + m, x0, x1) && stripHits(x0, x1, p.q[SLEW], -33, 33, -33, 33, m)) return HIT_CHASSIS;
    if (below(*q, 54.f + m, x0, x1))
      for (int i = 0; i < 4; i++) {
        float wx = (i & 1) ? 21.f : -75.f, wy = (i & 2) ? 46.f : -68.f;
        if (stripHits(x0, x1, p.q[SLEW], wx, wx + 54.f, wy, wy + 22.f, m)) return HIT_WHEEL;
      }
  }
  if (overlap(bk, bm, m) || overlap(bk, tip, m) || overlap(ear, bm, m) || overlap(ear, tip, m)) return HIT_BOOM;
  return HIT_NONE;
}
}  // namespace escav
