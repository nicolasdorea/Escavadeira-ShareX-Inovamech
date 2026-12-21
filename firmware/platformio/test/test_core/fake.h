#pragma once
#include <map>
#include <string>
#include <vector>
#include "../../lib/EscavCore/src/Controller.h"
using namespace escav;
struct Fake : Hal {
  std::map<std::string, std::vector<char>> nvs; std::vector<std::string> tx; std::string last;
  int us[N_SERVOS] = {}; uint32_t mv = 8000;
  void servo(int i, int u) override { us[i] = u; }
  uint32_t batteryMv() override { return mv; }
  void send(const char* l) override { if (l[0] != 'T') tx.push_back(l); else last = l; }
  bool load(const char* k, void* d, size_t n) override { auto i = nvs.find(k); if (i == nvs.end() || i->second.size() != n) return false; memcpy(d, i->second.data(), n); return true; }
  bool save(const char* k, const void* s, size_t n) override { nvs[k] = std::vector<char>((const char*)s, (const char*)s + n); return true; }
  bool has(const std::string& s) { for (auto& l : tx) if (l == s) return true; return false; }
};
struct Rig {
  Fake h; Controller c{h}; uint32_t t = 1000; int worst = 0;
  Rig() { c.begin(t); }
  void cmd(const std::string& s) { c.onLine(s.c_str(), t); }
  void run(uint32_t ms, const std::string& keep = "P,1") {
    for (uint32_t e = t + ms; t < e;) { t += 20; if (!keep.empty() && t % 100 == 0) cmd(keep); c.tick(t); if (c.cfg.guard && checkPose(c.pose(), 0.f)) worst++; }
  }
  void arm() { cmd("U"); run(1400); }
};
inline int fails = 0, total = 0;
#define CHECK(x) do { total++; if (!(x)) { fails++; printf("FALHOU %s:%d  %s\n", __FILE__, __LINE__, #x); } } while (0)
inline bool near(float a, float b, float e = .3f) { return fabsf(a - b) < e; }
