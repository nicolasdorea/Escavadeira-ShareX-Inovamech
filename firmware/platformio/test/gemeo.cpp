// Gemeo digital: o MESMO nucleo do firmware rodando no PC em tempo real.
// stdin = linhas de comando; stdout = telemetria. Linha "!down" simula a queda do BLE; "!mv 6000" muda a bateria.
#include <stdio.h>
#include <chrono>
#include <map>
#include <mutex>
#include <queue>
#include <string>
#include <thread>
#include <vector>
#include "../lib/EscavCore/src/Controller.h"
using namespace escav;
struct Pc : Hal {
  std::map<std::string, std::vector<char>> nvs; int us[N_SERVOS] = {}; uint32_t mv = 8000;
  void servo(int i, int u) override { us[i] = u; }
  uint32_t batteryMv() override { return mv; }
  void send(const char* l) override { printf("%s\n", l); fflush(stdout); }
  bool load(const char* k, void* d, size_t n) override { auto i = nvs.find(k); if (i == nvs.end() || i->second.size() != n) return false; memcpy(d, i->second.data(), n); return true; }
  bool save(const char* k, const void* s, size_t n) override { nvs[k] = std::vector<char>((const char*)s, (const char*)s + n); return true; }
};
int main() {
  Pc h; Controller c(h); std::mutex m; std::queue<std::string> q; bool end = false;
  std::thread rd([&] { char b[256]; while (fgets(b, sizeof b, stdin)) { std::string s(b); while (!s.empty() && (s.back() == '\n' || s.back() == '\r')) s.pop_back(); std::lock_guard<std::mutex> g(m); q.push(s); } end = true; });
  auto t0 = std::chrono::steady_clock::now(); auto now = [&] { return (uint32_t)std::chrono::duration_cast<std::chrono::milliseconds>(std::chrono::steady_clock::now() - t0).count() + 1; };
  c.begin(now()); int n = 0;
  while (!end) {
    { std::lock_guard<std::mutex> g(m); while (!q.empty()) { std::string s = q.front(); q.pop(); if (s == "!down") c.linkDown(); else if (s.rfind("!mv ", 0) == 0) h.mv = atoi(s.c_str() + 4); else c.onLine(s.c_str(), now()); } }
    c.tick(now()); if (++n % 10 == 0) { printf("#US"); for (int u : h.us) printf(",%d", u); printf("\n"); fflush(stdout); }
    std::this_thread::sleep_for(std::chrono::milliseconds(20));
  }
  rd.join(); return 0;
}
