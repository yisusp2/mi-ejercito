"""Piezas basicas del modelo: huesos y cubos girados, nada mas (geometria de Blockbench).
Ejes: los de Blockbench con el animal mirando a -Z; +X es su derecha, Y arriba. Se mide en pixeles (16 = un bloque)."""
import numpy as np

CARAS = ("west", "east", "north", "south", "up", "down")

def giro(rx=0, ry=0, rz=0):
    """Mismo orden que Blockbench y GeckoLib: primero X, luego Y, luego Z."""
    a, b, c = np.radians([rx, ry, rz]); X = np.array([[1, 0, 0], [0, np.cos(a), -np.sin(a)], [0, np.sin(a), np.cos(a)]])
    Y = np.array([[np.cos(b), 0, np.sin(b)], [0, 1, 0], [-np.sin(b), 0, np.cos(b)]]); Z = np.array([[np.cos(c), -np.sin(c), 0], [np.sin(c), np.cos(c), 0], [0, 0, 1]]); return Z @ Y @ X

def angulos(R):
    y = np.arcsin(np.clip(-R[2, 0], -1, 1))
    if abs(R[2, 0]) > .99999: return np.degrees([np.arctan2(-R[1, 2], R[1, 1]), y, 0.])
    return np.degrees([np.arctan2(R[2, 1], R[2, 2]), y, np.arctan2(R[1, 0], R[0, 0])])

def uno(v): v = np.asarray(v, float); return v/max(np.linalg.norm(v), 1e-9)

def marco(eje, arriba=(0, 1, 0)):
    """Giro que lleva Z al eje y deja Y lo mas cerca posible de 'arriba'."""
    z = uno(eje); x = np.cross(arriba, z)
    if np.linalg.norm(x) < 1e-3: x = np.cross((0, 0, -1), z)
    x = uno(x); return np.stack([x, np.cross(z, x), z], 1)

class Cubo:
    """Centro, tamanio y giro; 'mat' es la pintura y 'quita' las caras que nunca se ven."""
    __slots__ = ("hueso", "c", "s", "R", "mat", "quita", "sem", "espejo", "uv", "rec")
    def __init__(k, hueso, c, s, R, mat, quita=(), sem=0, espejo=None):
        k.hueso, k.c, k.s, k.R, k.mat, k.quita, k.sem, k.espejo = hueso, np.asarray(c, float), np.maximum(np.asarray(s, float), 0), R, mat, tuple(quita), sem, espejo; k.uv = {}; k.rec = {}
    def esquinas(k):
        h = k.s/2; return [k.c+k.R @ (h*[sx, sy, sz]) for sx in (-1, 1) for sy in (-1, 1) for sz in (-1, 1)]
    def cara(k, n):
        """Las cuatro esquinas de una cara en el orden en que GeckoLib les pone la textura: (u1,v0) (u0,v0) (u0,v1) (u1,v1)."""
        h = k.s/2; x0, y0, z0 = -h; x1, y1, z1 = h
        v = {"west": [(x0, y1, z1), (x0, y1, z0), (x0, y0, z0), (x0, y0, z1)], "east": [(x1, y1, z0), (x1, y1, z1), (x1, y0, z1), (x1, y0, z0)],
             "north": [(x0, y1, z0), (x1, y1, z0), (x1, y0, z0), (x0, y0, z0)], "south": [(x1, y1, z1), (x0, y1, z1), (x0, y0, z1), (x1, y0, z1)],
             "up": [(x0, y1, z1), (x1, y1, z1), (x1, y1, z0), (x0, y1, z0)], "down": [(x0, y0, z0), (x1, y0, z0), (x1, y0, z1), (x0, y0, z1)]}[n]
        return np.array(v, float)

OTRA = {"west": "east", "east": "west"}
M = np.diag([-1., 1, 1])
def otro_lado(h): return h.replace("_der", "_izq")

class Modelo:
    def __init__(m): m.huesos = {}; m.orden = []; m.cubos = []; m.n = 0; m.r = np.random.default_rng(7)
    def hueso(m, n, padre, piv, rot=(0, 0, 0)):
        m.huesos[n] = (padre, np.asarray(piv, float), np.asarray(rot, float)); m.orden.append(n)
        if "_der" in n:
            o = otro_lado(n); m.huesos[o] = (otro_lado(padre) if padre else None, M @ np.asarray(piv, float), np.array([rot[0], -rot[1], -rot[2]], float)); m.orden.append(o)
    def pon(m, hueso, c, s, R, mat, quita=(), par=None):
        """Anade un cubo; si su hueso es del lado derecho o 'par' es cierto, tambien su reflejo."""
        m.n += 1; a = Cubo(hueso, c, s, R, mat, quita, m.n); m.cubos.append(a)
        if par or (par is None and "_der" in hueso): m.cubos.append(Cubo(otro_lado(hueso), M @ a.c, a.s, M @ R @ M, mat, [OTRA.get(q, q) for q in quita], m.n, a))
        return a
    def caja(m, hueso, a, b, mat, rot=(0, 0, 0), **k): a, b = np.asarray(a, float), np.asarray(b, float); return m.pon(hueso, (a+b)/2, np.abs(b-a), giro(*rot), mat, **k)
    def vara(m, hueso, p, q, w, t, mat, arriba=(0, 1, 0), mas=0, gira=0, **k):
        """Caja de p a q: w de ancho, t de grueso hacia 'arriba'."""
        p, q = np.asarray(p, float), np.asarray(q, float); R = marco(q-p, arriba) @ giro(0, 0, gira); return m.pon(hueso, (p+q)/2, (w, t, np.linalg.norm(q-p)+mas), R, mat, **k)
    def cadena(m, hueso, P, W, mat, arriba=(0, 1, 0), t=None, mas=.6, gira=0, punta=None, **k):
        """Cuernos, espinas y garras: tramos cada vez mas finos."""
        for i in range(len(P)-1): w = (W[i]+W[i+1])/2 if i+2 < len(P) else W[i]*.5+W[i+1]*.5; m.vara(hueso, P[i], P[i+1], w, w*(t or 1), punta if punta and i == len(P)-2 else mat, arriba, mas, gira, **k)
