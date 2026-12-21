#pragma once
#include <stdint.h>
// Medidas e limites vindos do modelo Fusion "Escavadeira" (mm e graus).
namespace escav {

enum Joint : uint8_t { SLEW = 0, BOOM, STICK, BUCKET, N_JOINTS };
enum Wheel : uint8_t { FL = 0, FR, RL, RR, N_WHEELS };
constexpr int N_SERVOS = N_JOINTS + N_WHEELS;   // 0..3 juntas, 4..7 rodas

struct JointSpec { const char* name; float min, max, center, maxSpeed, maxAccel; };
// center = angulo da junta com o servo em 1500 us
constexpr JointSpec JOINTS[N_JOINTS] = {
  {"giro",    -90.f,  90.f,   0.f,  80.f, 200.f},
  {"lanca",   -85.f,  50.f, -17.5f, 45.f, 140.f},
  {"braco",  -130.f,  35.f, -47.5f, 70.f, 220.f},
  {"cacamba", -90.f,  90.f,   0.f, 110.f, 360.f},
};

constexpr uint32_t CONFIG_MAGIC = 0x45534356;   // "ESCV"
constexpr uint16_t CONFIG_VERSION = 1;

struct Settings {
  uint32_t magic = CONFIG_MAGIC;
  uint16_t version = CONFIG_VERSION;
  int16_t trimUs[N_SERVOS] = {0,0,0,0,0,0,0,0};
  int8_t  dir[N_SERVOS]    = {1,1,1,1, 1,-1,1,-1};   // rodas direitas giram ao contrario
  float   usPerDeg = 10.56f;                          // SG90: 1900 us em 180 graus
  uint8_t driveMax = 100;        // % da velocidade das rodas
  uint8_t armMax = 100;          // % da velocidade do braco
  uint8_t driveDeadbandUs = 30;  // zona morta do servo 360
  uint8_t guard = 0;             // anticolisao desativada: geometria ainda nao validada
  uint16_t lowMv = 6600;         // aviso de bateria
  uint16_t cutMv = 6200;         // corte de bateria (2S)
  uint16_t adcCal = 1000;        // calibracao da bateria, por mil
  char name[17] = "Escavadeira";
};

constexpr int   SERVO_MID_US = 1500, SERVO_MIN_US = 500, SERVO_MAX_US = 2500;
constexpr int   WHEEL_SPAN_US = 500;     // +-500 us = velocidade maxima do servo 360
constexpr uint32_t LINK_TIMEOUT_MS = 600;
constexpr uint32_t SEQ_SLOTS = 3, SEQ_MAX = 24;

struct Pose { float q[N_JOINTS]; };
struct Preset { const char* name; Pose p; };
constexpr int N_PRESETS = 6;
constexpr Preset PRESETS[N_PRESETS] = {
  {"Transporte", {{0.f, -35.f,   0.f,   0.f}}},
  {"Trabalho",   {{0.f, -20.f, -35.f, -20.f}}},
  {"Cavar",      {{0.f,  30.f, -80.f,   0.f}}},
  {"Carregar",   {{0.f, -35.f, -35.f,  50.f}}},
  {"Despejar",   {{0.f, -35.f, -70.f, -60.f}}},
  {"Alcance",    {{0.f,  36.f, -126.f,  0.f}}},
};
}  // namespace escav
