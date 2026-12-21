# Ponte serial -> TCP: roda no PC onde o ESP32 esta no USB.
# Quem conectar em <ip-radmin>:5000 le o serial do ESP32 e pode mandar linhas para ele.
# Uso:  python ponte_serial.py              (acha a porta do ESP32 sozinho)
#       python ponte_serial.py COM5         (porta escolhida)
import socket, sys, threading
import serial, serial.tools.list_ports

BAUD, PORTA_TCP = 115200, 5000

def acha_porta():
    ps = list(serial.tools.list_ports.comports())
    for p in ps:
        if any(c in (p.description + p.hwid).upper() for c in ('CP210', 'CH340', 'CH910', 'USB SERIAL', '10C4:EA60', '1A86:')):
            return p.device
    print('Portas encontradas:', [p.device + ' ' + p.description for p in ps] or 'nenhuma')
    sys.exit('Nao achei o ESP32. Rode de novo informando a porta, ex.: python ponte_serial.py COM5')

def ip_radmin():   # so escuta na rede do Radmin (26.x.x.x), nunca na rede local/Wi-Fi
    for ip in socket.gethostbyname_ex(socket.gethostname())[2]:
        if ip.startswith('26.'):
            return ip
    sys.exit('Radmin VPN nao esta ligado (nenhum IP 26.x.x.x). Ligue e entre na rede antes.')

porta = sys.argv[1] if len(sys.argv) > 1 else acha_porta()
ser = serial.Serial(); ser.port, ser.baudrate, ser.timeout = porta, BAUD, 0.1
ser.dtr = ser.rts = False          # abrir a porta nao reinicia o ESP32
ser.open()
ip = ip_radmin()
srv = socket.socket(); srv.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1); srv.bind((ip, PORTA_TCP)); srv.listen(1)
print('Ponte pronta: %s <-> %s:%d  (Ctrl+C para sair)' % (porta, ip, PORTA_TCP))

while True:
    cli, de = srv.accept(); print('Conectado:', de[0]); vivo = [True]
    def rede_para_esp():
        while vivo[0]:
            try: d = cli.recv(1024)
            except OSError: d = b''
            if not d: vivo[0] = False; break
            ser.write(d)
    threading.Thread(target=rede_para_esp, daemon=True).start()
    while vivo[0]:
        d = ser.read(1024)
        if d:
            sys.stdout.write(d.decode('utf-8', 'replace')); sys.stdout.flush()   # mostra na tela do amigo tambem
            try: cli.sendall(d)
            except OSError: vivo[0] = False
    cli.close(); print('\nDesconectado. Esperando de novo...')
