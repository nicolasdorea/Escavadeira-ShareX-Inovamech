# Gera o esquema eletrico (SVG). Os pinos sao lidos do firmware: se mudar la, muda aqui.
import re, os
H = os.path.dirname(os.path.abspath(__file__)); src = open(H + '/../firmware/platformio/src/main.cpp', encoding='utf-8').read()
def arr(n): return [int(x) for x in re.findall(r'\d+', re.search(n + r'[^=]*=\s*\{([^}]*)\}', src)[1])]
def one(n): return int(re.search(n + r'\s*=\s*(\d+)', src)[1])
CANAL = arr('CANAL_SERVO'); BAT = one('PIN_BAT'); SDA = one('PIN_SDA'); SCL = one('PIN_SCL')
NAMES = ['Giro', 'Lança', 'Braço', 'Caçamba', 'Roda frente esq.', 'Roda frente dir.', 'Roda trás esq.', 'Roda trás dir.']
R, V, S, K = '#d23f36', '#c47a00', '#2f7fd6', 'currentColor'
o = []
def w(c, *p): o.append('<polyline points="%s" fill="none" stroke="%s" stroke-width="2"/>' % (' '.join('%g,%g' % q for q in p), c))
def dot(x, y, c=K): o.append('<circle cx="%g" cy="%g" r="4" fill="%s"/>' % (x, y, c))
def t(x, y, s, a='start', sz=13, b=0, c=K): o.append('<text x="%g" y="%g" text-anchor="%s" font-size="%g" font-weight="%d" fill="%s">%s</text>' % (x, y, a, sz, 700 if b else 400, c, s))
def box(x, y, ww, h): o.append('<rect x="%g" y="%g" width="%g" height="%g" fill="none" stroke="currentColor" stroke-width="2"/>' % (x, y, ww, h))
def res(x, y1, y2): box(x - 8, y1, 16, y2 - y1)
def cap(x, y, pol=0):
    w(K, (x - 16, y - 5), (x + 16, y - 5)); w(K, (x - 16, y + 5), (x + 16, y + 5))
    if pol: t(x - 22, y - 10, '+', 'middle', 15, 1)
G, P = 720, 60
w(K, (60, G), (1320, G)); t(64, G + 22, 'GND comum: bateria, conversor, ESP32, PCA9685 e servos', b=1)
w(R, (530, P), (1270, P)); t(850, P - 12, '+5 V  (só servos)', 'middle', 15, 1, R)
# bateria, fusivel, chave
w(V, (90, 330), (90, 140), (115, 140)); box(115, 132, 50, 16); w(V, (115, 140), (165, 140)); t(140, 122, 'F1 5 A', 'middle')
w(V, (165, 140), (205, 140)); dot(205, 140, V); w(K, (205, 140), (246, 120)); dot(250, 140, V); t(228, 108, 'S1 chave', 'middle'); w(V, (250, 140), (370, 140)); t(262, 162, '7,4 V', c=V, b=1)
for k, y in enumerate((330, 390)):
    w(K, (66, y), (114, y)); o.append('<line x1="78" y1="%d" x2="102" y2="%d" stroke="currentColor" stroke-width="6"/>' % (y + 16, y + 16))
w(K, (90, 346), (90, 390)); w(K, (90, 406), (90, G)); dot(90, G); t(124, 335, '+', sz=16, b=1); t(124, 372, 'BT1', b=1); t(124, 392, 'LiPo 2S'); t(124, 409, '1300 mAh')
# UBEC
box(370, 110, 130, 105); t(435, 158, 'XL4015', 'middle', 15, 1); t(435, 177, 'ajustar 5,0 V', 'middle'); t(376, 135, 'IN+', sz=11); t(376, 200, 'IN−', sz=11); t(494, 135, 'OUT+', 'end', 11); t(494, 200, 'OUT−', 'end', 11)
w(R, (500, 140), (530, 140), (530, P)); w(K, (370, 190), (350, 190), (350, G)); dot(350, G); w(K, (500, 190), (515, 190), (515, 232), (350, 232)); dot(350, 232)
# divisor
dot(310, 140, V); w(V, (310, 140), (310, 290)); res(310, 290, 350); t(296, 317, 'R1', 'end', b=1); t(296, 334, '100 kΩ', 'end'); w(S, (310, 350), (310, 440)); res(310, 440, 500); t(296, 467, 'R2', 'end', b=1); t(296, 484, '47 kΩ', 'end'); w(K, (310, 500), (310, G)); dot(310, G)
dot(310, 400, S); w(S, (310, 400), (210, 400), (210, 465)); cap(210, 470); w(K, (210, 475), (210, G)); dot(210, G); t(186, 467, 'C2', 'end', b=1); t(186, 484, '100 nF', 'end')
# C1
dot(570, P, R); w(R, (570, P), (570, 500)); cap(570, 505, 1); w(K, (570, 510), (570, G)); dot(570, G); t(546, 548, 'C1', 'end', b=1); t(546, 565, '1000 µF', 'end'); t(546, 582, '10 V', 'end')
# ESP32
box(640, 220, 170, 420); t(725, 420, 'ESP32', 'middle', 18, 1); t(725, 442, 'DevKit V1', 'middle'); t(725, 460, '30 pinos', 'middle')
for n, y in (('VIN', 280), ('GND', 340), ('D%d' % BAT, 400)): t(648, y + 5, n)
dot(330, 140, V); w(V, (330, 140), (330, 90), (615, 90), (615, 280), (640, 280)); t(430, 82, 'VIN direto da bateria', 'middle', 12, 1, V); w(K, (640, 340), (592, 340), (592, G)); dot(592, G); w(S, (310, 400), (640, 400)); t(420, 392, 'medida da bateria', 'middle', 12, c=S)
# ESP32 -> PCA9685 (I2C)
for n, y in (('D%d SDA' % SDA, 300), ('D%d SCL' % SCL, 340), ('3V3', 420)): t(802, y + 5, n, 'end')
box(870, 220, 140, 420); t(878, 250, 'PCA9685', sz=15, b=1); t(878, 268, 'I2C 0x40', sz=12)
for n, y in (('SDA', 300), ('SCL', 340), ('VCC', 420), ('OE', 500), ('GND', 540)): t(878, y + 5, n, sz=12)
w(S, (810, 300), (870, 300)); w(S, (810, 340), (870, 340)); t(840, 292, 'SDA', 'middle', 11, c=S); t(840, 332, 'SCL', 'middle', 11, c=S)
w(R, (810, 420), (870, 420)); t(840, 412, '3,3 V', 'middle', 11, c=R)
w(K, (870, 500), (845, 500), (845, G)); dot(845, G); w(K, (870, 540), (845, 540)); dot(845, 540)
dot(940, P, R); w(R, (940, P), (940, 220)); t(948, 210, 'V+ (borne)', sz=12, c=R)
# servos nos canais da PCA9685
ys = [250 + 50 * i for i in range(8)]
for i, y in enumerate(ys):
    t(1002, y + 5, 'PWM%d' % CANAL[i], 'end', 12); w(S, (1010, y), (1060, y))
    box(1060, y - 20, 165, 40); t(1070, y - 3, 'M%d' % (i + 1), b=1); t(1096, y - 3, NAMES[i]); t(1070, y + 14, 'SG90 de ' + ('180°' if i < 4 else '360°'), sz=12)
    w(R, (1225, y - 9), (1270, y - 9)); dot(1270, y - 9, R); w(K, (1225, y + 9), (1300, y + 9)); dot(1300, y + 9)
w(R, (1270, P), (1270, ys[-1] - 9)); w(K, (1300, ys[0] + 9), (1300, G)); dot(1300, G)
body = '\n'.join(o); lab = 'Esquema elétrico: bateria LiPo 2S, fusível e chave; o ESP32 recebe a bateria direto no VIN e o XL4015 (5 V) alimenta só a placa PCA9685 e os servos; a PCA9685 comanda oito servos SG90 por I2C; medida da bateria no GPIO %d' % BAT
inner = '<svg xmlns="http://www.w3.org/2000/svg" viewBox="40 24 1290 732" role="img" aria-label="%s" font-family="Barlow,Arial,sans-serif"%s>%s%s</svg>'
open(H + '/esquema_inline.svg', 'w', encoding='utf-8').write(inner % (lab, '', '', body))
open(H + '/esquema_eletrico.svg', 'w', encoding='utf-8').write(inner % (lab, ' color="#1b2530" width="1935" height="1098"', '<rect x="40" y="24" width="1290" height="732" fill="#fff"/>', body))
print('canais', CANAL, 'SDA', SDA, 'SCL', SCL, 'BAT', BAT)
