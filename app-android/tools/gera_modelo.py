# Converte os STL montados (pasta stl/) no modelo 3D do app. Formato E3D1: malhas com pos int16 (1/100 mm) e normal int8.
import numpy as np, struct, os
R=os.path.dirname(os.path.abspath(__file__))+'/../../'
AM,CZ,ESC,ACO,PRE=(.96,.70,.02),(.37,.41,.46),(.16,.18,.21),(.50,.54,.58),(.07,.075,.085)
# arquivo, grupo (0 chassi 1 torre 2 lanca 3 braco 4 cacamba 5 roda), cor, deslocamento, celula de simplificacao (mm)
P=[('Chassi_1x',0,CZ,(0,0,0),.8),('Tampa_Chassi_1x',0,ESC,(0,0,0),.1),('Torre_1x',1,AM,(0,0,0),.35),('Cabine_1x',1,ESC,(0,0,0),.6),('Tampa_Torre_1x',1,ESC,(0,0,0),.1),
('Anel_Guia_1x',1,ACO,(0,0,0),.8),('Bandeja_Fios_1x',1,ACO,(0,0,0),.1),('Tampa_Fios_1x',1,AM,(0,0,0),.1),('Espacador_3x',1,ACO,(0,0,0),.1),
('Lanca_1x',2,AM,(0,0,0),.25),('Espacador_3x',2,ACO,(75,0,55),.1),('Braco_1x',3,AM,(0,0,0),.25),('Espacador_3x',3,ACO,(75,0,-17),.1),('Cacamba_1x',4,ACO,(0,0,0),.1),('Roda_4x',5,PRE,(0,0,0),.3)]
def load(n):
    b=open(R+'stl/'+n+'.stl','rb').read(); k=int.from_bytes(b[80:84],'little')
    return np.frombuffer(b[84:84+50*k],dtype=np.dtype([('n','<f4',3),('v','<f4',(3,3)),('c','<u2')]))['v'].astype(float)
def simplify(T,cell):   # agrupa vertices proximos (as roscas M3 tem milhares de triangulos invisiveis na tela)
    v=T.reshape(-1,3); key=np.round(v/cell).astype(int); u,inv=np.unique(key,axis=0,return_inverse=True); inv=inv.ravel()
    m=np.stack([np.bincount(inv,v[:,i])/np.bincount(inv) for i in range(3)],1); f=inv.reshape(-1,3)
    f=f[(f[:,0]!=f[:,1])&(f[:,1]!=f[:,2])&(f[:,0]!=f[:,2])]; _,ix=np.unique(np.sort(f,1),axis=0,return_index=True); return m,f[np.sort(ix)]
out=[]; tot=0
# servos SG90, ESP32 e bateria: extraidos do STEP por step_servos.py, com as cores do proprio modelo SERVO_SG90
SC=dict(corpo=((28,55,165),.55),eixo=((240,240,240),.75),fio0=((186,79,7),.45),fio1=((176,17,17),.45),fio2=((119,75,53),.45),esp32=((14,122,75),.05),bateria=((176,57,47),.05))
JOBS=[(n,g,c,load(n)+np.array(off),cell) for n,g,c,off,cell in P]; Z=np.load(os.path.dirname(os.path.abspath(__file__))+'/servos.npz'); B={}
for k in Z.files: n,p,g=k.split('|'); B.setdefault((p,int(g)),[]).append(Z[k])
JOBS+=[('SG90_'+p if p not in('esp32','bateria') else p,g,tuple(x/255 for x in SC[p][0]),np.concatenate(v),SC[p][1]) for (p,g),v in sorted(B.items())]
for n,g,c,T,cell in JOBS:
    m,f=simplify(T,cell); a,b,d=m[f[:,0]],m[f[:,1]],m[f[:,2]]; N=np.cross(b-a,d-a); ar=np.linalg.norm(N,axis=1); ok=ar>1e-6; f,N,ar=f[ok],N[ok],ar[ok]; U=N/ar[:,None]
    inc=[[] for _ in m]
    for i,t in enumerate(f):
        for k in t: inc[k].append(i)
    nv=np.zeros((len(f),3,3))
    for i,t in enumerate(f):
        for j,k in enumerate(t):
            s=inc[k]; q=U[s]@U[i]>.82; x=(N[s]*q[:,None]).sum(0); l=np.linalg.norm(x); nv[i,j]=x/l if l>1e-9 else U[i]
    rec=np.zeros(len(f)*3,dtype=np.dtype([('p','<i2',3),('z','<i2'),('n','i1',4)])); rec['p']=np.round(m[f].reshape(-1,3)*100); rec['n'][:,:3]=np.round(nv.reshape(-1,3)*127)
    out.append(struct.pack('<B3x3fI',g,*c,len(rec))+rec.tobytes()); tot+=len(f); print('%-18s grupo %d  %6d triangulos'%(n,g,len(f)))
d=b'E3D1'+struct.pack('<I',len(out))+b''.join(out); open(R+'app-android/app/src/main/assets/escavadeira.e3d','wb').write(d); print('total',tot,'triangulos',len(d)//1024,'kB')
