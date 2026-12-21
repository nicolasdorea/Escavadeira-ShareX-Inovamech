import sys,re
names=['giro','lanca','braco','cacamba','rFE','rFD','rTE','rTD']; ids={}; t=0; up={}; res={n:[] for n in names}; unit=1
for l in open(sys.argv[1]):
    l=l.strip()
    if l.startswith('$timescale'): u=re.search(r'(\d+)\s*(\w+)',l); unit=int(u[1])*{'ns':1e-3,'us':1,'ps':1e-6}[u[2]]
    if l.startswith('$var'):
        p=l.split(); m=re.search(r'D(\d)',p[4]); 
        if m: ids[p[3]]=names[int(m[1])]
    elif l.startswith('#'): t=int(l[1:])*unit
    elif l and l[0] in '01' and l[1:] in ids:
        n=ids[l[1:]]
        if l[0]=='1': up[n]=t
        elif n in up: r=up.pop(n); res[n].append((r/1e6,round(t-r)))
for n in names:
    v=res[n]; out=[]; 
    for a,w in v:
        if not out or abs(out[-1][1]-w)>60 or a-out[-1][2]>.1: out.append([a,w,a])
        out[-1][2]=a
    per=[b[0]-a[0] for a,b in zip(v,v[1:]) if b[0]-a[0]<.03]
    print(n,'pulsos',len(v),'periodo %.2f ms'%(1e3*sum(per)/len(per)) if per else '', 'min/max',min(w for _,w in v) if v else '-',max(w for _,w in v) if v else '-')
    print('   ',' '.join('%.2fs:%d'%(a,w) for a,w,_ in out)[:330])
print('ANORMAIS')
for n in names:
    print(n,[(round(a,3),w) for a,w in res[n] if w>2050 or w<950], 'ultimo %.3f'%res[n][-1][0], 'alto no fim' if n in up else 'baixo no fim')
print('fim %.3f'%(t/1e6))
