# Extrai do STEP do Fusion os 8 servos SG90 (modelo SERVO_SG90), o ESP32 e a bateria, ja montados, como malhas.
# Rodar com um Python que tenha gmsh e numpy. Saida: servos.npz (lido por gera_modelo.py)
import gmsh, numpy as np, os
H = os.path.dirname(os.path.abspath(__file__)); gmsh.initialize(); gmsh.option.setNumber('General.Terminal', 0)
gmsh.option.setString('Geometry.OCCTargetUnit', 'MM'); gmsh.option.setNumber('Geometry.OCCImportLabels', 1)
gmsh.model.occ.importShapes(H + '/../../escavadeira_fusion.step', highestDimOnly=True); gmsh.model.occ.synchronize()
# cada servo = corpo, eixo, 3 fios (cinco solidos seguidos): primeiro solido, grupo do corpo, grupo do eixo, nome
SV = [(1, 0, 0, 'roda_FE'), (6, 0, 0, 'roda_FD'), (11, 0, 0, 'roda_TE'), (16, 0, 0, 'roda_TD'), (21, 0, 1, 'giro'), (28, 1, 2, 'lanca'), (42, 2, 3, 'braco'), (49, 3, 4, 'cacamba')]
def orient(T):   # todas as faces com o mesmo sentido (vizinhas percorrem a aresta comum ao contrario) e para fora
    u, inv = np.unique(np.round(T.reshape(-1, 3), 4), axis=0, return_inverse=True); f = inv.reshape(-1, 3); ed = {}
    for i, t in enumerate(f):
        for j in range(3): ed.setdefault(frozenset((t[j], t[(j + 1) % 3])), []).append((i, t[j] < t[(j + 1) % 3]))
    flip = {}
    for s0 in range(len(f)):
        if s0 in flip: continue
        flip[s0] = False; st = [s0]
        while st:
            i = st.pop()
            for j in range(3):
                a, b = f[i][j], f[i][(j + 1) % 3]; di = (a < b) != flip[i]
                for k, dk in ed[frozenset((a, b))]:
                    if k != i and k not in flip: flip[k] = dk == di; st.append(k)
    m = np.array([flip[i] for i in range(len(f))]); T = T.copy(); T[m] = T[m][:, ::-1]
    v = np.einsum('ij,ij->i', T[:, 0], np.cross(T[:, 1], T[:, 2])).sum() / 6
    return (T[:, ::-1], -v) if v < 0 else (T, v)
want = {}
for a, g, ge, n in SV:
    for k in range(5): want[a + k] = (ge if k == 1 else g, ('corpo', 'eixo', 'fio0', 'fio1', 'fio2')[k], n)
want[34] = (1, 'esp32', 'esp32'); want[35] = (1, 'bateria', 'bateria')
for d, t in gmsh.model.getEntities(3):   # confere se a numeracao continua valendo
    if t in want and want[t][1] == 'corpo':
        b = gmsh.model.getBoundingBox(d, t); e = sorted([b[3] - b[0], b[4] - b[1], b[5] - b[2]]); assert abs(e[0] - 12) < .3 and abs(e[2] - 32.5) < .3, (t, e)
gmsh.model.occ.remove([(3, t) for _, t in gmsh.model.getEntities(3) if t not in want], recursive=True); gmsh.model.occ.synchronize()
gmsh.option.setNumber('Mesh.MeshSizeFromCurvature', 14); gmsh.option.setNumber('Mesh.MeshSizeMax', 30); gmsh.option.setNumber('Mesh.MeshSizeMin', .3); gmsh.option.setNumber('Mesh.MeshSizeExtendFromBoundary', 0)
gmsh.model.mesh.generate(2); out = {}
for d, t in gmsh.model.getEntities(3):
    tri = []; col = set()
    for fd, ft in gmsh.model.getBoundary([(d, t)], oriented=True):
        col.add(gmsh.model.getColor(2, abs(ft))); ty, _, nd = gmsh.model.mesh.getElements(2, abs(ft))
        for a, nn in zip(ty, nd):
            if a == 2: f = nn.reshape(-1, 3); tri.append(f if ft > 0 else f[:, ::-1])
    f = np.concatenate(tri); ids, xyz, _ = gmsh.model.mesh.getNodes(); P = dict(zip(ids, xyz.reshape(-1, 3))); T = np.array([[P[k] for k in x] for x in f])
    T, vol = orient(T)
    g, k, n = want[t]; out['%s|%s|%d' % (n, k, g)] = T
    if k in ('corpo', 'esp32', 'bateria') or n == 'giro': print(n, k, 'grupo', g, len(T), 'tri  volume %.0f mm3' % abs(vol))
np.savez_compressed(H + '/servos.npz', **out); print(len(out), 'solidos,', sum(len(v) for v in out.values()), 'triangulos'); gmsh.finalize()
