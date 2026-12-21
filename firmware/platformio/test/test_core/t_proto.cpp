#include <stdio.h>
#include <random>
#include "fake.h"
void testProto() {
  { Rig r; r.cmd("C,trim4,20"); r.cmd("C,dir4,-1"); r.cmd("C,nome,Amarela"); CHECK(r.c.flags & F_DIRTY); r.cmd("W"); CHECK(!(r.c.flags & F_DIRTY));
    Controller c2(r.h); c2.begin(r.t); CHECK(c2.cfg.trimUs[4] == 20 && c2.cfg.dir[4] == -1 && !strcmp(c2.cfg.name, "Amarela")); c2.onLine("X", r.t); CHECK(c2.cfg.trimUs[4] == 0); }
  for (const char* bad : {"C,trim8,1", "C,trim0,999", "C,dir0,0", "C,nome,", "C,nome,umnomemuitocomprido", "C,xx,1", "C,trim0,1x", "A,1,2,3", "A,1,2,3,4,5", "J,,,,", "G,99", "V,5", "Y", "DD", "L,255", "B,440,300", "R,9", "R", "C,nome", "D,1", "R,2,7", "G,-1"}) {
    Rig r; r.arm(); size_t n = r.h.tx.size(); r.cmd(bad); bool z = r.h.tx.size() > n && r.h.tx.back()[0] == 'Z'; if (!z) printf("  aceitou: %s\n", bad); CHECK(z); }
  { Rig r; r.arm(); r.cmd("R,0"); r.cmd("G,1"); r.run(4000); r.cmd("R,1,300"); r.cmd("G,2"); r.run(6000); r.cmd("R,1,300"); r.cmd("G,3"); r.run(6000); r.cmd("R,1,0"); r.cmd("R,2,1"); CHECK(r.h.has("R,SLOT,1,3"));
    r.cmd("G,0"); r.run(5000); r.cmd("R,3,1,0"); CHECK(r.c.flags & F_PLAY); r.run(25000); CHECK(!(r.c.flags & F_PLAY)); CHECK(r.h.has("R,FIM,1")); CHECK(near(r.c.ax[BOOM].q, -35) && near(r.c.ax[BUCKET].q, 50));
    r.cmd("R,3,0"); CHECK(r.h.has("Z,VAZIO")); r.cmd("R,3,1,1"); r.run(40000); CHECK(r.c.flags & F_PLAY); r.run(200, "J,0,50,0,0"); CHECK(!(r.c.flags & F_PLAY));
    r.cmd("R,5,1"); r.cmd("R,3,1"); CHECK(r.h.tx.back() == "Z,VAZIO"); }
  { Rig r; r.arm(); r.h.mv = 6500; r.run(4000); CHECK(r.c.flags & F_WARN); r.h.mv = 5900; r.run(8000); CHECK(r.c.state == LOWBAT && r.h.us[0] == 0); r.cmd("U"); CHECK(r.h.has("Z,BATERIA")); CHECK(r.c.state == LOWBAT);
    r.h.mv = 8200; r.run(5000); CHECK(r.c.state == DISARMED); r.h.mv = 0; r.run(6000); CHECK(r.c.flags & F_NOBAT); r.cmd("U"); CHECK(r.c.state == ARMED); }
  { Rig r; r.cmd("P,abc"); CHECK(r.h.has("O,abc"));
    r.cmd("H"); CHECK(r.h.has("I,ESCAV,1.0.0,Escavadeira,6")); r.cmd("Q"); CHECK(r.h.has("C,fim,1")); }
  { Rig r; r.arm(); r.cmd("G,2"); r.run(300, "J,0,0,0,0"); r.run(6000, "J,0,0,0,0"); CHECK(near(r.c.ax[BOOM].q, 30)); }       // joystick neutro nao cancela pose
  { Rig r; r.arm(); r.run(800, "J,0,0,-100,0"); r.run(600, "J,0,0,0,0"); float q = r.c.ax[STICK].q; r.run(500); CHECK(near(r.c.ax[STICK].q, q, .01f)); }
  { std::mt19937 g(3); Rig r; r.arm(); std::uniform_int_distribution<int> n(0, 62), ch(32, 126); for (int k = 0; k < 200000; k++) { std::string s; for (int i = n(g); i; i--) s += (char)ch(g); r.cmd(s); if (k % 50 == 0) r.c.tick(r.t += 20); } CHECK(r.worst == 0); }
}
void testMove();
int main() { testMove(); testProto(); printf("%d verificacoes, %d falhas\n", total, fails); return fails != 0; }
