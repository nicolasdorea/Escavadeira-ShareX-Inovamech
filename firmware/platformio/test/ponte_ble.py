"""Escavadeira virtual por BLE: servidor Nordic UART (Bumble) ligado ao gemeo do firmware.
Uso: python ponte_ble.py [transporte] [--tcp host:porta]  (tcp = Wokwi/RFC2217 em modo cru)"""
import asyncio, sys
from bumble.device import Device, DeviceConfiguration
from bumble.core import AdvertisingData, UUID
from bumble.gatt import Service, Characteristic, CharacteristicValue
from bumble.hci import Address
from bumble.transport import open_transport
NUS, RXU, TXU = ('6E400001-B5A3-F393-E0A9-E50E24DCCA9E', '6E400002-B5A3-F393-E0A9-E50E24DCCA9E', '6E400003-B5A3-F393-E0A9-E50E24DCCA9E')
LOG = open(sys.argv[2] if len(sys.argv) > 2 else 'ponte.log', 'w', buffering=1)
def log(*a): print(*a, file=LOG)
async def main():
    fw = await asyncio.create_subprocess_exec(r'E:\projetos\Escavadeiramovel\firmware\build\gemeo.exe', stdin=asyncio.subprocess.PIPE, stdout=asyncio.subprocess.PIPE)
    async with await open_transport(sys.argv[1] if len(sys.argv) > 1 else 'android-netsim') as t:
        dev = Device.from_config_with_hci(DeviceConfiguration(name='Escavadeira', address=Address('F0:E5:CA:AD:E1:01')), t.source, t.sink)
        buf = bytearray(); conn = None
        def rx(c, v):
            for l in (buf + v).split(b'\n')[:-1]:
                s = l.decode(errors='replace')
                if s[:1] not in 'P': log('APP>', s)
                fw.stdin.write(l + b'\n')
            buf[:] = (buf + v).split(b'\n')[-1]
        tx = Characteristic(TXU, Characteristic.Properties.NOTIFY, Characteristic.READABLE, b'')
        rxc = Characteristic(RXU, Characteristic.Properties.WRITE | Characteristic.Properties.WRITE_WITHOUT_RESPONSE, Characteristic.WRITEABLE, CharacteristicValue(write=rx))
        dev.add_service(Service(NUS, [tx, rxc]))
        dev.advertising_data = bytes(AdvertisingData([(AdvertisingData.FLAGS, bytes([6])), (AdvertisingData.INCOMPLETE_LIST_OF_128_BIT_SERVICE_CLASS_UUIDS, bytes(UUID(NUS)))]))
        dev.scan_response_data = bytes(AdvertisingData([(AdvertisingData.COMPLETE_LOCAL_NAME, b'Escavadeira')]))
        @dev.on('connection')
        def _(c):
            nonlocal conn; conn = c; log('CONECTOU')
            @c.on('disconnection')
            def _(r):
                nonlocal conn; conn = None; log('CAIU', r); buf.clear(); fw.stdin.write(b'!down\n'); asyncio.ensure_future(dev.start_advertising(auto_restart=False))
        await dev.power_on(); await dev.start_advertising(auto_restart=False); log('ANUNCIANDO')
        async def ctl():   # comandos do testador pelo arquivo ponte.cmd
            import os
            while True:
                await asyncio.sleep(.2)
                if os.path.exists('ponte.cmd'):
                    for s in open('ponte.cmd').read().split('\n'):
                        if s == 'derruba' and conn: await conn.disconnect()
                        elif s: fw.stdin.write(s.encode() + b'\n')
                    os.remove('ponte.cmd')
        asyncio.ensure_future(ctl()); k = 0
        while True:
            l = await fw.stdout.readline()
            if not l: break
            s = l.strip().decode(); k += 1
            if s.startswith('#US') or s[0] not in 'TO' or k % 20 == 0: log('FW ', s)
            if s.startswith('#'): continue
            if conn:
                m = conn.att_mtu - 3; d = s.encode() + b'\n'
                for i in range(0, len(d), m):
                    try: await dev.notify_subscriber(conn, tx, d[i:i+m])
                    except Exception as e: log('notify', e)
asyncio.run(main())
