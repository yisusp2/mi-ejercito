"""Genera la malla (tres niveles de detalle) y las texturas del Quebrantacumbres.   python3 crear.py <carpeta assets/miejercito>"""
import sys, gzip, struct, os
import numpy as np, xatlas
from PIL import Image
from scipy.ndimage import distance_transform_edt as edt
import forma as F, piezas as Z, pintura as C
from ruido import noise

LADO, PELO = 1024, 224   # la franja de abajo es de los mechones
ALTO = LADO+PELO

def nivel(d):
    piel = Z.piel(*d["piel"]); rocas = Z.placas(d["placa"]); resto = Z.ojos(d["ojo"])+Z.cuernos(*d["cuerno"])+Z.garras(*d["garra"])
    if d["diente"]: resto += Z.dientes(*d["diente"])+Z.lengua(5, 8)
    if d["cristal"]: resto += Z.cristales()
    m = Z.mechones(piel, rocas, d["mechones"], d["tramos"], d["ancho"], d["dens"], False)
    todo = piel+resto+rocas
    return sorted(todo, key=lambda p: not p.nombre.startswith("ojo")), m      # los ojos delante: se pintan otra vez con brillo

def reparte(piezas):
    """Despliega todas las piezas en el atlas."""
    lo, hi, best = 20., 420., None
    for paso in range(10):
        k = (lo+hi)/2 if paso < 9 else best; at = xatlas.Atlas()
        for p in piezas: at.add_mesh((p.v*p.escala).astype(np.float32), p.t.astype(np.uint32), p.n.astype(np.float32))
        po = xatlas.PackOptions(); po.resolution = LADO; po.texels_per_unit = k; po.padding = 3; po.bilinear = False; po.bruteForce = False
        at.generate(xatlas.ChartOptions(), po)
        if at.atlas_count == 1 and at.width <= LADO and at.height <= LADO: lo = k; best = k
        else: hi = k
    print("texeles por bloque", round(k), at.width, at.height)
    for i, p in enumerate(piezas):
        mp, t, uv = at[i]; p.t0, p.t, p.mapa = p.t, t.astype(int), mp.astype(int); p.uv = uv*np.array([at.width, at.height])/LADO*np.array([1, LADO/ALTO])

def hornea(piezas):
    """Para cada texel busca su punto en la malla y lo pinta."""
    img = np.zeros((ALTO, LADO, 4)); brillo = np.zeros((ALTO, LADO, 4))
    for p in piezas:
        v, n = p.v[p.mapa], p.n[p.mapa]; X, Y, B, I = [], [], [], []
        for i, (a, b, c) in enumerate(p.t):
            q = p.uv[[a, b, c]]*(LADO, ALTO); x0, y0 = np.floor(q.min(0)-1).astype(int); x1, y1 = np.ceil(q.max(0)+1).astype(int)
            gx, gy = np.meshgrid(np.arange(max(x0, 0), min(x1, LADO-1)+1), np.arange(max(y0, 0), min(y1, LADO-1)+1)); gx, gy = gx.ravel(), gy.ravel()
            A = (q[1, 0]-q[0, 0])*(q[2, 1]-q[0, 1])-(q[2, 0]-q[0, 0])*(q[1, 1]-q[0, 1])
            if abs(A) < 1e-9: continue
            px, py = gx+.5-q[0, 0], gy+.5-q[0, 1]
            w1 = (px*(q[2, 1]-q[0, 1])-(q[2, 0]-q[0, 0])*py)/A; w2 = ((q[1, 0]-q[0, 0])*py-px*(q[1, 1]-q[0, 1]))/A; w0 = 1-w1-w2
            tol = -.8/np.sqrt(abs(A)); ok = (w0 >= tol) & (w1 >= tol) & (w2 >= tol)
            X.append(gx[ok]); Y.append(gy[ok]); B.append(np.stack([w0, w1, w2], 1)[ok]); I.append(np.full(ok.sum(), i))
        X, Y, B, I = map(np.concatenate, (X, Y, B, I)); dentro = B.min(1) >= 0; B = np.clip(B, 0, 1); B /= B.sum(1, keepdims=True)
        o = np.argsort(dentro, kind="stable"); X, Y, B, I = X[o], Y[o], B[o], I[o]     # lo de dentro pisa los bordes
        P = (v[p.t[I]]*B[..., None]).sum(1); N = Z.norm((n[p.t[I]]*B[..., None]).sum(1)); g = None
        if p.nombre == "cuerpo": c = C.cuerpo(P, N)*C.oclusion(P, N, "cuerpo")[:, None]
        elif p.nombre == "cabeza": c = C.cara(P, N)*C.oclusion(P, N, "cabeza")[:, None]
        elif p.nombre == "mandibula": c = C.mandibula(P, N)*C.oclusion(P, N, "cabeza")[:, None]
        elif p.nombre == "placa":
            canto = C.rampa(np.minimum(F.cuerpo(P), F.cabeza(P)), .012, .05)*(1-np.clip(B.min(1)*9, 0, 1)); hondo = C.rampa(np.minimum(F.cuerpo(P), F.cabeza(P)), -.004, .022)
            c = C.roca(P, N, canto*hondo)*(.45+.55*hondo)[:, None]
        elif p.nombre.startswith("cuerno"):
            k = np.array(Z.CUERNO_ALTO if p.nombre[-1] == "0" else Z.CUERNO_BAJO); cu = Z.curva(k, 80)*np.array([[1 if p.nombre[-2] == "I" else -1, 1, 1]])
            u = np.argmin(((P[:, None]-cu[None])**2).sum(2), 1)/79.; c = C.cuerno(P, N, u)*(.55+.45*C.rampa(u, .02, .16))[:, None]
        elif p.nombre == "garra": r = noise(P, 60, 5, 3); c = np.array([[52., 47, 44]])*(1+.45*r)[:, None]+np.clip(N[:, 1:2], 0, 1)*22
        elif p.nombre == "diente":
            y = np.abs(P[:, 1]-(.995 if p.w[0, F.INDICE["cabeza"]] else .938)); c = C.mix(np.tile([[132., 104, 66]], (len(P), 1)), [214, 202, 168], C.rampa(y, .004, .035))*(.94+.12*noise(P, 90, 5, 2))[:, None]
        elif p.nombre == "lengua": c = np.array([[150., 62, 58]])*(.85+.2*noise(P, 110, 5, 2)-.3*np.exp(-(P[:, 0]/.006)**2))[:, None]
        elif p.nombre == "cristal":
            c = C.mix(np.tile([[92., 80, 72]], (len(P), 1)), [158, 136, 110], C.rampa(P[:, 1]*3 % 1, .1, .9))*(1+.25*noise(P, 40, 5, 2))[:, None]
            c = C.mix(c, [206, 192, 168], C.rampa(1-B.min(1)*8, .5, 1)*.5)
        elif p.nombre.startswith("parpado"): c = C.piel(P, N, "cabeza")*.62
        elif p.nombre.startswith("ojo"):
            s = 1 if p.nombre[-1] == "I" else -1; ce = np.array(F.OJO)*(s, 1, 1); a = Z.norm(np.array([[s*.26, -.03, 1.0]]))[0]; r = Z.norm(np.cross([0, 1, 0], a)); u = np.cross(a, r); q = (P-ce)/F.R_OJO; x, y = q @ r, q @ u
            d = np.hypot(x, y); fib = noise(np.c_[np.arctan2(y, x)*4, d*2, d*0], 2.4, 5, 2)
            c = C.mix(np.tile([[240., 150, 40]], (len(P), 1)), [214, 84, 14], C.rampa(d+fib*.12, .15, .62)); c = C.mix(c, [40, 16, 10], C.rampa(d, .66, .78))
            pup = (x/.10)**2+(y/.40)**2; c = C.mix(c, [16, 6, 4], 1-C.rampa(pup, .7, 1.2)); g = np.c_[c*np.array([[.80, .46, .22]])*(1-C.rampa(d, .62, .74))[:, None]*(C.rampa(pup, .7, 1.2))[:, None], np.full(len(c), 255)]
        img[Y, X, :3] = np.clip(c, 0, 255); img[Y, X, 3] = 255
        if g is not None: brillo[Y, X] = np.clip(g, 0, 255)
    v = img[:LADO, :, 3] == 0; i = edt(v, return_distances=False, return_indices=True); img[:LADO, :, :3] = img[i[0], i[1], :3]
    img[:LADO, :, 3] = 255
    b = LADO//12
    for k in range(12): img[LADO:, k*b:(k+1)*b] = C.mechon(b, PELO, k)
    return img.round().astype(np.uint8), brillo.round().astype(np.uint8)

def empareja(t, v):
    """Junta triangulos vecinos en cuadrilateros: la mitad de vertices que mandar a la grafica."""
    from collections import defaultdict
    ar = defaultdict(list)
    for i, f in enumerate(t):
        for k in range(3): ar[tuple(sorted((f[k], f[(k+1) % 3])))].append((i, k))
    n = Z.norm(np.cross(v[t[:, 1]]-v[t[:, 0]], v[t[:, 2]]-v[t[:, 0]])); can = []
    for e, l in ar.items():
        if len(l) == 2:
            (i, a), (j, b) = l; can.append((-(n[i] @ n[j])*2+np.linalg.norm(v[e[0]]-v[e[1]])*-1.5, i, a, j, b))
    can.sort(); uso = np.zeros(len(t), bool); q = []
    for c, i, a, j, b in can:
        if uso[i] or uso[j] or n[i] @ n[j] < .55: continue
        uso[i] = uso[j] = True; q.append((t[i][a], t[j][(b+2) % 3], t[i][(a+1) % 3], t[i][(a+2) % 3]))
    return np.array(q+[(f[0], f[1], f[2], f[2]) for f, u in zip(t, uso) if not u])

def junta(piezas, m):
    """Vertices de piel (posicion, normal, pesos) y esquinas (vertice, uv, color)."""
    V, N, W, S, E, UV, K, Q = [], [], [], [], [], [], [], []; nv = ne = 0
    for p in piezas:
        V.append(p.v); N.append(p.n); W.append(p.w); S.append(np.zeros((len(p.v), 2))); E.append(p.mapa+nv); UV.append(p.uv); K.append(np.full((len(p.uv), 3), 255.)); Q.append(empareja(p.t, p.v[p.mapa])+ne)
        nv += len(p.v); ne += len(p.uv)
    ojo = [i for i, p in enumerate(piezas) if p.nombre.startswith("ojo")]
    a = sum(len(q) for q in Q[:ojo[0]]); brillo = (a, sum(len(Q[i]) for i in ojo) if ojo[1] == ojo[0]+1 else None)
    t, y, z, r = m["c"].T; r = r % 1; col = C.tono_pelo(y-t*.10, z, r); col = col*(.88+.30*t)[:, None]*(.88+.26*r)[:, None]
    col = C.mix(col, [150, 146, 138], C.rampa(t, .55, 1)*C.rampa(y, .95, 1.3)*.35)
    V.append(m["v"]); N.append(m["n"]); W.append(m["w"]); S.append(m["s"]); E.append(np.arange(len(m["v"]))+nv)
    b = LADO//12; UV.append(np.c_[m["uv"][:, 0]*12*b/LADO, (LADO+1+m["uv"][:, 1]*(PELO-2))/ALTO]); K.append(np.clip(col*1.28, 0, 255)); Q.append(m["q"]+ne)
    return [np.concatenate(x) for x in (V, N, W, S, E, UV, K, Q)]+[brillo]

def guarda(f, niveles):
    with gzip.GzipFile(f, "wb", mtime=0) as o:
        o.write(struct.pack(">4sB", b"MJM1", len(F.HUESOS)))
        for (n, p, _), q in zip(F.HUESOS, F.PIV):
            b = n.encode(); o.write(struct.pack(">B", len(b))+b+struct.pack(">b3f", F.INDICE[p] if p else -1, *q))
        o.write(struct.pack(">B", len(niveles)))
        for V, N, W, S, E, UV, K, Q, br in niveles:
            o.write(struct.pack(">5i", len(V), len(E), len(Q), br[0], br[1]))
            i = np.argsort(-W, 1)[:, :4]; w = np.take_along_axis(W, i, 1); w[w < .03] = 0; w /= w.sum(1, keepdims=True)
            o.write(V.astype(">f4").tobytes()+N.astype(">f4").tobytes()+i.astype("u1").tobytes()+w.astype(">f4").tobytes()+S.astype(">f4").tobytes())
            o.write(E.astype(">i4").tobytes()+UV.astype(">f4").tobytes()+K.round().astype("u1").tobytes()+Q.astype(">i4").tobytes())

NIVELES = [dict(piel=(1500, 1700, 420), placa=8, ojo=6, cuerno=(12, 8), garra=(4, 5), diente=(4, 4), cristal=True, mechones=1200, tramos=4, ancho=1.05, dens=.95),
           dict(piel=(800, 620, 160), placa=6, ojo=4, cuerno=(8, 5), garra=(3, 3), diente=(3, 3), cristal=False, mechones=330, tramos=3, ancho=1.55, dens=.33),
           dict(piel=(420, 240, 70), placa=5, ojo=4, cuerno=(6, 4), garra=(3, 3), diente=None, cristal=False, mechones=110, tramos=2, ancho=2.3, dens=.12)]

if __name__ == "__main__":
    base = sys.argv[1]; out = []; tex = base+"/textures/entity/quebrantacumbres"; os.makedirs(tex, exist_ok=True); os.makedirs(base+"/criaturas", exist_ok=True)
    for i, d in enumerate(NIVELES):
        p, m = nivel(d); reparte(p); img, br = hornea(p); s = LADO >> i
        im = Image.fromarray(img); bi = Image.fromarray(br)
        if i:                                                              # de lejos, textura mas pequena para que no chispee
            a = im.getchannel("A").resize((s, ALTO >> i), Image.BOX).point(lambda x: 255 if x > 105 else 0); im = im.convert("RGB").resize((s, ALTO >> i), Image.BOX); im.putalpha(a); bi = bi.resize((s, ALTO >> i), Image.BOX)
        im.save(tex+"/piel_%d.png" % i, optimize=True); bi.save(tex+"/brillo_%d.png" % i, optimize=True)
        n = junta(p, m); out.append(n); print("nivel", i, "vertices", len(n[0]), "caras", len(n[7]), "mechones", m["k"], "ojos", n[8])
    guarda(base+"/criaturas/quebrantacumbres.malla", out); print(os.path.getsize(base+"/criaturas/quebrantacumbres.malla")//1024, "KB")
    np.savez("/tmp/quebrantacumbres.npz", **{"%s%d" % (k, i): v for i, n in enumerate(out) for k, v in zip("VNWSEUKQ", n)})
