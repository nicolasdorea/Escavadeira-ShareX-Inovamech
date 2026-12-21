// Gera a referencia da anticolisao para o teste do app: q0,q1,q2,q3,hit
#include <stdio.h>
#include <random>
#include "../lib/EscavCore/src/Kinematics.h"
using namespace escav;
int main() { std::mt19937 g(7); auto u = [&](float a, float b) { return a + (b - a) * (g() % 10001) / 10000.f; };
  for (int i = 0; i < 3000; i++) { Pose p; p.q[0] = u(-90, 90); p.q[1] = u(-85, 50); p.q[2] = u(-130, 35); p.q[3] = u(-90, 90); printf("%.4f,%.4f,%.4f,%.4f,%d\n", p.q[0], p.q[1], p.q[2], p.q[3], checkPose(p, 2.f)); } }
