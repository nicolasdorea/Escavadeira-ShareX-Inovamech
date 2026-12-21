#include <stdio.h>
#include <random>
#include "fake.h"
void testMove() {
  { Rig r; CHECK(r.c.state == DISARMED); CHECK(r.h.us[0] == 0 && r.h.us[7] == 0); r.cmd("D,100,0"); r.run(500); CHECK(r.h.us[4] == 0); CHECK(r.c.drive.l == 0); }
  { Rig r; r.cmd("U"); r.c.tick(r.t += 20); CHECK(r.h.us[0] > 0 && r.h.us[1] == 0); r.run(1400); for (int i = 0; i < 4; i++) CHECK(r.h.us[i] > 0); for (int i = 4; i < 8; i++) CHECK(r.h.us[i] == 0); }
  { Rig r; r.arm(); r.run(600, "D,100,0"); CHECK(r.h.us[4] == 2000 && r.h.us[5] == 1000 && r.h.us[6] == 2000 && r.h.us[7] == 1000);
    r.run(600, "D,0,100"); CHECK(r.h.us[4] == 2000 && r.h.us[5] == 2000); r.run(600, "D,0,0"); CHECK(r.h.us[4] == 0 && r.h.us[5] == 0); }
  { Rig r; r.arm(); r.run(400, "D,100,0"); r.run(1000, ""); CHECK(r.h.us[4] == 0 && r.h.us[5] == 0); CHECK(r.c.flags & F_LINK); CHECK(r.h.has("Z,LINK")); CHECK(r.c.state == ARMED); }
  { Rig r; r.arm(); r.run(400, "D,100,0"); r.run(1500, "P,9"); CHECK(r.h.us[4] == 0); }
  { Rig r; r.arm(); r.run(300, "D,100,0"); r.c.linkDown(); r.c.tick(r.t += 20); CHECK(r.h.us[4] == 0); }
  { Rig r; r.arm(); r.run(300, "J,0,-100,0,0"); r.cmd("S"); CHECK(r.c.state == ESTOP); for (int i = 0; i < 8; i++) CHECK(r.h.us[i] == 0);
    float q = r.c.ax[BOOM].q; r.run(500, "J,0,-100,0,0"); CHECK(r.c.ax[BOOM].q == q); r.cmd("U"); CHECK(r.c.state == ARMED); }
  { Rig r; r.arm(); r.run(6000, "J,100,0,0,0"); CHECK(near(r.c.ax[SLEW].q, 90)); r.run(9000, "J,-100,0,0,0"); CHECK(near(r.c.ax[SLEW].q, -90)); CHECK(r.worst == 0); }
  { Rig r; r.arm(); int bad = 0;
    for (int s : {0, 45, -90}) for (int i = 0; i < N_PRESETS; i++) for (int j = 0; j < N_PRESETS; j++) {
      char b[32]; r.cmd("G,0"); r.run(8000); snprintf(b, 32, "A,%d,-350,0,0", s * 10); r.cmd(b); r.run(6000);
      snprintf(b, 32, "G,%d", i); r.cmd(b); r.run(8000); snprintf(b, 32, "G,%d", j); r.cmd(b); r.run(8000);
      Pose p = r.c.pose(); bool ok = true; for (int k = 1; k < 4; k++) ok &= near(p.q[k], PRESETS[j].p.q[k]);
      if (!ok) { bad++; printf("  giro %d: %s -> %s parou em %.0f %.0f %.0f (%s)\n", s, PRESETS[i].name, PRESETS[j].name, p.q[1], p.q[2], p.q[3], hitName(r.c.hit)); } }
    printf("  transicoes entre poses: 108, presas: %d\n", bad); CHECK(bad == 0); CHECK(r.worst == 0); }
  { Rig r; r.arm(); r.cmd("A,0,-850,0,900"); CHECK(r.h.has("Z,BLOQ,lanca")); r.cmd("A,0,0,0,100"); CHECK(r.h.has("Z,BLOQ,chassi")); r.cmd("A,0,-850,350,600"); CHECK(r.h.tx.back().rfind("Z,BLOQ", 0) == 0); }
  { Rig r; r.arm(); r.run(15000, "J,0,100,0,0"); CHECK(r.worst == 0); CHECK(r.c.ax[BOOM].q < 5); }
  { std::mt19937 g(7); Rig r; r.arm(); std::uniform_int_distribution<int> u(-100, 100); float far = 0;
    for (int k = 0; k < 3000; k++) { char b[48]; snprintf(b, 48, "J,%d,%d,%d,%d", u(g), u(g), u(g), u(g)); r.cmd(b); r.run(300, b); far = fmaxf(far, fabsf(r.c.ax[STICK].q)); }
    printf("  macaco: 3000 comandos, %d violacoes, braco chegou a %.0f graus\n", r.worst, far); CHECK(r.worst == 0); CHECK(far > 60); }
  { Rig r; r.arm(); r.run(500); float vmax = 0, a = 0, pv = 0, pq = r.c.ax[STICK].q; r.cmd("G,5");
    for (int i = 0; i < 400; i++) { r.run(20); float w = (r.c.ax[STICK].q - pq) / .02f; pq = r.c.ax[STICK].q; vmax = fmaxf(vmax, fabsf(w)); a = fmaxf(a, fabsf(w - pv) / .02f); pv = w; }
    printf("  braco: vmax %.1f graus/s, amax %.0f graus/s2\n", vmax, a); CHECK(vmax <= JOINTS[STICK].maxSpeed * 1.02f); CHECK(a <= JOINTS[STICK].maxAccel * 1.6f); }
  { Rig r; r.arm(); r.cmd("V,50"); r.run(600, "D,100,0"); CHECK(r.h.us[4] > 1740 && r.h.us[4] < 1780); r.cmd("C,vrodas,50"); r.run(600, "D,100,0"); CHECK(r.h.us[4] < 1660); }
}
