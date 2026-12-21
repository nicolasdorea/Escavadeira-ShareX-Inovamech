# Mini Escavadeira Didática — ESP32 + PCA9685

Projeto desenvolvido para a disciplina **Informática Aplicada**, Engenharia Civil, Universidade do Estado da Bahia (UNEB).
**Docente:** Prof. Robson Marinho

## Equipe
* **Nícolas da Silva Dórea**
* **Guilherme Pires dos Santos Guimarães**
* **Jezreel Victor Sales Rocha**

---

## O que tem aqui

Uma escavadeira de brinquedo impressa em 3D, controlada por um **ESP32** e por um **app Android via Bluetooth**:

* **4 servos de posição:** giro da torre, lança, braço e caçamba
* **4 servos de 360°:** rodas
* **Placa PCA9685:** gera os 8 sinais de servo e recebe comandos do ESP32 pelo I2C
* **Bateria LiPo 2S (7,4 V):** com medição de tensão e corte automático em 6,2 V

O repositório também traz a **modelagem por Redes de Petri** (P/T e CPN), feita na primeira parte da disciplina.

![Modelo atual (vista explodida)](docs/imagens/modelo_atual.png)

---

## Estrutura

```text
├── firmware/
│   ├── arduino-ide/Escavadeira_ESP32/   # sketch para a Arduino IDE (anticolisão desativada)
│   ├── platformio/                      # mesmo firmware em PlatformIO, com testes e simulação
│   │   ├── src/  lib/EscavCore/         # código: controle, cinemática, protocolo
│   │   ├── test/                        # testes do núcleo (rodam no PC)
│   │   └── chips/  scenarios/           # chip PCA9685 e cenários para o Wokwi
│   ├── wokwi-web/                       # arquivos para colar no wokwi.com
│   ├── bin/escavadeira_esp32.bin        # firmware pronto para gravar (endereço 0x0)
│   └── comandos.txt                     # comandos aceitos pela serial e pelo Bluetooth
├── app-android/                         # app de controle (Kotlin + Jetpack Compose)
│   └── release/Escavadeira.apk          # app pronto para instalar
├── eletrica/                            # esquema elétrico (PNG, PDF, SVG) e o gerador
├── cad/
│   ├── fusion/  step/  solidcraft/      # modelos 3D
│   ├── stl_impressao/                   # peças já orientadas para imprimir
│   ├── stl_montagem/                    # peças na posição de montagem
│   └── versoes_anteriores/              # versão com MG90S e versão sem fiação
├── petri/                               # Redes de Petri: P/T (HP SIM), CPN (CPN Tools) e simulação em Python
├── docs/                                # manual de montagem, relatório final e imagens
├── ferramentas/                         # ponte serial pela rede (ponte.ps1 / ponte_serial.py)
└── legado/                              # arquivos antigos mantidos para referência
```

---

## Ligação elétrica

![Esquema elétrico](eletrica/esquema_eletrico.png)

| ESP32 | PCA9685 / outro |
|---|---|
| GPIO 21 (SDA) | SDA |
| GPIO 22 (SCL) | SCL |
| 3V3 | VCC (lógica, **nunca 5 V**) |
| GND | GND e OE |
| VIN | **+ da bateria, direto** (depois do fusível e da chave) |
| GPIO 34 | divisor 100 kΩ / 47 kΩ da bateria |

Os servos recebem energia **só** pelo borne verde **V+** da PCA9685, vinda do regulador ajustado em 5,0 V. Coloque um capacitor de 1000 µF no V+/GND da PCA. Todos os GNDs são ligados juntos.

| Canal PCA | Servo |
|---|---|
| 0 | Giro |
| 1 | Lança |
| 2 | Braço |
| 3 | Caçamba |
| 4 / 5 | Roda frente esquerda / direita |
| 6 / 7 | Roda trás esquerda / direita |

---

## Como usar

### Gravar o firmware
* **Arduino IDE:** abra `firmware/arduino-ide/Escavadeira_ESP32/Escavadeira_ESP32.ino`. Instale o suporte ESP32 e a biblioteca **NimBLE-Arduino 1.4.x**. Placa: **DOIT ESP32 DEVKIT V1**. Veja o `LEIA-ME.txt` da pasta.
* **PlatformIO:** dentro de `firmware/platformio`, rode `pio run -e robo -t upload`.
* **Sem compilar:** grave `firmware/bin/escavadeira_esp32.bin` no endereço `0x0` (ex.: `esptool.py write_flash 0x0 escavadeira_esp32.bin`).

### App
Instale `app-android/release/Escavadeira.apk` no celular, ligue o Bluetooth e procure por **Escavadeira**. Para controlar, arme a máquina no app.

### Simulação
* **Wokwi (site):** https://wokwi.com/projects/481680687259156481. Para atualizar o projeto, cole os arquivos de `firmware/wokwi-web/`.
* **Testes do núcleo (no PC):** dentro de `firmware/platformio/test/test_core`, rode `g++ -std=gnu++17 t_move.cpp t_proto.cpp -o t && ./t`.

### Redes de Petri
Veja `petri/README.md`. Simulação matricial: `python petri/simulacao_petri_escavadeira.py`.

---

## Situação atual (testes no hardware)

* O ESP32 se comunica com a PCA9685, os comandos chegam e as rodas funcionam bem, inclusive no chão.
* **Sem o USB, o app mostra "Sem telemetria":** o ESP32 reinicia porque o regulador XL4015 precisa de pelo menos 8 V na entrada, e a bateria 2S fica entre 6,2 e 8,4 V. **Correção:** alimentar o VIN do ESP32 direto pela bateria, como no esquema.
* **A lança, o braço e o giro (SG90) fazem força mas sobem devagar ou não sobem:** falta torque. Próximo passo: trocar por **MG90S** (mesmo tamanho; já existe uma versão do CAD em `cad/versoes_anteriores/MG90S`) e usar um UBEC 5 V / 5 A para os servos.
* O divisor de tensão da bateria (GPIO 34) ainda não foi ligado; sem ele, o corte por bateria baixa não funciona.
* Na versão Arduino IDE, a anticolisão geométrica está **desativada**, porque a geometria ainda não foi conferida na máquina real. Opere devagar e com a área livre.

### Economia de energia (firmware atual)
* Rodas paradas ficam sem pulso, e o servo 360° desliga.
* Telemetria a 10 Hz em movimento e 4 Hz com a máquina parada.
* CPU do ESP32 a 80 MHz.
