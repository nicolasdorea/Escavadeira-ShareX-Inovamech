# Gera diagram.json (site e CLI) e diagrama_teste.json (com analisador logico nas saidas da PCA9685).
# Canais lidos do firmware: se mudar CANAL_SERVO em src/main.cpp, muda aqui.
import json, re, copy
src = open('src/main.cpp', encoding='utf-8').read()
CANAL = [int(x) for x in re.findall(r'\d+', re.search(r'CANAL_SERVO[^=]*=\s*\{([^}]*)\}', src)[1])]
NOMES = ['giro', 'lanca', 'braco', 'cacamba', 'rodaFE', 'rodaFD', 'rodaTE', 'rodaTD']
COR = ['orange', 'gold', 'yellow', 'white', 'cyan', 'blue', 'violet', 'magenta']
P = [{"type": "wokwi-esp32-devkit-v1", "id": "esp", "top": 0, "left": 0, "attrs": {}},
     {"type": "chip-pca9685", "id": "pca", "top": -40, "left": 190, "attrs": {}},
     {"type": "wokwi-text", "id": "t_pca", "top": -70, "left": 190, "attrs": {"text": "PCA9685 (I2C 0x40)"}}]
C = [["esp:TX0", "$serialMonitor:RX", "", []], ["esp:RX0", "$serialMonitor:TX", "", []],
     ["pca:SDA", "esp:D21", "green", ["h0"]], ["pca:SCL", "esp:D22", "purple", ["h0"]],
     ["pca:VCC", "esp:3V3", "red", ["h0"]], ["pca:GND", "esp:GND.1", "black", ["h0"]], ["pca:OE", "esp:GND.1", "black", ["h0"]]]
for i, n in enumerate(NOMES):
    k = CANAL[i]
    top = -250 + i * 115 if i < 4 else -250 + (i - 4) * 115
    P.append({"type": "wokwi-servo", "id": n, "top": top, "left": 420 if i < 4 else -330, "attrs": {"horn": "double" if i in (0, 4, 5, 6, 7) else "single", "hornColor": "#f5b301" if i < 4 else "#1e64c8"}})
    P.append({"type": "wokwi-text", "id": "t_" + n, "top": top - 12, "left": 430 if i < 4 else -320, "attrs": {"text": "%s (canal %d%s)" % (n, k, "" if i < 4 else ", 360: meio = parada")}})
    C += [[f"{n}:PWM", f"pca:PWM{k}", COR[i], ["h0"]], [f"{n}:V+", "esp:VIN", "red", ["h0"]],
          [f"{n}:GND", "esp:GND.1" if i < 4 else "esp:GND.2", "black", ["h0"]]]
P += [{"type": "wokwi-slide-potentiometer", "id": "bateria", "top": 260, "left": 60, "attrs": {"travelLength": "30", "value": "788"}},
      {"type": "wokwi-text", "id": "t_bat", "top": 240, "left": 70, "attrs": {"text": "bateria (no real: divisor 100k/47k)"}}]
C += [["bateria:SIG", "esp:D34", "gray", ["v0"]], ["bateria:VCC", "esp:3V3", "red", ["v0"]], ["bateria:GND", "esp:GND.1", "black", ["v0"]]]
D = {"version": 1, "author": "Escavadeira", "editor": "wokwi", "parts": P, "connections": C, "dependencies": {}}
json.dump(D, open('diagram.json', 'w', encoding='utf-8'), indent=1, ensure_ascii=False)
T = copy.deepcopy(D)
T['parts'].append({"type": "wokwi-logic-analyzer", "id": "logica", "top": -60, "left": -640, "attrs": {"filename": "sinais"}})
T['connections'] += [["logica:D%d" % i, "pca:PWM%d" % CANAL[i], "gray", ["h0"]] for i in range(8)]
json.dump(T, open('diagrama_teste.json', 'w', encoding='utf-8'), indent=1, ensure_ascii=False)
print('canais', CANAL)
