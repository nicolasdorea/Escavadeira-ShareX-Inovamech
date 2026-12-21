#pragma once
#include <stddef.h>
#include "Config.h"
namespace escav {
struct Sequence { uint8_t n = 0; struct Key { int16_t q[N_JOINTS]; uint16_t holdMs; } k[SEQ_MAX]; };
// Tudo que o nucleo precisa do hardware.
struct Hal {
  virtual ~Hal() {}
  virtual void servo(int idx, int us) = 0;          // us = 0 desliga o pulso
  virtual uint32_t batteryMv() = 0;                 // na bateria, ja corrigido pelo divisor
  virtual void send(const char* line) = 0;          // uma linha, sem \n
  virtual bool load(const char* key, void* dst, size_t n) = 0;
  virtual bool save(const char* key, const void* src, size_t n) = 0;
};
}  // namespace escav
