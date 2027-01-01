"""Vistas previas sin abrir el juego."""
import sys, os
import numpy as np
sys.path.append(os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "quebrantacumbres"))
import visor

def planas(M, tex, **k):
    v, n, uv, q = [], [], [], []; o = 0
    for V, W, Q in M.values():
        for f, t, d, m in Q:
            p = V[f]; c = np.cross(p[2]-p[0], p[-1]-p[1]); c = c/max(np.linalg.norm(c), 1e-9); g = list(range(len(f)))+[len(f)-1]*(4-len(f))
            v += [p[i] for i in g]; uv += [t[i] for i in g]; n += [c]*4; q.append((o, o+1, o+2, o+3)); o += 4
    H, W_ = tex.shape[:2]; return visor.pinta(np.array(v), np.array(n), np.array(uv)/[W_, H], np.ones((o, 3))*k.pop("brillo", 1.5), np.array(q), tex, suelo=False, **k)
