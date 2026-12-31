"""Ruido 3D determinista (numba) para pintar y esculpir."""
import numpy as np
from numba import njit, prange

@njit(cache=True)
def h(i, j, k, s):
    n = (i * 374761393 + j * 668265263 + k * 2147483647 + s * 974634777) & 0xFFFFFFFF
    n = ((n ^ (n >> 13)) * 1274126177) & 0xFFFFFFFF
    n = ((n ^ (n >> 16)) * 2246822519) & 0xFFFFFFFF
    return ((n ^ (n >> 15)) & 0xFFFFFF) / 16777215.0

@njit(cache=True)
def _v(x, y, z, s):
    i, j, k = int(np.floor(x)), int(np.floor(y)), int(np.floor(z))
    a, b, c = x - i, y - j, z - k
    a, b, c = a*a*(3-2*a), b*b*(3-2*b), c*c*(3-2*c)
    r = 0.0
    for di in range(2):
        for dj in range(2):
            for dk in range(2):
                r += h(i+di, j+dj, k+dk, s) * (a if di else 1-a) * (b if dj else 1-b) * (c if dk else 1-c)
    return r * 2 - 1

@njit(parallel=True, cache=True)
def noise(p, f, s=0, octaves=1):
    out = np.zeros(len(p))
    for i in prange(len(p)):
        a, g, t = 1.0, f, 0.0
        for o in range(octaves):
            out[i] += a * _v(p[i, 0]*g + o*17.3, p[i, 1]*g - o*9.1, p[i, 2]*g + o*5.7, s + o)
            t += a; a *= 0.5; g *= 2.03
        out[i] /= t
    return out

@njit(parallel=True, cache=True)
def cells(p, f, s=0):
    """F1, F2 y numero de celda de un Voronoi."""
    out = np.zeros((len(p), 3))
    for q in prange(len(p)):
        x, y, z = p[q, 0]*f, p[q, 1]*f, p[q, 2]*f
        i, j, k = int(np.floor(x)), int(np.floor(y)), int(np.floor(z))
        a = b = 9.0; c = 0.0
        for di in range(-1, 2):
            for dj in range(-1, 2):
                for dk in range(-1, 2):
                    u, v, w = i+di, j+dj, k+dk
                    d = np.sqrt((u+h(u, v, w, s)-x)**2 + (v+h(u, v, w, s+1)-y)**2 + (w+h(u, v, w, s+2)-z)**2)
                    if d < a: b = a; a = d; c = h(u, v, w, s+3)
                    elif d < b: b = d
        out[q, 0] = a; out[q, 1] = b; out[q, 2] = c
    return out
