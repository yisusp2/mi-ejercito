"""Reparte las caras por la textura, las pinta y arma las mallas de prueba."""
import numpy as np
import pintura
from cubos import CARAS, OTRA

def reparte(m, ancho):
    L = []
    for k in m.cubos:
        if k.espejo is not None: continue
        for c in CARAS:
            if c in k.quita: continue
            a, b = {"west": (2, 1), "east": (2, 1), "north": (0, 1), "south": (0, 1), "up": (0, 2), "down": (0, 2)}[c]; w, h = max(1, int(np.ceil(k.s[a]-.25))), max(1, int(np.ceil(k.s[b]-.25)))
            if k.s[a] < .02 or k.s[b] < .02: continue
            L.append((h, w, k, c))
    L.sort(key=lambda q: (-q[0], -q[1])); x = y = 0; fila = 0; libres = []
    for h, w, k, c in L:
        for i, (fx, fy, fw, fh) in enumerate(libres):                          # aprovecha los huecos al final de las filas
            if w <= fw and h <= fh: k.rec[c] = (fx, fy, w, h); libres[i] = (fx+w, fy, fw-w, fh); break
        else:
            if x+w > ancho: libres.append((x, y, ancho-x, fila)); x = 0; y += fila; fila = 0
            if not fila: fila = h
            k.rec[c] = (x, y, w, h)
            if h < fila: libres.append((x, y+h, w, fila-h))
            x += w
    return y+fila

def hornea(m, ancho=1024):
    alto = reparte(m, ancho); A = 64
    while A < alto: A *= 2
    tex = np.zeros((A, ancho, 4)); forma = {id(k): q for k, q in getattr(m, "membranas", [])}
    for k in m.cubos:
        if k.espejo is not None: continue
        r = np.random.default_rng(k.sem*31+5); tono = r.uniform(-.045, .045)
        for c, (x, y, w, h) in k.rec.items():
            t = pintura.pinta(k, c, w, h, r, tono)
            if id(k) in forma: t = tela(k, c, w, h, t, forma[id(k)], r)
            tex[y:y+h, x:x+w] = t
    for k in m.cubos:
        o = k.espejo or k
        for c in CARAS:
            b = OTRA.get(c, c) if k.espejo is not None else c
            if b in o.rec:
                x, y, w, h = o.rec[b]; k.uv[c] = (x+w, y, -w, h) if k.espejo is not None else (x, y, w, h)
    m.tam = (ancho, A); return np.clip(tex, 0, 255).astype(np.uint8), alto

def dentro(Q, X, Y):
    f = np.zeros(X.shape, bool); j = len(Q)-1
    for i in range(len(Q)):
        (xi, yi), (xj, yj) = Q[i], Q[j]; f ^= ((yi > Y) != (yj > Y)) & (X < (xj-xi)*(Y-yi)/(yj-yi+1e-12)+xi); j = i
    return f
def lejos(Q, X, Y, cierra=True):
    d = np.full(X.shape, 1e9)
    for i in range(len(Q) if cierra else len(Q)-1):
        a, b = Q[i], Q[(i+1) % len(Q)]; v = b-a; t = np.clip(((X-a[0])*v[0]+(Y-a[1])*v[1])/max(v @ v, 1e-9), 0, 1); d = np.minimum(d, np.hypot(X-a[0]-v[0]*t, Y-a[1]-v[1]*t))
    return d
def tela(k, c, w, h, t, Q, r):
    """Recorta la membrana, le pinta las venas que salen de la punta y le rasga el borde."""
    V = k.cara(c); U, S = np.meshgrid((np.arange(w)+.5)/w, (np.arange(h)+.5)/h); L = V[1]+(V[0]-V[1])*U[..., None]+(V[2]-V[1])*S[..., None]; X, Y = L[..., 0], L[..., 2]; f = dentro(Q, X, Y); R = pintura.PALETA["membrana"]; n = len(R)-1
    a = Q[0]; an = np.arctan2(Y-a[1], X-a[0]); d = np.hypot(X-a[0], Y-a[1]); D = d.max(); ext = Q[2:-1] if len(Q) > 6 else Q; lb = lejos(Q, X, Y); P = k.c+L
    s = .30+.34*(1-d/D)+(pintura.ruido(P, 3, .07)-.5)*.34+(pintura.ruido(P, 4, .3)-.5)*.16; s = s+.14*np.clip((lb-1)/9, 0, 1)*(pintura.ruido(P, 6, .05) > .5)
    amin, amax = an[f].min(), an[f].max()
    for q in np.linspace(amin, amax, 6)[1:-1]:                                  # venas
        e = np.abs(((an-q-.05*np.sin(d*.12+q*9)+np.pi) % (2*np.pi))-np.pi)*d; s = np.where(e < .75+.5*(d < D*.3), s-.24, np.where(e < 1.7, s+.07, s))
    s = np.where(lb < 1.6, s-.18, s); dy, dx = np.mgrid[0:h, 0:w]; s = s+(pintura.B4[dy % 4, dx % 4]-.5)*.10
    borde = lejos(np.array(ext), X, Y, False) if len(Q) > 6 else np.full(X.shape, 99.); rot = pintura.ruido(P, 8, .22); f &= ~((borde < 5*np.clip(rot-.52, 0, 1)*4) & (len(Q) > 6)); f &= ~((rot > .86) & (borde < 16) & (borde > 3) & (len(Q) > 6))
    o = np.zeros((h, w, 4)); o[..., :3] = R[np.clip(np.round(np.clip(s, 0, 1)*n), 0, n).astype(int)]; o[..., 3] = np.where(f, 255, 0); return o

def huesos_en(m, pose=None):
    """Matriz de cada hueso para una postura {hueso: (giro, posicion, escala)}, ya en sentido 'real' (no el de las claves)."""
    from cubos import giro
    out = {}
    for n in m.orden:
        pad, piv, rot = m.huesos[n]; q = (pose or {}).get(n, ((0, 0, 0), (0, 0, 0), (1, 1, 1))); A = giro(*(rot+np.array(q[0]))) @ np.diag(q[2]); b = piv+np.array(q[1])-A @ piv
        if pad: PA, pb = out[pad]; A, b = PA @ A, PA @ b+pb
        out[n] = (A, b)
    return out

def escena(m, tex, pose=None, oculta=()):
    v, n, uv, c, q = [], [], [], [], []; B = huesos_en(m, pose); W, H = m.tam; o = 0
    for k in m.cubos:
        if any(k.hueso.endswith(x) for x in oculta): continue
        A, b = B[k.hueso]; luz = k.hueso.endswith("_luz")
        for cara, (x, y, w, h) in k.uv.items():
            P = (k.c+k.cara(cara) @ k.R.T) @ A.T+b; nn = np.cross(P[0]-P[1], P[1]-P[2]); nn = nn/max(np.linalg.norm(nn), 1e-9); e = .02
            v += list(P/16); n += [nn if cara != "up" or k.s[1] > 0 else np.array([0, 1, 0.])]*4; x0, x1 = (x+e, x+w-e) if w > 0 else (x-e, x+w+e); uv += [(x1/W, (y+e)/H), (x0/W, (y+e)/H), (x0/W, (y+h-e)/H), (x1/W, (y+h-e)/H)]; c += [(9.5,)*3 if luz else (1, 1, 1)]*4; q.append((o, o+1, o+2, o+3)); o += 4
    return np.array(v), np.array(n), np.array(uv), np.array(c, float), np.array(q)
