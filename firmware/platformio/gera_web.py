# Gera wokwi-web/: o mesmo firmware no formato do site wokwi.com, em so 3 arquivos para colar.
import os, re, shutil

H = os.path.dirname(os.path.abspath(__file__))
W, C, NL = H + '/../wokwi-web', H + '/lib/EscavCore/src/', '\n'
os.makedirs(W, exist_ok=True)
seen = set()


def rd(p):
    return open(p, encoding='utf-8').read()


def flat(txt, base):
    out = []
    for l in txt.split(NL):
        m = re.match(r'\s*#include\s+["<]([\w./]+)[">]', l)
        f = m and next((b + m[1] for b in (base, C, H + '/src/') if os.path.exists(b + m[1])), None)
        if f:
            if os.path.abspath(f) not in seen:
                seen.add(os.path.abspath(f))
                out += ['// ---- ' + m[1], flat(rd(f), os.path.dirname(f) + '/')]
        elif l.strip() != '#pragma once':
            out.append(l)
    return NL.join(out)


AJUDA = rd(H + '/../comandos.txt').strip()
INO = ('// Escavadeira ESP32: simulacao no Wokwi. Gerado por gera_web.py a partir de firmware/src e comandos.txt.' + NL
       + '// Aperte PLAY e digite no Serial Monitor, uma linha por vez, com Enter:' + NL + '//' + NL
       + NL.join('//  ' + l for l in AJUDA.split(NL)) + NL + NL
       + '#define SEM_BLE 1   // o Wokwi nao simula Bluetooth: mesmos comandos pela serial' + NL
       + '#define DIGITADO 1  // comandos digitados a mao: sem parada por falta de sinal e sem repetir telemetria igual' + NL
       + 'static const char AJUDA[] = R"AJ(' + NL + AJUDA + NL + ')AJ";' + NL
       + '#include "escavadeira.h"' + NL + 'void setup() { escavSetup(); Serial.println("Digite ? para ver todos os comandos"); }' + NL + 'void loop() { escavLoop(); }' + NL)
body = flat(rd(H + '/src/main.cpp'), H + '/src/')
body = body.replace('void setup() {', 'inline void escavSetup() {').replace('void loop() {', 'inline void escavLoop() {')
for n, s in (('sketch.ino', INO), ('escavadeira.h', '#pragma once' + NL + body)):
    open(W + '/' + n, 'w', encoding='utf-8', newline=NL).write(s)
shutil.copy(H + '/diagram.json', W + '/diagram.json')
for f in ('pca9685.chip.c', 'pca9685.chip.json'): shutil.copy(H + '/chips/' + f, W + '/' + f)
print([(f, os.path.getsize(W + '/' + f)) for f in ('sketch.ino', 'escavadeira.h', 'diagram.json')])
