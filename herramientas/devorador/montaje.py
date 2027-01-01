"""Coloca cada pieza en la textura y junta las piezas en mallas."""
import numpy as np
import forma as F, pintura as C

ANCHO, ALTO = 512, 512

def medidas(r):
    p = r.p; a = np.linalg.norm(np.diff(p, axis=0), axis=2).max(1).sum(); b = np.linalg.norm(np.diff(p, axis=1), axis=2).sum(1).max(); return max(3, int(np.ceil(a*r.texel))), max(3, int(np.ceil(b*r.texel)))

def reparte(P):
    """Estantes: las islas se ordenan por alto y se van poniendo en filas. Las piezas espejo comparten isla."""
    islas = {}
    for r in P:
        r.clave = r.isla if r.isla is not None else id(r); w, h = medidas(r)
        if r.clave in islas: w, h = max(w, islas[r.clave][0]), max(h, islas[r.clave][1])
        islas[r.clave] = (w, h)
    x = y = alto = 1; sitio = {}
    for k, (w, h) in sorted(islas.items(), key=lambda q: -min(q[1])):
        gira = h > w; a, b = (h, w) if gira else (w, h)
        if x+a+1 > ANCHO: x = 1; y += alto+1; alto = 0
        sitio[k] = (x, y, a, b, gira); x += a+1; alto = max(alto, b)
    assert y+alto < ALTO, (y, alto)
    for r in P:
        x, y, a, b, gira = sitio[r.clave]; m, n = r.p.shape[:2]; d1 = np.r_[0, np.cumsum(np.linalg.norm(np.diff(r.p, axis=0), axis=2).mean(1)+1e-6)]; d1 /= d1[-1]; d2 = np.r_[0, np.cumsum(np.linalg.norm(np.diff(r.p, axis=1), axis=2).mean(0)+1e-6)]; d2 /= d2[-1]
        I, J = np.meshgrid(d1, d2, indexing="ij"); r.uv = np.stack([x+(J if gira else I)*a, y+(I if gira else J)*b], -1); r.sitio, r.d = sitio[r.clave], (d1, d2)
    return y+alto

def normales(r):
    du, dv = np.gradient(r.p, axis=0), np.gradient(r.p, axis=1); n = F.norm(np.cross(du, dv)); return -n if r.gira else n

def hornea(P):
    img = np.zeros((ALTO, ANCHO, 4)); luz = np.zeros((ALTO, ANCHO, 4)); hecho = set()
    for r in P:
        if r.clave in hecho: continue
        hecho.add(r.clave); x, y, a, b, gira = r.sitio; X, Y = np.meshgrid(np.arange(a), np.arange(b)); u, v = (X.ravel()+.5)/a, (Y.ravel()+.5)/b
        if gira: u, v = v, u
        fi, fj = np.interp(u, r.d[0], np.arange(len(r.d[0]))), np.interp(v, r.d[1], np.arange(len(r.d[1]))); i, j = np.minimum(fi.astype(int), len(r.d[0])-2), np.minimum(fj.astype(int), len(r.d[1])-2); s, t = (fi-i)[:, None], (fj-j)[:, None]
        bil = lambda g: g[i, j]*(1-s)*(1-t)+g[i+1, j]*s*(1-t)+g[i, j+1]*(1-s)*t+g[i+1, j+1]*s*t
        c, br = C.MAT[r.mat](bil(r.p), F.norm(bil(normales(r))), bil(r.par), dict(n=r.p.shape[1]-1)); q = (Y.ravel()+y, X.ravel()+x)
        img[q] = np.c_[np.clip(c, 0, 255), np.full(len(c), 255)]
        if br is not None: luz[q] = np.c_[np.clip(br, 0, 255), np.full(len(c), 255)]
        for B in (img, luz):                                                # un pixel de margen
            B[y-1, x:x+a] = B[y, x:x+a]; B[y+b, x:x+a] = B[y+b-1, x:x+a]; B[y-1:y+b+1, x-1] = B[y-1:y+b+1, x]; B[y-1:y+b+1, x+a] = B[y-1:y+b+1, x+a-1]
    return img.round().astype(np.uint8), luz.round().astype(np.uint8)

def mallas(P):
    """Por malla: vertices unicos, pesos y caras (vertices, uv, detalle)."""
    out = {}
    for r in P:
        V, W, K, Q = out.setdefault(r.malla, ([], [], {}, [])); m, n = r.p.shape[:2]; ix = np.zeros((m, n), int)
        for i in range(m):
            for j in range(n):
                k = tuple(np.round(r.p[i, j], 3)+0.)
                if k not in K: K[k] = len(V); V.append(r.p[i, j]); W.append(r.w[i, j])
                ix[i, j] = K[k]
        for i in range(m-1):
            for j in range(n-1):
                c = [(i, j), (i+1, j), (i+1, j+1), (i, j+1)]; c = c[::-1] if r.gira else c; f = []
                for q in c:
                    if all(ix[q] != g[0] for g in f): f.append((ix[q], r.uv[q]))
                if len(f) > 2: Q.append(([g[0] for g in f], np.array([g[1] for g in f]), r.detalle, r.mat))
    return {k: (np.array(V), np.array(W), Q) for k, (V, W, _, Q) in out.items()}
def revisa(P):
    """Cuenta caras vueltas hacia dentro respecto al eje del cuerpo (solo orientativo)."""
    for r in P:
        if r.malla in ("aletas", "dientes") or r.mat in ("boca", "lengua", "mejilla", "filamento"): continue
        n = normales(r); c = r.p.copy(); c[..., 2] = r.p[..., 2]; c[..., 0] = 0; c[..., 1] = 2.1 if r.mat == "quijada" else 3.0
        if r.mat in ("ojo", "espolon"): c = np.broadcast_to(r.p.mean((0, 1)), r.p.shape) if r.mat == "espolon" else c
        k = (n*(r.p-c)).sum(-1).mean()
        if k < 0: print("vuelta:", r.malla, r.mat, round(k, 2), getattr(r, "lado", 1))
